package com.boxsmall.onething.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.boxsmall.onething.MainActivity
import com.boxsmall.onething.OneThingApplication
import com.boxsmall.onething.R
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.widget.refreshWidgets
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val result = goAsync()
        val app = context.applicationContext as OneThingApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                systemUpdate { executeReminder(context, app, request = intent) }
                if (intent.action == ACTION_COMPLETE) refreshWidgets(app)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        internal const val CHANNEL_ID = "daily_reminder"
        internal const val NOTIFICATION_ID = 1001
        private const val ACTION_OPEN_REMINDER = "com.boxsmall.onething.action.OPEN_REMINDER"
        private val deliveryLock = Mutex()

        internal suspend fun executeReminder(
            context: Context,
            app: OneThingApplication,
            notificationPermissionGranted: Boolean = hasNotificationPermission(context),
            request: Intent? = null,
        ): ReminderExecutionResult = deliveryLock.withLock {
            val container = app.container
            val generation = container.actionGeneration
            val settings = container.settingsStore.settings.first()
            val goal = container.goalRepository.observeActiveGoal().first()
            val today = container.dateProvider.today()
            val now = ZonedDateTime.now()
            val scheduler = container.reminderScheduler
            val alarm = request?.takeIf { it.action == null }?.dailyReminder()
            val received = alarm != null && scheduler.consumeDaily(alarm, now)
            val manager = systemUpdate { context.getSystemService(NotificationManager::class.java) }
            var posted = false
            var confirmationStreak: Int? = null
            if (manager != null && goal != null && generation >= 0 && generation == container.actionGeneration &&
                ReminderPolicy.shouldPost(settings, goal, today, notificationPermissionGranted)
            ) {
                val day = today.toEpochDay()
                val target = ReminderTarget(goal.id, day, ReminderPolicy.snoozeCount(settings, today), generation)
                val shown = request?.extras?.reminderTarget()
                val currentAction = shown?.matches(goal, today, settings, generation) == true
                when (request?.action) {
                    null -> {
                        val validAlarm = request == null || (received && alarm != null &&
                            alarm.goalId == goal.id && alarm.epochDay == day && alarm.generation == generation &&
                            alarm.minuteOfDay == settings.reminderHour * 60 + settings.reminderMinute)
                        if (validAlarm && !scheduler.alreadyPosted(day)) {
                            posted = postNotification(context, app, goal, target, now)
                            if (posted) scheduler.markPosted(day)
                        }
                    }
                    ACTION_REPEAT -> if (currentAction && scheduler.consumeSnooze(target)) {
                        posted = postNotification(context, app, goal, target, now)
                    }
                    ACTION_SNOOZE -> if (currentAction && manager.stillShowing(target)) {
                        val next = ReminderPolicy.snoozeAt(now, target.snoozes)
                        if (next != null && container.settingsStore.trySnooze(day)) {
                            if (generation == container.actionGeneration) {
                                scheduler.snooze(target.copy(snoozes = target.snoozes + 1), next)
                                scheduler.cancelCutoff()
                                systemUpdate { manager.cancel(NOTIFICATION_ID) }
                                runCatching { container.analyticsTracker.track("snooze") }
                            }
                        } else {
                            postNotification(context, app, goal, target, now, silent = true)
                        }
                    }
                    ACTION_COMPLETE -> if (currentAction && manager.stillShowing(target)) {
                        val receipt = container.completeToday("NOTIFICATION", goal.id, today, generation)
                        if (receipt != null && generation == container.actionGeneration) {
                            confirmationStreak = receipt.currentStreak
                        }
                    }
                    ACTION_CUTOFF -> if (currentAction && manager.stillShowing(target)) {
                        postNotification(context, app, goal, target, now, silent = true)
                    }
                }
            }
            // Remove today's actionable notification before replacing it with the short receipt.
            val schedule = container.refreshReminder()
            if (confirmationStreak != null && generation == container.actionGeneration) {
                systemUpdate { showConfirmation(context, confirmationStreak) }
            }
            ReminderExecutionResult(posted, schedule)
        }

        internal fun openAppIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_REMINDER
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

        internal fun isOpenReminderIntent(intent: Intent?): Boolean =
            intent?.action == ACTION_OPEN_REMINDER

        private fun NotificationManager.stillShowing(target: ReminderTarget): Boolean = systemUpdate {
            activeNotifications.any { it.id == NOTIFICATION_ID && it.notification.extras.reminderTarget() == target }
        } ?: false

        private fun hasNotificationPermission(context: Context): Boolean = systemUpdate {
            (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED) &&
                context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        } ?: false

        private fun baseNotification(context: Context): NotificationCompat.Builder {
            val openApp = PendingIntent.getActivity(
                context, 0, openAppIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        }

        private fun postNotification(
            context: Context,
            app: OneThingApplication,
            goal: GoalSnapshot,
            target: ReminderTarget,
            now: ZonedDateTime,
            silent: Boolean = false,
        ): Boolean = systemUpdate {
            if (!hasNotificationPermission(context)) return@systemUpdate false
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "每日提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "提醒你完成当前唯一目标"
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                },
            )
            val public = baseNotification(context)
                .setContentTitle("今天的一件事")
                .setContentText("解锁后查看今天的目标。")
                .build()
            val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            val builder = baseNotification(context)
                .setPublicVersion(public)
                .setContentTitle("今天的「${goal.name}」")
                .setContentText(ReminderPolicy.message(goal, now.toLocalDate()))
                .setTimeoutAfter(midnight.toInstant().toEpochMilli() - now.toInstant().toEpochMilli())
                .setSilent(silent)
                .setExtras(target.asBundle())
                .addAction(R.drawable.ic_notification, "我完成了", target.pendingAction(context, ACTION_COMPLETE))
            if (ReminderPolicy.snoozeAt(now, target.snoozes) != null) {
                builder.addAction(
                    R.drawable.ic_notification, "约 1 小时后提醒", target.pendingAction(context, ACTION_SNOOZE),
                )
                app.container.reminderScheduler.scheduleCutoff(target, now)
            }
            manager.notify(NOTIFICATION_ID, builder.build())
            true
        } ?: false

        private fun showConfirmation(context: Context, streak: Int) {
            if (!hasNotificationPermission(context)) return
            val notification = baseNotification(context)
                .setContentTitle("已完成 · 连续第 ${streak} 天")
                .setContentText("可在首页撤销")
                .setTimeoutAfter(2_000L)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .build()
            context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        }
    }
}

internal data class ReminderExecutionResult(
    val notificationPosted: Boolean,
    val schedule: ReminderScheduleResult,
)
