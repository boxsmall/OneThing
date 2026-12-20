package com.boxsmall.onething.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.MainActivity
import com.boxsmall.onething.OneThingApplication
import java.io.FileInputStream
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderSystemDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val app = context.applicationContext as OneThingApplication
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shell("pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}")
        }
        runBlocking {
            notifications.cancelAll()
            app.container.reminderScheduler.resetAfterRestore()
            endActiveGoalIfPresent()
            app.container.settingsStore.updateReminder(enabled = false, hour = 20, minute = 0)
            app.container.refreshReminder()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            notifications.cancelAll()
            endActiveGoalIfPresent()
            app.container.settingsStore.updateReminder(enabled = false, hour = 20, minute = 0)
            app.container.refreshReminder()
        }
    }

    @Test
    fun activeIncompleteGoalPostsNotificationAndRegistersNextAlarm() = runBlocking {
        val reminderTime = ZonedDateTime.now().plusMinutes(2)
        app.container.goalRepository.createGoal("设备提醒测试")
        app.container.settingsStore.updateReminder(
            enabled = true,
            hour = reminderTime.hour,
            minute = reminderTime.minute,
        )

        val result = ReminderReceiver.executeReminder(
            context = context,
            app = app,
            notificationPermissionGranted = true,
        )

        assertTrue(result.notificationPosted)
        assertTrue(result.schedule.scheduled)
        assertEquals(app.container.dateProvider.today().plusDays(1), result.schedule.triggerAt?.toLocalDate())
        assertEquals(reminderTime.hour, result.schedule.triggerAt?.hour)
        assertEquals(reminderTime.minute, result.schedule.triggerAt?.minute)

        val posted = awaitActiveNotification(ReminderReceiver.NOTIFICATION_ID)
        assertNotNull(posted)
        assertEquals(
            "今天的「设备提醒测试」",
            posted?.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE),
        )
        assertEquals(
            "今天还没打卡，做完后点一下。",
            posted?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT),
        )
        val notification = requireNotNull(posted).notification
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals("今天的一件事", notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertTrue(notification.publicVersion.actions.isNullOrEmpty())
        assertEquals("我完成了", notification.actions.first().title)
        assertFalse(ReminderReceiver.executeReminder(context, app, true).notificationPosted)
        assertNotNull(notification.contentIntent)
        assertEquals(context.packageName, posted?.notification?.contentIntent?.creatorPackage)

        val openIntent = ReminderReceiver.openAppIntent(context)
        assertEquals(MainActivity::class.java.name, openIntent.component?.className)
        assertTrue(openIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertAlarmRegistered()
    }

    @Test
    fun notificationActionCompletesOnceShowsReceiptAndCanBeUndone() = runBlocking {
        val goalId = app.container.goalRepository.createGoal("今天走路")
        app.container.settingsStore.updateReminder(true, 20, 0)
        val today = app.container.dateProvider.today()
        assertTrue(ReminderReceiver.executeReminder(context, app, true).notificationPosted)
        val reminder = requireNotNull(awaitActiveNotification(ReminderReceiver.NOTIFICATION_ID)).notification
        val target = requireNotNull(reminder.extras.reminderTarget())
        listOf(
            target.copy(goalId = goalId + 1),
            target.copy(epochDay = today.minusDays(1).toEpochDay()),
            target.copy(generation = target.generation + 1),
        ).forEach { stale ->
            ReminderReceiver.executeReminder(context, app, true, Intent(ACTION_COMPLETE).withTarget(stale))
        }
        assertTrue(app.container.goalRepository.observeActiveGoal().first()!!.completionDates.isEmpty())
        reminder.actions.first().actionIntent.send()
        val deadline = SystemClock.elapsedRealtime() + 5_000
        var receipt: Notification? = null
        while (SystemClock.elapsedRealtime() < deadline && receipt == null) {
            receipt = notifications.activeNotifications.firstOrNull {
                it.id == ReminderReceiver.NOTIFICATION_ID && it.notification.actions.isNullOrEmpty()
            }?.notification
            if (receipt == null) SystemClock.sleep(50)
        }
        assertEquals("已完成 · 连续第 1 天", receipt?.extras?.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals(2_000L, requireNotNull(receipt).timeoutAfter)
        assertEquals(setOf(today), app.container.goalRepository.observeActiveGoal().first()!!.completionDates)
        assertNull(app.container.completeToday("NOTIFICATION", goalId, today, target.generation))
        val removalDeadline = SystemClock.elapsedRealtime() + 5_000L
        while (SystemClock.elapsedRealtime() < removalDeadline &&
            notifications.activeNotifications.any { it.id == ReminderReceiver.NOTIFICATION_ID }
        ) SystemClock.sleep(100)
        assertFalse(notifications.activeNotifications.any { it.id == ReminderReceiver.NOTIFICATION_ID })
        assertEquals("NOTIFICATION", app.container.goalRepository.undoToday(goalId, today))
    }

    @Test
    fun snoozeSurvivesRearmingAndStopsOnCompletionWithoutChangingDailyTime() = runBlocking {
        val now = ZonedDateTime.now()
        assumeTrue("The one-hour option is deliberately unavailable after 23:00", now.hour < 23)
        val settingsStore = app.container.settingsStore
        val original = settingsStore.settings.first()
        val container = app.container
        try {
            settingsStore.restoreSettings(original.copy(
                reminderEnabled = true, reminderHour = 17, reminderMinute = 11,
                snoozeDate = null, snoozeCountToday = 0,
            ))
            val goalId = container.goalRepository.createGoal("延后测试")
            assertTrue(ReminderReceiver.executeReminder(context, app, true).notificationPosted)
            val notice = requireNotNull(awaitActiveNotification(ReminderReceiver.NOTIFICATION_ID)).notification
            val current = requireNotNull(notice.extras.reminderTarget())
            assertEquals("约 1 小时后提醒", notice.actions.last().title)
            notice.actions.last().actionIntent.send()
            val deadline = SystemClock.elapsedRealtime() + 5_000
            while (pendingSnooze() == null && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(50)
            assertNotNull(pendingSnooze())
            val after = settingsStore.settings.first()
            assertEquals(17, after.reminderHour)
            assertEquals(11, after.reminderMinute)
            assertEquals(1, ReminderPolicy.snoozeCount(after, now.toLocalDate()))
            ReminderReceiver.executeReminder(context, app, true, Intent(ACTION_SNOOZE).withTarget(current))
            assertEquals(1, settingsStore.settings.first().snoozeCountToday)
            container.refreshReminder()
            container.reminderScheduler.restoreSnooze()
            assertNotNull(pendingSnooze())
            assertNotNull(container.completeToday("APP", goalId, now.toLocalDate(), current.generation))
            container.refreshReminder()
            assertNull(pendingSnooze())
        } finally {
            settingsStore.restoreSettings(original)
        }
    }

    private fun pendingSnooze(): PendingIntent? = PendingIntent.getBroadcast(
        context, 1002, Intent(context, ReminderReceiver::class.java).setAction(ACTION_REPEAT),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun awaitActiveNotification(id: Int): StatusBarNotification? {
        repeat(20) {
            notifications.activeNotifications.singleOrNull { it.id == id }?.let { return it }
            SystemClock.sleep(100)
        }
        return notifications.activeNotifications.singleOrNull { it.id == id }
    }

    @Test
    fun completedGoalSkipsNotificationAndSchedulesTomorrow() = runBlocking {
        val reminderTime = ZonedDateTime.now().plusMinutes(2)
        app.container.goalRepository.createGoal("完成后跳过提醒")
        assertTrue(app.container.goalRepository.completeToday())
        app.container.settingsStore.updateReminder(
            enabled = true,
            hour = reminderTime.hour,
            minute = reminderTime.minute,
        )

        val result = ReminderReceiver.executeReminder(
            context = context,
            app = app,
            notificationPermissionGranted = true,
        )

        assertFalse(result.notificationPosted)
        assertTrue(result.schedule.scheduled)
        assertEquals(
            app.container.dateProvider.today().plusDays(1),
            result.schedule.triggerAt?.toLocalDate(),
        )
        assertNull(
            notifications.activeNotifications
                .singleOrNull { it.id == ReminderReceiver.NOTIFICATION_ID },
        )
        assertAlarmRegistered()
    }

    @Test
    fun disabledReminderCancelsAlarmAndNotificationIsNotPosted() = runBlocking {
        app.container.goalRepository.createGoal("关闭提醒测试")
        app.container.settingsStore.updateReminder(enabled = false, hour = 20, minute = 0)

        val result = ReminderReceiver.executeReminder(
            context = context,
            app = app,
            notificationPermissionGranted = true,
        )

        assertFalse(result.notificationPosted)
        assertFalse(result.schedule.scheduled)
        assertNull(result.schedule.triggerAt)
        assertNull(
            notifications.activeNotifications
                .singleOrNull { it.id == ReminderReceiver.NOTIFICATION_ID },
        )
        assertAlarmNotRegistered()
    }

    @Test
    fun supportedSystemBroadcastsReapplyReminderState() = runBlocking {
        val reminderTime = ZonedDateTime.now().plusMinutes(2)
        app.container.goalRepository.createGoal("系统广播重排")
        app.container.settingsStore.updateReminder(
            enabled = true,
            hour = reminderTime.hour,
            minute = reminderTime.minute,
        )

        listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        ).forEach { action -> assertTrue(BootReceiver.supportsAction(action)) }
        assertFalse(BootReceiver.supportsAction(Intent.ACTION_AIRPLANE_MODE_CHANGED))

        val result = app.container.refreshReminder()

        assertTrue(result.scheduled)
        assertEquals(reminderTime.hour, result.triggerAt?.hour)
        assertEquals(reminderTime.minute, result.triggerAt?.minute)
        assertAlarmRegistered()
    }

    private suspend fun endActiveGoalIfPresent() {
        if (app.container.goalRepository.observeActiveGoal().first() != null) {
            app.container.goalRepository.endActiveGoal()
        }
    }

    private fun assertAlarmRegistered() {
        val alarms = currentPendingAlarms()
        assertTrue(alarms.contains(reminderAlarmIdentity()))
    }

    private fun assertAlarmNotRegistered() {
        assertFalse(currentPendingAlarms().contains(reminderAlarmIdentity()))
    }

    private fun reminderAlarmIdentity(): String =
        "${context.packageName}/${ReminderReceiver::class.java.name}"

    private fun currentPendingAlarms(): String {
        val dump = shell("dumpsys alarm")
        val modernHeader = Regex("(?m)^[ \\t]*\\d+ pending alarms:[ \\t]*$").find(dump)
        if (modernHeader != null) {
            return dump
                .substring(modernHeader.range.last + 1)
                .substringBefore("LazyAlarmStore stats:")
        }

        val legacyHeader = Regex("(?m)^[ \\t]*Pending alarm batches:[ \\t]*\\d+[ \\t]*$")
            .find(dump)
            ?: throw AssertionError("AlarmManager pending section was not found")
        return dump
            .substring(legacyHeader.range.last + 1)
            .substringBefore("Past-due non-wakeup alarms:")
    }

    private fun shell(command: String): String {
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        return FileInputStream(descriptor.fileDescriptor).bufferedReader().use { it.readText() }
    }
}
