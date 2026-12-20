package com.boxsmall.onething.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri

internal const val ACTION_COMPLETE = "com.boxsmall.onething.notification.COMPLETE"
internal const val ACTION_SNOOZE = "com.boxsmall.onething.notification.SNOOZE"
internal const val ACTION_REPEAT = "com.boxsmall.onething.notification.REPEAT"
internal const val ACTION_CUTOFF = "com.boxsmall.onething.notification.CUTOFF"
internal const val GOAL_ID = "goal_id"
internal const val EPOCH_DAY = "epoch_day"
internal const val GENERATION = "generation"
internal const val REMINDER_MINUTE = "reminder_minute"
internal const val DAILY_AT = "daily_at"

internal fun Intent.withDailyReminder(alarm: DailyReminder): Intent =
    putExtra(GOAL_ID, alarm.goalId)
        .putExtra(EPOCH_DAY, alarm.epochDay)
        .putExtra(REMINDER_MINUTE, alarm.minuteOfDay)
        .putExtra(GENERATION, alarm.generation)
        .putExtra(DAILY_AT, alarm.dueMillis)

internal fun Intent.dailyReminder(): DailyReminder? {
    if (!hasExtra(DAILY_AT)) return null
    return DailyReminder(
        getLongExtra(GOAL_ID, -1),
        getLongExtra(EPOCH_DAY, Long.MIN_VALUE),
        getIntExtra(REMINDER_MINUTE, -1),
        getLongExtra(GENERATION, -1),
        getLongExtra(DAILY_AT, -1),
    )
}

private const val SNOOZES = "snoozes"

internal fun ReminderTarget.asBundle(): Bundle = Bundle().apply {
    putLong(GOAL_ID, goalId)
    putLong(EPOCH_DAY, epochDay)
    putLong(GENERATION, generation)
    putInt(SNOOZES, snoozes)
}

internal fun Intent.withTarget(target: ReminderTarget): Intent = putExtras(target.asBundle())

internal fun Bundle.reminderTarget(): ReminderTarget? {
    if (!containsKey(GOAL_ID) || !containsKey(EPOCH_DAY) ||
        !containsKey(GENERATION) || !containsKey(SNOOZES)
    ) return null
    return ReminderTarget(getLong(GOAL_ID), getLong(EPOCH_DAY), getInt(SNOOZES), getLong(GENERATION))
}

internal fun ReminderTarget.pendingAction(context: Context, action: String): PendingIntent {
    val intent = Intent(context, ReminderReceiver::class.java)
        .setAction(action)
        .setData("onething://reminder/$goalId/$epochDay/$generation/$snoozes".toUri())
        .withTarget(this)
    return PendingIntent.getBroadcast(
        context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
    )
}
