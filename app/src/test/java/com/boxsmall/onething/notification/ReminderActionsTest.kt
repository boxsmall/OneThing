package com.boxsmall.onething.notification

import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.domain.GoalSnapshot
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderActionsTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val goal = GoalSnapshot(15, "阅读", today, null, emptySet())
    private val settings = AppSettings(snoozeDate = today.toEpochDay(), snoozeCountToday = 1)

    @Test
    fun picksTitleBodyFromPreviousDaysIncludingBackfills() {
        assertEquals("今天还没打卡，做完后点一下。", ReminderPolicy.message(goal, today))
        val interrupted = goal.copy(startDate = today.minusDays(3))
        assertEquals("今天继续就好，做完后点一下。", ReminderPolicy.message(interrupted, today))
        val streak = interrupted.copy(
            completionDates = setOf(today.minusDays(1), today.minusDays(2), today.minusDays(3)),
            backfillDates = setOf(today.minusDays(1)),
        )
        assertEquals("已经连续 3 天了，今天做完再打卡。", ReminderPolicy.message(streak, today))
        assertEquals("今天还没打卡，做完后点一下。", ReminderPolicy.message(
            streak.copy(completionDates = streak.completionDates - today.minusDays(3)), today,
        ))
    }

    @Test
    fun snoozeUsesElapsedHourTwiceWithinDayAndStopsAtEleven() {
        val now = today.atTime(22, 59, 59).atZone(ZoneId.of("Asia/Shanghai"))
        assertEquals(now.plusHours(1), ReminderPolicy.snoozeAt(now, 0))
        assertEquals(now.plusHours(1), ReminderPolicy.snoozeAt(now, 1))
        assertNull(ReminderPolicy.snoozeAt(now, 2))
        assertNull(ReminderPolicy.snoozeAt(now.plusSeconds(1), 0))
        assertEquals(1, ReminderPolicy.snoozeCount(settings, today))
        assertEquals(0, ReminderPolicy.snoozeCount(settings, today.plusDays(1)))
    }

    @Test
    fun rejectsOtherGoalDayGenerationAndOldSnoozeOrCompletedTarget() {
        val target = ReminderTarget(goal.id, today.toEpochDay(), 1, 42)
        assertTrue(target.matches(goal, today, settings, 42))
        assertFalse(target.matches(goal, today, settings, 43))
        assertFalse(target.matches(goal, today.plusDays(1), settings, 42))
        assertFalse(target.matches(null, today, settings, 42))
        assertFalse(target.matches(goal.copy(id = 16), today, settings, 42))
        assertFalse(target.matches(goal.copy(endDate = today), today, settings, 42))
        assertFalse(target.matches(goal.copy(completionDates = setOf(today)), today, settings, 42))
        assertFalse(target.matches(goal, today, settings.copy(snoozeCountToday = 2), 42))
        assertFalse(target.matches(goal, today, settings.copy(reminderEnabled = false), 42))
    }
}
