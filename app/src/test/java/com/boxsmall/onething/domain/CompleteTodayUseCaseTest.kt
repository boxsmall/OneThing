package com.boxsmall.onething.domain

import com.boxsmall.onething.core.ActionAnalytics
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.*
import org.junit.Test

class CompleteTodayUseCaseTest {
    private val date = LocalDate.of(2026, 12, 19)
    private var delivered = 0
    private var writes = 0
    private var milestones = 0
    private val action = CompleteTodayUseCase(
        Mutex(),
        { 12L },
        { _, id, day ->
            if (id != 3L || day != date || writes != 0) null
            else CompletionFeedback(7, false).also { writes++ }
        },
        { eventRecorder },
        { _, _, _ -> milestones++ },
    )

    private val eventRecorder = ActionAnalytics { event, fields ->
        assertEquals("complete", event)
        assertEquals("7-29", fields["streak"])
        delivered++
    }

    @Test fun concurrentEntryPointsHaveOneReceiptAndEvent() = runBlocking {
        val receipts = List(60) { i ->
            async(Dispatchers.Default) {
                action(listOf("APP", "WIDGET", "NOTIFICATION")[i % 3], 3, date, 12)
            }
        }.awaitAll()
        assertEquals(1, receipts.count { it != null })
        assertEquals(1, writes)
        assertEquals(1, delivered)
    }

    @Test fun staleBackupDateGoalAndMissingGenerationNeverWrite() = runBlocking {
        assertNull(action("NOTIFICATION", 3, date, 11))
        assertNull(action("WIDGET", 3, date, null))
        assertNull(action("NOTIFICATION", 2, date, 12))
        assertNull(action("WIDGET", 3, date.minusDays(1), 12))
        assertNull(action("BACKFILL", 3, date, 12))
        assertEquals(0, writes)
        assertEquals(0, delivered)
        assertEquals(0, milestones)
    }

    @Test fun externalMilestoneIsSavedOnlyOnSuccessfulWrite() = runBlocking {
        assertNotNull(action("WIDGET", 3, date, 12))
        assertNull(action("NOTIFICATION", 3, date, 12))
        assertEquals(1, milestones)
    }

    @Test fun foregroundDoesNotQueueASecondAnimation() = runBlocking {
        assertNotNull(action("APP", 3, date, null))
        assertEquals(0, milestones)
    }
}
