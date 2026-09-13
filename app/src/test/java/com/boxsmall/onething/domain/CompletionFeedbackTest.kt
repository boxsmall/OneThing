package com.boxsmall.onething.domain

import org.junit.Assert.*
import org.junit.Test

class CompletionFeedbackTest {
    @Test fun firstCompletionBelongsToCurrentGoal() {
        val first = CompletionFeedback.from(GoalStats(1, 1, 1))
        assertEquals("你已经开始了", first.title)
        assertEquals("第一天，也很重要", first.subtitle)
        assertFalse(CompletionFeedback.from(GoalStats(12, 1, 7)).firstCompletion)
    }

    @Test fun milestonesAreExactlyThreeSevenAndThirty() {
        for (n in listOf(3, 7, 30)) assertEquals("complete_streak_$n", CompletionFeedback(n, false).assetName)
        for (n in listOf(1, 2, 4, 8, 14, 31)) assertEquals("complete_success", CompletionFeedback(n, false).assetName)
    }

    @Test fun restartingAStreakCanReachAMilestoneAgain() {
        val repeat = CompletionFeedback.from(GoalStats(20, 3, 7))
        assertEquals("节奏开始形成了", repeat.subtitle)
        assertEquals("complete_streak_3", repeat.assetName)
        assertFalse(repeat.firstCompletion)
    }
}
