package com.boxsmall.onething.domain

/** A receipt of the successful write; never inferred from a potentially stale UI flow. */
data class CompletionFeedback(val currentStreak: Int, val firstCompletion: Boolean) {
    val assetName: String
        get() = when (currentStreak) {
            3, 7, 30 -> "complete_streak_$currentStreak"
            else -> "complete_success"
        }
    val title: String get() = if (firstCompletion) "你已经开始了" else "今天完成"
    val subtitle: String
        get() = when {
            firstCompletion -> "第一天，也很重要"
            currentStreak == 3 -> "节奏开始形成了"
            currentStreak == 7 -> "你已经坚持一周了"
            currentStreak == 30 -> "这件事正在成为生活的一部分"
            else -> "明天继续。"
        }

    companion object {
        fun from(stats: GoalStats) = CompletionFeedback(
            currentStreak = stats.currentStreak,
            firstCompletion = stats.totalCompletedDays == 1,
        )
    }
}
