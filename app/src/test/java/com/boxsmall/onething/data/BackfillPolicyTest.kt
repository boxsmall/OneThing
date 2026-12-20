package com.boxsmall.onething.data

import com.boxsmall.onething.domain.GoalSnapshot
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackfillPolicyTest {
    private val today = LocalDate.of(2028, 3, 1)
    private val yesterday = today.minusDays(1)
    private val goal = GoalSnapshot(7L, "读书", today.minusDays(20), null, emptySet())
    private val morning = LocalTime.of(11, 59, 59, 999_999_999)

    @Test fun yesterdayCanBeRecordedBeforeNoonEvenIfTodayIsAlreadyComplete() {
        assertTrue(goal.canBackfillYesterday(today, LocalTime.MIDNIGHT))
        assertTrue(goal.copy(completionDates = setOf(today)).canBackfillYesterday(today, morning))
        assertFalse(goal.canBackfillYesterday(today, LocalTime.NOON))
        assertFalse(goal.canBackfillYesterday(today, LocalTime.MAX))
    }

    @Test fun onlyActiveGoalThatExistedYesterdayAndMissedYesterdayIsEligible() {
        assertTrue(goal.copy(startDate = yesterday).canBackfillYesterday(today, morning))
        assertFalse(goal.copy(startDate = today).canBackfillYesterday(today, morning))
        assertFalse(goal.copy(endDate = today).canBackfillYesterday(today, morning))
        assertFalse(goal.copy(completionDates = setOf(yesterday)).canBackfillYesterday(today, morning))
    }

    @Test fun quotaCoversSevenRollingDatesAndDependsOnThisGoalOnly() {
        val previous = yesterday.minusDays(6)
        val withHistory = goal.copy(completionDates = setOf(previous), backfillDates = setOf(previous))
        assertFalse(withHistory.canBackfillYesterday(today, morning))
        assertTrue(withHistory.canBackfillYesterday(today.plusDays(1), morning))
        assertTrue(goal.copy(id = 8).canBackfillYesterday(today, morning))
    }
}
