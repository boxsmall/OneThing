package com.boxsmall.onething.notification

import com.boxsmall.onething.data.settings.AppSettings
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyReminderTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val due = ZonedDateTime.of(2026, 12, 19, 20, 0, 0, 0, zone)
    private val now = due.plusMinutes(1)
    private val settings = AppSettings(reminderEnabled = true, reminderHour = 20, reminderMinute = 0)
    private val registered = requireNotNull(
        planDailyReminder(due.minusHours(2), settings, 17L, 3L, false, false, null),
    )

    private fun replan(
        time: ZonedDateTime = now,
        prefs: AppSettings = settings,
        goal: Long? = 17L,
        generation: Long = 3L,
        completed: Boolean = false,
        posted: Boolean = false,
        pending: DailyReminder? = registered,
    ) = planDailyReminder(time, prefs, goal, generation, completed, posted, pending)

    @Test
    fun openingAppOrRefreshingAtAndAfterDueTimePreservesUndeliveredAlarm() {
        assertEquals(due.toInstant().toEpochMilli(), registered.dueMillis)
        assertFalse(registered.isDue(due.minusSeconds(1)))
        assertTrue(registered.isDue(due))
        assertEquals(registered, replan(time = due))
        assertEquals(registered, replan())
        assertEquals(registered, replan(time = due.plusHours(3), pending = replan()))
        assertEquals(registered, replan(prefs = settings.copy(hideWidgetName = true)))
    }

    @Test
    fun noCatchupAfterConsumptionCancellationCompletionOrUndoAfterDueTime() {
        val tomorrow = due.plusDays(1).toInstant().toEpochMilli()
        assertEquals(tomorrow, replan(pending = null)?.dueMillis)
        assertEquals(tomorrow, replan(posted = true)?.dueMillis)
        assertEquals(tomorrow, replan(completed = true)?.dueMillis)
        assertEquals(tomorrow, replan(pending = replan(completed = true))?.dueMillis)
        assertEquals(registered, replan(time = due.minusMinutes(1), pending = replan(completed = true)))
        val disabled = replan(prefs = settings.copy(reminderEnabled = false))
        assertNull(disabled)
        assertEquals(tomorrow, replan(pending = disabled)?.dueMillis)
    }

    @Test
    fun changedGoalSettingsTimezoneDayOrGenerationCannotResurrectOldRegistration() {
        val tomorrow = due.plusDays(1)
        assertNull(replan(goal = null))
        assertNull(replan(generation = -1))
        assertEquals(tomorrow.toInstant().toEpochMilli(), replan(goal = 18L)?.dueMillis)
        assertEquals(tomorrow.toInstant().toEpochMilli(), replan(generation = 4L)?.dueMillis)
        assertEquals(tomorrow.minusHours(1).toInstant().toEpochMilli(),
            replan(prefs = settings.copy(reminderHour = 19))?.dueMillis)
        assertEquals(due.plusHours(1).toInstant().toEpochMilli(),
            replan(prefs = settings.copy(reminderHour = 21))?.dueMillis)
        assertFalse(registered.isDue(now.plusDays(1)))
        assertEquals(tomorrow.toInstant().toEpochMilli(), replan(time = due.plusHours(4))?.dueMillis)
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertFalse(registered.isDue(now.withZoneSameInstant(tokyo)))
        assertEquals(tomorrow.withZoneSameLocal(tokyo).toInstant().toEpochMilli(),
            replan(time = now.withZoneSameInstant(tokyo))?.dueMillis)
    }

    @Test
    fun failureOfOneSystemServiceLeavesOtherUpdatesRunnable() {
        fun failingService(): Boolean = throw SecurityException("service unavailable")
        assertNull(systemUpdate { failingService() })
        assertEquals(true, systemUpdate { true })
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsPropagatedToTheCoroutine() {
        systemUpdate<Unit> { throw CancellationException("cancelled") }
    }
}
