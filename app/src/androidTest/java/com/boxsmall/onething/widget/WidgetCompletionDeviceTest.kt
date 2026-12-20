package com.boxsmall.onething.widget

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.OneThingApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetCompletionDeviceTest {
    @Test
    fun staleActionsCannotCompleteAnotherGoalDayOrRestoredCopyAndWidgetIsUndoable() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val container = (context.applicationContext as OneThingApplication).container
        val repository = container.goalRepository
        repository.endActiveGoal()
        val id = repository.createGoal("桌面一键完成", "walk")
        try {
            val today = container.dateProvider.today()
            val current = WidgetState.Ready(id, today, container.actionGeneration, "桌面一键完成", "walk", false)
            val action = widgetCompletionIntent(context, current)
            val stale = listOf(
                current.copy(goalId = id + 1),
                current.copy(today = today.minusDays(1)),
                current.copy(generation = current.generation + 1),
            )
            for (previous in stale) {
                val oldIntent = widgetCompletionIntent(context, previous)
                assertNotEquals(oldIntent.data, action.data)
                context.sendBroadcast(oldIntent)
            }
            SystemClock.sleep(500)
            assertTrue(repository.observeActiveGoal().first()!!.completionDates.isEmpty())
            context.sendBroadcast(action)
            context.sendBroadcast(action)
            val deadline = SystemClock.elapsedRealtime() + 5_000
            while (SystemClock.elapsedRealtime() < deadline &&
                today !in repository.observeActiveGoal().first()!!.completionDates
            ) SystemClock.sleep(50)
            assertEquals(setOf(today), repository.observeActiveGoal().first()!!.completionDates)
            assertNull(container.completeToday("APP", id, today, current.generation))
            assertEquals("WIDGET", repository.undoToday(id, today))
        } finally {
            repository.endActiveGoal()
            container.refreshReminder()
        }
    }
}
