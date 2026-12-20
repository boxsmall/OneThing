package com.boxsmall.onething.widget

import com.boxsmall.onething.domain.GoalSnapshot
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStateTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val goal = GoalSnapshot(7L, "阅读十分钟", today, null, emptySet(), "read")

    @Test
    fun compactSizesReserveTheActionOrDayCountAndLargerSizesAllowNames() {
        assertEquals(WidgetLayout.PILL, widgetLayout(110f, 40f))
        assertEquals(WidgetLayout.SMALL, widgetLayout(110f, 110f))
        assertEquals(WidgetLayout.CARD, widgetLayout(160f, 160f))
        assertEquals(WidgetLayout.CARD, widgetLayout(200f, 160f))
        assertEquals(WidgetLayout.STRIP, widgetLayout(280f, 64f))
    }

    @Test
    fun completedWidgetKeepsDaysAndIconButNeverTheName() {
        val finished = goal.copy(completionDates = setOf(today))
        for (hidden in listOf(false, true)) {
            val state = widgetState(finished, today, 2, hidden)
            assertEquals(WidgetState.Done(1, "read"), state)
            assertFalse(state.toString().contains(finished.name))
        }
    }

    @Test
    fun missingAndEndedGoalsOpenCreation() {
        assertEquals(WidgetState.Create, widgetState(null, today, 1, false))
        assertEquals(WidgetState.Create, widgetState(goal.copy(endDate = today), today, 1, false))
    }

    @Test
    fun readyStateBindsGoalDateAndRestoreGenerationAndRespectsHiddenName() {
        val state = widgetState(goal, today, 33, false) as WidgetState.Ready
        assertEquals(goal.id, state.goalId)
        assertEquals(goal.name, state.name)
        assertEquals("read", state.iconKey)
        assertEquals(today, state.today)
        assertEquals(33L, state.generation)
        assertFalse(state.interrupted)
        val hidden = widgetState(goal, today, 34, true) as WidgetState.Ready
        assertNull(hidden.name)
        assertEquals(34L, hidden.generation)
        assertFalse(hidden.toString().contains(goal.name))
    }

    @Test
    fun midnightUndoAndBackfillRecomputeStreakAndInterruption() {
        val dates = setOf(today.minusDays(2), today.minusDays(1), today)
        val done = goal.copy(startDate = today.minusDays(2), completionDates = dates)
        assertEquals(WidgetState.Done(3, "read"), widgetState(done, today, 1, false))
        val tomorrow = widgetState(done, today.plusDays(1), 1, false) as WidgetState.Ready
        assertFalse(tomorrow.interrupted)
        assertEquals(today.plusDays(1), tomorrow.today)
        val undone = done.copy(completionDates = dates - today)
        val interrupted = widgetState(undone, today.plusDays(1), 1, false) as WidgetState.Ready
        assertTrue(interrupted.interrupted)
        val backfilled = done.copy(backfillDates = setOf(today.minusDays(1)))
        assertEquals(WidgetState.Done(3, "read"), widgetState(backfilled, today, 1, false))
    }
}
