package com.boxsmall.onething.notification

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.OneThingApplication
import com.boxsmall.onething.R
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.widget.OneThingWidgetReceiver
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opt in with -e onethingReminderAudit empty-debug-only. No shell grants, device
 * navigation, clock changes or calls to the receiver's execution helper.
 *
 * This measures PendingIntent.send() to first observed NotificationManager receipt.
 * It cannot measure finding the action, tapping it by hand or the System UI frame.
 */
@RunWith(AndroidJUnit4::class)
class DebugReminderAcceptanceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val app get() = context.applicationContext as OneThingApplication
    private val container get() = app.container
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val samples = mutableListOf<Long>()
    private var phase = "preflight"
    private var round = 0
    private val name = "提醒验收" + UUID.randomUUID().toString().take(8)

    @Test
    fun naturalAlarmAndTenNotificationActions() {
        val optIn = InstrumentationRegistry.getArguments().getString("onethingReminderAudit")
        assumeTrue("Run only on an empty debug install with explicit opt-in", optIn != null)
        try {
            check(optIn == "empty-debug-only") { "bad_opt_in" }
            check(context.packageName == "com.boxsmall.onething.debug" &&
                instrumentation.context.packageName == "com.boxsmall.onething.debug.test" &&
                context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            ) { "wrong_package" }
            runBlocking {
                val db = OneThingDatabase.create(context)
                try {
                    runAudit(db)
                } finally {
                    db.close()
                }
            }
            check(samples.size == 10) { "incomplete_samples" }
            emit("summary", "ok" to true, "samples_us" to JSONArray(samples),
                "within_3s" to samples.count { it <= 3_000_000 },
                "median_us" to samples.sorted().let { (it[4] + it[5]) / 2 },
                "max_us" to samples.maxOrNull(), "measurement" to "pending_intent_to_active_receipt")
        } catch (failure: Throwable) {
            val code = failure.message?.takeIf { it.matches(Regex("[a-z_0-9]+")) }
            emit("summary", "ok" to false, "stage" to phase, "round" to round,
                "reason" to (code ?: failure.javaClass.simpleName), "samples_us" to JSONArray(samples))
            throw failure
        }
    }

    private suspend fun runAudit(db: OneThingDatabase) {
        check(Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) { "notification_permission_required" }
        check(manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(ReminderReceiver.CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        ) { "notifications_disabled" }
        check(db.goalDao().getAll().isEmpty() && db.completionDao().getAll().isEmpty() &&
            db.restoreStateDao().get() == null && container.actionGeneration == 0L
        ) { "nonempty_database" }
        check(container.settingsStore.settings.first() == AppSettings()) { "nondefault_settings" }
        check(manager.activeNotifications.isEmpty() &&
            context.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE).all.isEmpty() &&
            context.getSharedPreferences("completion_actions", Context.MODE_PRIVATE).all.isEmpty()
        ) { "existing_reminder_or_action" }
        check(AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, OneThingWidgetReceiver::class.java)).isEmpty()
        ) { "existing_widget" }

        val now = ZonedDateTime.now()
        check(now.plusMinutes(7).toLocalDate() == now.toLocalDate()) { "midnight_too_close" }
        val due = now.plusMinutes(2).withSecond(0).withNano(0)
        val auditSettings = AppSettings(reminderHour = due.hour, reminderMinute = due.minute)
        val today = due.toLocalDate()
        phase = "schedule"
        var created: Long? = null
        try {
            container.settingsStore.updateReminder(true, due.hour, due.minute)
            val id = container.goalRepository.createGoal(name, "study")
            created = id
            val target = ReminderTarget(id, today.toEpochDay(), 0, container.actionGeneration)
            check(container.refreshReminder().triggerAt?.toInstant() == due.toInstant()) { "wrong_schedule" }
            val dueMs = due.toInstant().toEpochMilli()
            emit("armed", "due_ms" to dueMs, "timeout_ms" to 300_000)
            phase = "natural_alarm"
            val natural = awaitNotice(300_000, 300) { true }
            check(natural.postTime >= dueMs) { "early_alarm" }
            check(natural.notification.extras.reminderTarget() == target &&
                natural.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "今天的「$name」"
            ) { "unexpected_reminder" }
            emit("natural_alarm", "ok" to true, "delay_ms" to (natural.postTime - dueMs))
            for (index in 1..10) {
                round = index
                phase = "prepare_action"
                check(container.dateProvider.today() == today && container.actionGeneration == target.generation &&
                    container.settingsStore.settings.first() == auditSettings &&
                    db.goalDao().getActive()?.let { it.id == id && it.name == name } == true &&
                    db.completionDao().getAll().isEmpty()
                ) { "fixture_changed" }
                if (index > 1) postSilentAction(target)
                val pending = awaitNotice(5_000, 20) { it.extras.reminderTarget() == target }
                    .notification.actions.single { it.title.toString() == "我完成了" }.actionIntent
                check(pending.creatorPackage == context.packageName) { "wrong_action_creator" }
                val unlocked = !context.getSystemService(KeyguardManager::class.java).isDeviceLocked
                val interactive = context.getSystemService(PowerManager::class.java).isInteractive
                phase = "receipt"
                val start = SystemClock.elapsedRealtimeNanos()
                pending.send()
                val receipt = awaitNotice(6_000, 10) {
                    it.actions.isNullOrEmpty() &&
                        it.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "已完成 · 连续第 1 天"
                }
                val elapsedUs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000
                check(receipt.notification.timeoutAfter == 2_000L) { "wrong_receipt_timeout" }
                phase = "verify_write"
                verifyWrite(db, pending, target, today)
                phase = "reset_sample"
                val goneBy = SystemClock.elapsedRealtime() + 5_000
                while (currentNotice() != null && SystemClock.elapsedRealtime() < goneBy) SystemClock.sleep(50)
                check(currentNotice() == null) { "receipt_not_removed" }
                check(container.undoToday(id, today) && db.completionDao().getAll().isEmpty()) { "undo_failed" }
                samples.add(elapsedUs)
                emit("sample", "round" to index, "ok" to true, "elapsed_us" to elapsedUs,
                    "within_3s" to (elapsedUs <= 3_000_000), "unlocked" to unlocked,
                    "interactive" to interactive, "source" to if (index == 1) "alarm" else "silent_fixture",
                    "records" to 1, "duplicate_rejected" to true, "undo" to true)
            }
        } finally {
            val prior = phase
            phase = "cleanup"
            cleanup(db, created, auditSettings, today)
            phase = prior
            emit("cleanup", "ok" to true)
        }
    }

    // Nine quiet fixtures only reproduce the notification surface. Their actions use
    // the same production one-shot PendingIntent, receiver and Room write as round one.
    private fun postSilentAction(target: ReminderTarget) {
        check(currentNotice() == null) { "leftover_notification" }
        val notification = NotificationCompat.Builder(context, ReminderReceiver.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("一件 · 通知验收")
            .setExtras(target.asBundle())
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setTimeoutAfter(15_000L)
            .addAction(R.drawable.ic_notification, "我完成了", target.pendingAction(context, ACTION_COMPLETE))
            .build()
        manager.notify(ReminderReceiver.NOTIFICATION_ID, notification)
    }

    private suspend fun verifyWrite(
        db: OneThingDatabase, pending: PendingIntent, target: ReminderTarget, today: LocalDate,
    ) {
        val record = db.completionDao().getAll().singleOrNull()
        check(record != null && record.goalId == target.goalId && record.dateEpochDay == target.epochDay &&
            record.source == "NOTIFICATION"
        ) { "wrong_persisted_completion" }
        try {
            pending.send()
            error("one_shot_replayed")
        } catch (_: PendingIntent.CanceledException) {
            // Expected. Also check the shared completion transaction rejects a duplicate.
        }
        check(container.completeToday("NOTIFICATION", target.goalId, today, target.generation) == null &&
            db.completionDao().getAll().singleOrNull() == record
        ) { "duplicate_write" }
    }

    private suspend fun cleanup(db: OneThingDatabase, id: Long?, settings: AppSettings, today: LocalDate) {
        if (id != null) {
            // Never clear the database. Delete only the exact row created in this run,
            // after verifying nobody has replaced the contents or added a personal record.
            db.withTransaction {
                check(db.goalDao().getAll().singleOrNull()?.let {
                    it.id == id && it.name == name && it.iconKey == "study" &&
                        it.isActive && it.startEpochDay == today.toEpochDay()
                } == true && db.completionDao().getAll().all {
                    it.goalId == id && it.source == "NOTIFICATION" && it.dateEpochDay == today.toEpochDay()
                } && container.actionGeneration == 0L) { "unexpected_data_preserved" }
                db.openHelper.writableDatabase.execSQL(
                    "DELETE FROM goals WHERE id = ? AND name = ?", arrayOf<Any>(id, name),
                )
            }
            check(db.goalDao().getAll().isEmpty() && db.completionDao().getAll().isEmpty()) { "cleanup_failed" }
            container.reminderScheduler.resetAfterRestore()
        }
        if (container.settingsStore.settings.first() == settings) {
            container.settingsStore.updateReminder(true, 20, 0)
        }
        container.refreshReminder()
    }

    private fun currentNotice(): StatusBarNotification? =
        manager.activeNotifications.singleOrNull { it.id == ReminderReceiver.NOTIFICATION_ID }

    private fun awaitNotice(
        timeoutMs: Long, pollMs: Long, matches: (Notification) -> Boolean,
    ): StatusBarNotification {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            currentNotice()?.takeIf { matches(it.notification) }?.let { return it }
            SystemClock.sleep(pollMs)
        }
        error("notification_timeout")
    }

    private fun emit(event: String, vararg fields: Pair<String, Any?>) {
        val data = JSONObject().put("event", event)
        fields.forEach { (key, value) -> data.put(key, value) }
        val line = "ONETHING_REMINDER $data"
        Log.i("OneThingAudit", line)
        instrumentation.sendStatus(2, Bundle().apply { putString("stream", "\n$line\n") })
    }
}
