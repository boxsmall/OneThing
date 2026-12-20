package com.boxsmall.onething.ui

import com.boxsmall.onething.domain.GoalSnapshot
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class GoalSummaryTest {
    private val day = LocalDate.of(2026, 12, 19)
    private val empty = GoalSnapshot(1L, "阅读", day, null, emptySet())

    @Test fun noCheckInsStillHasAnInclusiveDuration() {
        assertEquals(GoalSummary(day, 1, 0, 0), empty.summary(day))
    }

    @Test fun archivedStatisticsUseTheRecordedEndAndIncludeBackfillsOnlyOnce() {
        val goal = empty.copy(
            startDate = day.minusDays(9),
            endDate = day,
            completionDates = setOf(day.minusDays(5), day.minusDays(2), day.minusDays(1), day),
            backfillDates = setOf(day.minusDays(1)),
        )
        assertEquals(GoalSummary(day, 10, 4, 3), goal.summary(day.plusMonths(3)))
    }

    @Test fun endingAfterClockRollbackMatchesLatestKnownCompletion() {
        val goal = empty.copy(completionDates = setOf(day.plusDays(2)))
        assertEquals(GoalSummary(day.plusDays(2), 3, 1, 1), goal.summary(day.minusDays(1)))
        assertEquals(GoalSummary(day, 1, 0, 0), empty.summary(day.minusDays(1)))
    }
}
