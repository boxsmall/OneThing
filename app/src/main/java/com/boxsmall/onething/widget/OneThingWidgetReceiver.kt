package com.boxsmall.onething.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.boxsmall.onething.OneThingApplication
import com.boxsmall.onething.notification.systemUpdate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ACTION_MIDNIGHT = "com.boxsmall.onething.widget.MIDNIGHT"
private const val ACTION_COMPLETE = "com.boxsmall.onething.widget.COMPLETE"
internal val widgetRefresh = MutableStateFlow(0L)
// The launcher can finish placing a widget after the initial foreground checks.
// Use updates only as a cue to re-read system IDs, never as proof of a new widget.
internal val widgetBindingChanges = MutableStateFlow(0L)

internal fun supportsWidgetPinning(context: Context): Boolean = runCatching {
    AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
}.getOrDefault(false)

fun requestPinWidget(context: Context): Boolean = runCatching {
    val manager = AppWidgetManager.getInstance(context)
    manager.isRequestPinAppWidgetSupported &&
        manager.requestPinAppWidget(ComponentName(context, OneThingWidgetReceiver::class.java), null, null)
}.getOrDefault(false)

suspend fun refreshWidgets(context: Context) {
    val app = context.applicationContext
    val ids = systemUpdate {
        AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, OneThingWidgetReceiver::class.java))
    } ?: return
    if (ids.isEmpty()) return
    widgetRefresh.update { it + 1 }
    systemUpdate { scheduleMidnight(app) }
    systemUpdate { OneThingWidget().updateAll(app) }
}

private fun scheduleMidnight(context: Context, cancel: Boolean = false) {
    val manager = context.getSystemService(AlarmManager::class.java)
    val alarm = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, OneThingWidgetReceiver::class.java).setAction(ACTION_MIDNIGHT),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    if (cancel) {
        manager.cancel(alarm)
        alarm.cancel()
        return
    }
    val now = ZonedDateTime.now()
    val tomorrow = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    manager.setAndAllowWhileIdle(AlarmManager.RTC, tomorrow.toInstant().toEpochMilli(), alarm)
}

// Data is part of PendingIntent identity, unlike extras. An old launcher view must
// never be retargeted to a different day, goal or restored database by Glance.
internal fun widgetCompletionIntent(context: Context, state: WidgetState.Ready): Intent =
    Intent(context, OneThingWidgetReceiver::class.java)
        .setAction(ACTION_COMPLETE)
        .setData("onething://widget/${state.goalId}/${state.today.toEpochDay()}/${state.generation}".toUri())

class OneThingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = OneThingWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        widgetBindingChanges.update { it + 1 }
        systemUpdate { trackInstances(context, appWidgetIds, added = true) }
        systemUpdate { scheduleMidnight(context) }
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        widgetBindingChanges.update { it + 1 }
        systemUpdate { trackInstances(context, appWidgetIds, added = false) }
        super.onDeleted(context, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        systemUpdate { scheduleMidnight(context, cancel = true) }
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MIDNIGHT && intent.action != ACTION_COMPLETE) {
            super.onReceive(context, intent)
            return
        }
        val result = goAsync()
        val app = context.applicationContext as OneThingApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                systemUpdate {
                    if (intent.action == ACTION_COMPLETE) complete(app, intent)
                    else app.container.refreshReminder()
                }
                refreshWidgets(app)
            } finally {
                result.finish()
            }
        }
    }

    private suspend fun complete(app: OneThingApplication, intent: Intent) {
        val target = intent.data?.pathSegments ?: return
        if (target.size != 3) return
        val goalId = target[0].toLongOrNull() ?: return
        val day = target[1].toLongOrNull() ?: return
        val generation = target[2].toLongOrNull() ?: return
        val today = app.container.dateProvider.today()
        if (day != today.toEpochDay() || generation != app.container.actionGeneration) return
        app.container.completeToday("WIDGET", goalId, today, generation) ?: return
        withContext(Dispatchers.Main) {
            runCatching {
                @Suppress("DEPRECATION")
                val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                    app.getSystemService(VibratorManager::class.java).defaultVibrator
                } else app.getSystemService(Vibrator::class.java)
                if (vibrator.hasVibrator()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(32, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
            Toast.makeText(app, "今天已完成，可在首页撤销", Toast.LENGTH_SHORT).show()
        }
    }

    // onUpdate also runs for existing instances. Count each launcher id just once.
    private fun trackInstances(context: Context, ids: IntArray, added: Boolean) {
        val prefs = context.getSharedPreferences("widget_instances", Context.MODE_PRIVATE)
        val known = prefs.getStringSet("ids", emptySet()).orEmpty().toMutableSet()
        val tracker = (context.applicationContext as OneThingApplication).container.analyticsTracker
        for (id in ids) {
            val changed = if (added) known.add(id.toString()) else known.remove(id.toString())
            if (changed) runCatching { tracker.track(if (added) "widget_added" else "widget_removed") }
        }
        prefs.edit { putStringSet("ids", known) }
    }
}
