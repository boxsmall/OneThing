package com.boxsmall.onething.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.SizeF
import android.view.InputDevice
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.OneThingApplication
import com.boxsmall.onething.R
import com.boxsmall.onething.ui.TestHostActivity
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opt in with -e widgetHost true on a disposable .debug installation with bind permission.
 * Android AppWidgetHost supplies the real Glance RemoteViews and PendingIntents.
 * Timing covers touch down through the first completed dispatchDraw with the new label.
 * This is not a launcher benchmark, compositor timestamp, or cold-start measurement.
 */
@RunWith(AndroidJUnit4::class)
class WidgetHostDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as OneThingApplication
    private val container = app.container
    private val repository = container.goalRepository
    private val cards = mutableListOf<TimedCard>()
    private val ready by lazy { app.getString(R.string.widget_action_complete) }
    private val done by lazy { app.getString(R.string.widget_done, 1) }
    private val goalName = "每天坚持读一本喜欢的书再去公园散步十分钟"
    private val files get() = File(app.filesDir, "widget-bench").apply { mkdirs() }

    private class TimedCard(context: Context) : AppWidgetHostView(context) {
        var waitFor: String? = null
        var doneAt = 0L
        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            val completedDraw = SystemClock.elapsedRealtimeNanos()
            val label = waitFor ?: return
            if (findLabel(label) != null) {
                doneAt = completedDraw
                waitFor = null
            }
        }
    }

    @Test
    fun twoSizesPrivacyAndTenVisibleCompletions() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("widgetHost") == "true")
        check(app.packageName == "com.boxsmall.onething.debug")
        check(Build.VERSION.SDK_INT >= 31)
        check(runBlocking { repository.observeActiveGoal().first() } == null) {
            "Use a disposable debug installation without an active goal"
        }
        val settings = runBlocking { container.settingsStore.settings.first() }
        val provider = ComponentName(app, OneThingWidgetReceiver::class.java)
        val manager = AppWidgetManager.getInstance(app)
        val host = object : AppWidgetHost(app, 1301901) {
            override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
                TimedCard(context)
        }
        val today = container.dateProvider.today()
        val times = mutableListOf<Long>()
        val id = runBlocking { repository.createGoal(goalName, "read") }
        try {
            runBlocking {
                container.settingsStore.updateReminder(false, 20, 0)
                container.settingsStore.setHideWidgetName(false)
            }
            ActivityScenario.launch(TestHostActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val column = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = android.view.Gravity.CENTER
                    }
                    activity.setContentView(column)
                    host.startListening()
                    for ((w, h) in listOf(160 to 160, 280 to 64)) {
                        val widgetId = host.allocateAppWidgetId()
                        val options = Bundle().apply {
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
                            putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
                            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,
                                arrayListOf(SizeF(w.toFloat(), h.toFloat())))
                        }
                        check(manager.bindAppWidgetIdIfAllowed(widgetId, provider, options)) {
                            "AppWidgetHost requires grantbind for ${app.packageName}"
                        }
                        val info = checkNotNull(manager.getAppWidgetInfo(widgetId))
                        val card = host.createView(activity, widgetId, info) as TimedCard
                        card.setPadding(0, 0, 0, 0)
                        val density = activity.resources.displayMetrics.density
                        column.addView(card, (w * density).roundToInt(), (h * density).roundToInt())
                        cards.add(card)
                    }
                }
                runBlocking { refreshWidgets(app) }
                await("visible long name in both sizes", 35_000) {
                    cards.all { it.findLabel(ready) != null && it.findLabel(goalName) != null }
                }
                scenario.onActivity {
                    cards.forEachIndexed { index, card ->
                        val cta = checkNotNull(card.findLabel(ready))
                        val name = checkNotNull(card.findLabel(goalName))
                        assertActionVisible(cta)
                        val a = Rect()
                        val n = Rect()
                        assertTrue(cta.getGlobalVisibleRect(a))
                        assertTrue(name.getGlobalVisibleRect(n))
                        if (index == 0) assertTrue("square should stack", n.bottom <= a.top)
                        else assertTrue("strip should place name beside action", n.right <= a.left)
                    }
                }
                capture(scenario, "ready")
                runBlocking { container.settingsStore.setHideWidgetName(true) }
                await("hidden name in both sizes") {
                    cards.all { it.findLabel(ready) != null && !it.containsName(goalName) }
                }
                capture(scenario, "hidden")
                repeat(10) { i ->
                    check(today == container.dateProvider.today()) { "Day rolled over during run" }
                    val index = i % cards.size
                    val card = cards[index]
                    var start = 0L
                    scenario.onActivity {
                        val button = checkNotNull(card.findLabel(ready))
                        assertActionVisible(button)
                        val area = Rect()
                        button.getDrawingRect(area)
                        card.offsetDescendantRectToMyCoords(button, area)
                        card.doneAt = 0L
                        card.waitFor = done
                        val down = SystemClock.uptimeMillis()
                        start = SystemClock.elapsedRealtimeNanos()
                        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                            val ev = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                                area.exactCenterX(), area.exactCenterY(), 0)
                            ev.source = InputDevice.SOURCE_TOUCHSCREEN
                            try {
                                check(card.dispatchTouchEvent(ev)) { "Widget did not handle touch $action" }
                            } finally {
                                ev.recycle()
                            }
                        }
                    }
                    await("done draw #${i + 1}", 15_000) {
                        card.doneAt > start && cards.all { it.findLabel(done) != null }
                    }
                    val elapsed = TimeUnit.NANOSECONDS.toMillis(card.doneAt - start)
                    times.add(elapsed)
                    val dimensions = if (index == 0) "160x160" else "280x64"
                    Log.i(TAG, "trial=${i + 1} size=$dimensions elapsed_ms=$elapsed")
                    scenario.onActivity {
                        cards.forEach { c ->
                            assertActionVisible(checkNotNull(c.findLabel(done)))
                            check(!c.containsName(goalName))
                        }
                    }
                    if (i == 0) capture(scenario, "done")
                    runBlocking {
                        val actual = checkNotNull(repository.observeActiveGoal().first())
                        assertEquals(id, actual.id)
                        assertEquals(setOf(today), actual.completionDates)
                        assertEquals("WIDGET", repository.undoToday(id, today))
                    }
                    await("ready after undo #${i + 1}") {
                        cards.all { it.findLabel(ready) != null && !it.containsName(goalName) }
                    }
                }
                val summary = "host=AppWidgetHost alternating=160x160,280x64 " +
                    "touch_to_draw_ms=$times within_3s=${times.count { it <= 3000 }}/10"
                File(files, "timing.txt").writeText(summary)
                Log.i(TAG, summary)
                assertTrue(summary, times.count { it <= 3000 } >= 8)
            }
        } finally {
            instrumentation.runOnMainSync {
                host.stopListening()
                host.deleteHost()
            }
            runBlocking {
                if (repository.observeActiveGoal().first()?.id == id) container.endGoal()
                container.settingsStore.setHideWidgetName(settings.hideWidgetName)
                container.settingsStore.updateReminder(settings.reminderEnabled, settings.reminderHour, settings.reminderMinute)
                container.refreshReminder()
            }
        }
    }

    private fun assertActionVisible(view: TextView) {
        val rect = Rect()
        assertTrue(view.getGlobalVisibleRect(rect))
        assertEquals(view.height, rect.height())
        assertEquals(view.width, rect.width())
        assertEquals(1, view.lineCount)
        assertEquals(0, view.layout.getEllipsisCount(0))
    }

    private fun await(message: String, timeout: Long = 12_000, predicate: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < deadline) {
            var success = false
            instrumentation.runOnMainSync { success = predicate() }
            if (success) return
            SystemClock.sleep(30L)
        }
        var labels = ""
        instrumentation.runOnMainSync {
            labels = cards.joinToString { c ->
                c.descendants().filterIsInstance<TextView>().joinToString { "${it.text}(${it.width}x${it.height})" }
            }
        }
        error("Timed out waiting for $message. Labels: $labels")
    }

    private fun capture(scenario: ActivityScenario<TestHostActivity>, state: String) {
        // PixelCopy runs outside the timed interval and captures only our own widget bounds.
        SystemClock.sleep(180)
        cards.forEachIndexed { index, card ->
            val latch = CountDownLatch(1)
            lateinit var bitmap: Bitmap
            var status = -1
            scenario.onActivity { activity ->
                val point = IntArray(2)
                card.getLocationInWindow(point)
                val rect = Rect(point[0], point[1], point[0] + card.width, point[1] + card.height)
                bitmap = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
                PixelCopy.request(activity.window, rect, bitmap, {
                    status = it
                    latch.countDown()
                }, Handler(Looper.getMainLooper()))
            }
            check(latch.await(5, TimeUnit.SECONDS) && status == PixelCopy.SUCCESS) {
                "PixelCopy failed ($status)"
            }
            File(files, "$state-$index.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            bitmap.recycle()
        }
    }

    companion object {
        private const val TAG = "OneThingWidgetBench"
    }
}

private fun View.descendants(): Sequence<View> = sequence {
    yield(this@descendants)
    if (this@descendants is ViewGroup) {
        for (i in 0 until childCount) yieldAll(getChildAt(i).descendants())
    }
}

private fun View.findLabel(label: String): TextView? =
    descendants().filterIsInstance<TextView>().firstOrNull {
        it.isShown && it.width > 0 && it.height > 0 && it.text.toString() == label
    }

private fun View.containsName(name: String): Boolean =
    descendants().any {
        (it as? TextView)?.text?.contains(name) == true || it.contentDescription?.contains(name) == true
    }
