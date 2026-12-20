package com.boxsmall.onething.notification

import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.domain.GoalProgressCalculator
import com.boxsmall.onething.domain.GoalProgressKind
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.domain.GoalStatsCalculator
import java.time.LocalDate
import java.time.ZonedDateTime

internal object ReminderPolicy {
    fun shouldPost(
        settings: AppSettings,
        activeGoal: GoalSnapshot?,
        today: LocalDate,
        notificationPermissionGranted: Boolean,
    ): Boolean = settings.reminderEnabled &&
        notificationPermissionGranted &&
        activeGoal?.isActive == true &&
        !today.isBefore(activeGoal.startDate) &&
        today !in activeGoal.completionDates

    fun message(goal: GoalSnapshot, today: LocalDate): String {
        val current = GoalStatsCalculator.calculate(goal.completionDates, today).currentStreak
        return when {
            GoalProgressCalculator.calculate(goal, today).kind == GoalProgressKind.ACTIVE_INTERRUPTED ->
                "今天继续就好，做完后点一下。"
            current >= 3 -> "已经连续 ${current} 天了，今天做完再打卡。"
            else -> "今天还没打卡，做完后点一下。"
        }
    }

    fun snoozeCount(settings: AppSettings, today: LocalDate): Int =
        if (settings.snoozeDate == today.toEpochDay()) settings.snoozeCountToday else 0

    fun snoozeAt(now: ZonedDateTime, count: Int): ZonedDateTime? =
        now.plusHours(1).takeIf { count in 0..1 && now.hour < 23 && it.toLocalDate() == now.toLocalDate() }
}

/** A tap is valid only for the reminder that was actually shown. */
internal data class ReminderTarget(
    val goalId: Long,
    val epochDay: Long,
    val snoozes: Int,
    val generation: Long,
) {
    fun matches(goal: GoalSnapshot?, today: LocalDate, settings: AppSettings, currentGeneration: Long): Boolean =
        generation == currentGeneration &&
            goal?.id == goalId && goal.isActive && today !in goal.completionDates &&
            epochDay == today.toEpochDay() && settings.reminderEnabled &&
            snoozes == ReminderPolicy.snoozeCount(settings, today)
}
