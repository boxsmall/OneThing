package com.boxsmall.onething.domain

import org.junit.Assert.*
import org.junit.Test

class CompletionFeedbackTest {
    @Test fun firstCompletionBelongsToCurrentGoal() {
        val first = CompletionFeedback.from(GoalStats(1, 1, 1))
        assertEquals("第 1 天，已记录", first.title)
        assertEquals("第一步，已经迈出去了。", first.subtitle)
        assertFalse(CompletionFeedback.from(GoalStats(12, 1, 7)).firstCompletion)
    }

    @Test fun milestonesAreExactlyThreeSevenAndThirty() {
        for (n in listOf(3, 7, 30)) assertEquals("complete_streak_$n", CompletionFeedback(n, false).assetName)
        for (n in listOf(1, 2, 4, 8, 14, 31)) assertEquals("complete_success", CompletionFeedback(n, false).assetName)
    }

    @Test fun restartingAStreakCanReachAMilestoneAgain() {
        val repeat = CompletionFeedback.from(GoalStats(20, 3, 7))
        assertEquals("慢慢来，按自己的节奏。", repeat.subtitle)
        assertEquals("complete_streak_3", repeat.assetName)
        assertFalse(repeat.firstCompletion)
    }

    @Test fun ordinaryAndPreviousDayFeedbackDoNotClaimTheWrongStreak() {
        val ordinary = CompletionFeedback(8, false)
        assertEquals("今天已完成", ordinary.title)
        assertEquals("", ordinary.subtitle)
        for (days in listOf(3, 7, 30)) {
            val receipt = CompletionFeedback(days, false)
            assertEquals("连续 $days 天", receipt.title)
            assertTrue(receipt.subtitle.isNotBlank())
            val previous = receipt.copy(previousDay = true)
            assertEquals("上次打卡时", previous.subtitle)
            assertEquals("已连续 $days 天", previous.title)
        }
    }
}
