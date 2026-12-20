package com.boxsmall.onething.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.boxsmall.onething.data.settings.AppSettings
import java.time.Instant
import java.time.ZonedDateTime

class ReminderScheduler(
    private val context: Context,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val delivery = context.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE)

    @Synchronized
    internal fun applySettings(
        settings: AppSettings,
        skipToday: Boolean = false,
        activeGoalId: Long?,
        generation: Long,
    ): ReminderScheduleResult {
        val now = ZonedDateTime.now()
        val day = now.toLocalDate().toEpochDay()
        val enabled = settings.reminderEnabled && activeGoalId != null && generation >= 0
        if (!enabled || skipToday) cancelCutoff()
        // Keep a confirmation visible for its two-second timeout. Dismiss only actionable reminders.
        systemUpdate {
            val notifications = context.getSystemService(NotificationManager::class.java)
            notifications.activeNotifications.firstOrNull { it.id == ReminderReceiver.NOTIFICATION_ID }
                ?.notification?.takeIf { !it.actions.isNullOrEmpty() }?.let { posted ->
                    val shown = posted.extras.reminderTarget()
                    if (!enabled || skipToday || shown == null || shown.goalId != activeGoalId ||
                        shown.epochDay != day || shown.generation != generation
                    ) {
                        notifications.cancel(ReminderReceiver.NOTIFICATION_ID)
                        if (enabled && !skipToday) cancelCutoff()
                    }
                }
        }
        if (!enabled || skipToday || delivery.getLong(SNOOZE_GOAL, -1L) != activeGoalId ||
            delivery.getLong(SNOOZE_DAY, Long.MIN_VALUE) != day ||
            delivery.getLong(SNOOZE_GENERATION, Long.MIN_VALUE) != generation ||
            delivery.getInt(SNOOZE_INDEX, -1) != ReminderPolicy.snoozeCount(settings, now.toLocalDate())
        ) {
            cancelSnooze()
        }
        val previous = registeredDaily()
        val next = planDailyReminder(
            now, settings, activeGoalId, generation, skipToday, alreadyPosted(day), previous,
        )
        val daily = Intent(context, ReminderReceiver::class.java)
        if (next == null) {
            clearDaily()
            cancelAlarm(REQUEST_CODE, daily)
            return ReminderScheduleResult(triggerAt = null)
        }
        // Keep the same PendingIntent identity as 1.2. Rescheduling an overdue matching
        // registration with its original trigger also handles a reboot during delivery lag.
        if (!scheduleAlarm(REQUEST_CODE, daily.withDailyReminder(next), next.dueMillis)) {
            if (previous != next) clearDaily()
            return ReminderScheduleResult(triggerAt = null)
        }
        if (previous != next) {
            delivery.edit {
                putLong(GOAL_ID, next.goalId)
                putLong(EPOCH_DAY, next.epochDay)
                putInt(REMINDER_MINUTE, next.minuteOfDay)
                putLong(GENERATION, next.generation)
                putLong(DAILY_AT, next.dueMillis)
            }
        }
        return ReminderScheduleResult(Instant.ofEpochMilli(next.dueMillis).atZone(now.zone))
    }

    private fun registeredDaily(): DailyReminder? {
        if (!delivery.contains(DAILY_AT)) return null
        return DailyReminder(
            delivery.getLong(GOAL_ID, -1L),
            delivery.getLong(EPOCH_DAY, Long.MIN_VALUE),
            delivery.getInt(REMINDER_MINUTE, -1),
            delivery.getLong(GENERATION, -1L),
            delivery.getLong(DAILY_AT, -1L),
        )
    }

    private fun clearDaily() {
        if (!delivery.contains(DAILY_AT)) return
        delivery.edit {
            remove(GOAL_ID)
            remove(EPOCH_DAY)
            remove(REMINDER_MINUTE)
            remove(GENERATION)
            remove(DAILY_AT)
        }
    }

    // Consume even when permission has been revoked. A delivered but suppressed alarm
    // must never cause a tight loop of re-registering an elapsed trigger.
    @Synchronized
    internal fun consumeDaily(request: DailyReminder, now: ZonedDateTime): Boolean {
        if (request != registeredDaily() || !request.isDue(now)) return false
        clearDaily()
        return true
    }

    internal fun alreadyPosted(day: Long): Boolean = delivery.getLong(LAST_DAY, Long.MIN_VALUE) == day

    internal fun markPosted(day: Long) {
        delivery.edit { putLong(LAST_DAY, day) }
    }

    @Synchronized
    internal fun snooze(target: ReminderTarget, at: ZonedDateTime) {
        val millis = at.toInstant().toEpochMilli()
        delivery.edit {
            putLong(SNOOZE_GOAL, target.goalId)
            putLong(SNOOZE_DAY, target.epochDay)
            putLong(SNOOZE_AT, millis)
            putLong(SNOOZE_GENERATION, target.generation)
            putInt(SNOOZE_INDEX, target.snoozes)
        }
        scheduleAlarm(SNOOZE_CODE, snoozeIntent().withTarget(target), millis)
    }

    // AlarmManager forgets alarms on reboot. Restore only today's still-pending user request.
    @Synchronized
    internal fun restoreSnooze() {
        val millis = delivery.getLong(SNOOZE_AT, 0L)
        if (millis == 0L) return
        val target = ReminderTarget(
            delivery.getLong(SNOOZE_GOAL, -1L),
            delivery.getLong(SNOOZE_DAY, Long.MIN_VALUE),
            delivery.getInt(SNOOZE_INDEX, -1),
            delivery.getLong(SNOOZE_GENERATION, Long.MIN_VALUE),
        )
        scheduleAlarm(SNOOZE_CODE, snoozeIntent().withTarget(target), millis)
    }

    @Synchronized
    internal fun consumeSnooze(target: ReminderTarget): Boolean {
        if (target.epochDay != delivery.getLong(SNOOZE_DAY, Long.MIN_VALUE) ||
            target.goalId != delivery.getLong(SNOOZE_GOAL, -1L) ||
            target.generation != delivery.getLong(SNOOZE_GENERATION, Long.MIN_VALUE) ||
            target.snoozes != delivery.getInt(SNOOZE_INDEX, -1)
        ) return false
        cancelSnooze()
        return true
    }

    private fun cancelSnooze() {
        if (!delivery.contains(SNOOZE_AT)) return
        delivery.edit {
            remove(SNOOZE_AT)
            remove(SNOOZE_GOAL)
            remove(SNOOZE_DAY)
            remove(SNOOZE_INDEX)
            remove(SNOOZE_GENERATION)
        }
        cancelAlarm(SNOOZE_CODE, snoozeIntent())
    }

    @Synchronized
    internal fun scheduleCutoff(target: ReminderTarget, now: ZonedDateTime) {
        val cutoff = now.toLocalDate().atTime(23, 0).atZone(now.zone)
        if (cutoff.isAfter(now)) {
            scheduleAlarm(CUTOFF_CODE, cutoffIntent().withTarget(target), cutoff.toInstant().toEpochMilli())
        }
    }

    internal fun cancelCutoff() = cancelAlarm(CUTOFF_CODE, cutoffIntent())

    @Synchronized
    fun resetAfterRestore() {
        cancelAlarm(REQUEST_CODE, Intent(context, ReminderReceiver::class.java))
        cancelAlarm(SNOOZE_CODE, snoozeIntent())
        cancelCutoff()
        systemUpdate {
            context.getSystemService(NotificationManager::class.java).cancel(ReminderReceiver.NOTIFICATION_ID)
        }
        delivery.edit { clear() }
    }

    private fun cutoffIntent(): Intent =
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_CUTOFF)

    private fun snoozeIntent(): Intent =
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_REPEAT)

    private fun scheduleAlarm(code: Int, intent: Intent, millis: Long): Boolean = systemUpdate {
        val operation = PendingIntent.getBroadcast(
            context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, operation)
        true
    } ?: false

    private fun cancelAlarm(code: Int, intent: Intent) {
        systemUpdate {
            val operation = PendingIntent.getBroadcast(
                context, code, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: return
            alarmManager.cancel(operation)
            operation.cancel()
        }
    }

    companion object {
        private const val REQUEST_CODE = 1001
        private const val SNOOZE_CODE = 1002
        private const val CUTOFF_CODE = 1003
        private const val SNOOZE_GENERATION = "snooze_generation"
        private const val LAST_DAY = "last_posted_day"
        private const val SNOOZE_AT = "snooze_at"
        private const val SNOOZE_DAY = "snooze_day"
        private const val SNOOZE_GOAL = "snooze_goal"
        private const val SNOOZE_INDEX = "snooze_index"

        fun nextReminderAt(
            now: ZonedDateTime,
            hour: Int,
            minute: Int,
            skipToday: Boolean = false,
        ): ZonedDateTime {
            require(hour in 0..23)
            require(minute in 0..59)
            val today = now.toLocalDate()
            val candidate = today.atTime(hour, minute).atZone(now.zone)
            if (!skipToday && candidate.isAfter(now)) return candidate
            return today.plusDays(1).atTime(hour, minute).atZone(now.zone)
        }
    }
}

internal data class ReminderScheduleResult(
    val triggerAt: ZonedDateTime?,
) {
    val scheduled: Boolean get() = triggerAt != null
}
