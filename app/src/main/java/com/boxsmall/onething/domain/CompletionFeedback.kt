package com.boxsmall.onething.domain

/** A receipt of the successful write; never inferred from a potentially stale UI flow. */
data class CompletionFeedback(val currentStreak: Int, val firstCompletion: Boolean, val previousDay: Boolean = false) {
    val assetName: String
        get() = when (currentStreak) {
            3, 7, 30 -> "complete_streak_$currentStreak"
            else -> "complete_success"
        }
    val title: String
        get() = when {
            previousDay -> "已连续 $currentStreak 天"
            firstCompletion -> "第 1 天，已记录"
            currentStreak in setOf(3, 7, 30) -> "连续 $currentStreak 天"
            else -> "今天已完成"
        }
    val subtitle: String
        get() = when {
            previousDay -> "上次打卡时"
            firstCompletion -> "第一步，已经迈出去了。"
            currentStreak == 3 -> "慢慢来，按自己的节奏。"
            currentStreak == 7 -> "这一周，每天都做到了。"
            currentStreak == 30 -> "这件事，已经成了日常。"
            else -> ""
        }

    companion object {
        fun from(stats: GoalStats) = CompletionFeedback(
            currentStreak = stats.currentStreak,
            firstCompletion = stats.totalCompletedDays == 1,
        )
    }
}
