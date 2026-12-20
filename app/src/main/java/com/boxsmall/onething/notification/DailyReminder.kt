package com.boxsmall.onething.notification

import com.boxsmall.onething.data.settings.AppSettings
import java.time.ZonedDateTime

/** Identity of the daily alarm, separate from user-requested snoozes. */
internal data class DailyReminder(
    val goalId: Long,
    val epochDay: Long,
    val minuteOfDay: Int,
    val generation: Long,
    val dueMillis: Long,
) {
    fun isDue(now: ZonedDateTime): Boolean =
        minuteOfDay in 0..1439 && epochDay == now.toLocalDate().toEpochDay() &&
            dueMillis <= now.toInstant().toEpochMilli() &&
            dueMillis == now.toLocalDate().atTime(minuteOfDay / 60, minuteOfDay % 60)
                .atZone(now.zone).toInstant().toEpochMilli()
}

/**
 * Android may deliver an inexact alarm minutes after its nominal time. A cold start
 * during that interval must keep that specific registration, not advance it to tomorrow.
 * With no matching registration (including undo after the cutoff), never catch up.
 */
internal fun planDailyReminder(
    now: ZonedDateTime,
    settings: AppSettings,
    goalId: Long?,
    generation: Long,
    skipToday: Boolean,
    alreadyPosted: Boolean,
    registered: DailyReminder?,
): DailyReminder? {
    if (!settings.reminderEnabled || goalId == null || generation < 0) return null
    val minuteOfDay = settings.reminderHour * 60 + settings.reminderMinute
    val skip = skipToday || alreadyPosted
    if (!skip && registered != null && registered.goalId == goalId &&
        registered.generation == generation && registered.minuteOfDay == minuteOfDay &&
        registered.isDue(now)
    ) return registered

    val next = ReminderScheduler.nextReminderAt(now, settings.reminderHour, settings.reminderMinute, skip)
    return DailyReminder(
        goalId, next.toLocalDate().toEpochDay(), minuteOfDay, generation, next.toInstant().toEpochMilli(),
    )
}
