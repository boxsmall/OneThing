package com.boxsmall.onething.notification

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.OneThingApplication
import java.io.FileInputStream
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Uses the real AlarmManager; never invokes ReminderReceiver directly. */
class NaturalAlarmDeviceTest {
    @Test fun scheduledAlarmActuallyPostsNotification() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val app = context.applicationContext as OneThingApplication
        val manager = context.getSystemService(NotificationManager::class.java)
        fun shell(command: String) {
            instrumentation.uiAutomation.executeShellCommand(command).use { p ->
                FileInputStream(p.fileDescriptor).use { it.readBytes() }
            }
        }
        require(context.packageName.endsWith(".audit"))
        if (Build.VERSION.SDK_INT >= 33) shell("pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}")
        val target = ZonedDateTime.now().plusMinutes(2).withSecond(0).withNano(0)
        try {
            manager.cancelAll()
            app.container.reminderScheduler.resetAfterRestore()
            app.container.goalRepository.endActiveGoal()
            app.container.goalRepository.createGoal("到点提醒验收", "study")
            app.container.settingsStore.updateReminder(true, target.hour, target.minute)
            app.container.refreshReminder()
            shell("input keyevent KEYCODE_HOME")
            val deadline = SystemClock.elapsedRealtime() + 300_000
            while (SystemClock.elapsedRealtime() < deadline && manager.activeNotifications.none { it.id == ReminderReceiver.NOTIFICATION_ID }) {
                SystemClock.sleep(1000)
            }
            val notification = manager.activeNotifications.singleOrNull { it.id == ReminderReceiver.NOTIFICATION_ID }
            assertNotNull("Real AlarmManager reminder did not arrive within five minutes; inspect OEM scheduling restrictions", notification)
            assertTrue(notification!!.postTime >= target.toInstant().toEpochMilli())
        } finally {
            manager.cancelAll()
            app.container.settingsStore.updateReminder(false,20,0)
            app.container.goalRepository.endActiveGoal()
            app.container.refreshReminder()
        }
    }
}
