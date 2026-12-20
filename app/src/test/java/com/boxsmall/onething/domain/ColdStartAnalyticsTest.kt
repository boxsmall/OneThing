package com.boxsmall.onething.domain

import com.boxsmall.onething.core.AnalyticsBackend
import com.boxsmall.onething.core.AnalyticsConsentGate
import com.boxsmall.onething.core.ConsentAnalytics
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class ColdStartAnalyticsTest {
    private val recorded = mutableListOf<String>()
    private val tracker = ConsentAnalytics(object : AnalyticsBackend {
        override fun start() { recorded += "start" }
        override fun stop() { recorded += "stop" }
        override fun send(event: String, fields: Map<String, String>) {
            recorded += "$event/${fields["source"]}/${fields["streak"]}"
        }
    })
    private val day = LocalDate.of(2026, 12, 19)
    private val restore = Mutex()
    private var written = false
    private val ready = CompletableDeferred<Boolean>()

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val gate = AnalyticsConsentGate(tracker, { ready.await() }, Dispatchers.Unconfined, scope = scope)
    private val action = CompleteTodayUseCase(
        restore, { 4L },
        { _, _, _ -> if (written) null else CompletionFeedback(2, false).also { written = true } },
        gate::forAction,
    ) { _, _, _ -> }

    @Test fun widgetArrivesWhilePersistedConsentIsLoading() = runBlocking {
        gate.initialize()
        val first = async(start = CoroutineStart.UNDISPATCHED) { action("WIDGET", 9, day, 4) }
        assertTrue(written)
        assertFalse(restore.isLocked)
        ready.complete(true)
        assertNotNull(first.await())
        assertNull(action("APP", 9, day, null))
        assertEquals(listOf("start", "complete/widget/2-6"), recorded)
    }

    @Test fun actionCanInitializeBeforeApplicationAndReportOnce() = runBlocking {
        ready.complete(true)
        assertNotNull(action("NOTIFICATION", 9, day, 4))
        gate.initialize()
        assertNull(action("WIDGET", 9, day, 4))
        assertEquals(listOf("start", "complete/notification/2-6"), recorded)
    }

    @Test fun authorizingDuringWriteDoesNotReplayThatAction() = runBlocking {
        ready.complete(false)
        restore.lock()
        val first = async(start = CoroutineStart.UNDISPATCHED) { action("APP", 9, day, null) }
        gate.change(true) { assertTrue(recorded.isEmpty()) }
        restore.unlock()
        assertNotNull(first.await())
        assertEquals(listOf("start"), recorded)
    }

    @Test fun withdrawalStopsAnInFlightCompletionBeforeWaitingForRestoreLock() = runBlocking {
        ready.complete(true)
        restore.lock()
        val first = async(start = CoroutineStart.UNDISPATCHED) { action("APP", 9, day, null) }
        val withdrawal = async(start = CoroutineStart.UNDISPATCHED) {
            gate.change(false) {
                restore.lock()
                restore.unlock()
            }
        }
        assertEquals(listOf("start", "stop"), recorded)
        restore.unlock()
        withTimeout(2000L) {
            assertNotNull(first.await())
            withdrawal.await()
        }
        gate.initialize()
        assertEquals(listOf("start", "stop"), recorded)
    }

    @Test fun readFailureOrTimeoutNeverBlocksLocalWriteOrQueuesEvents() = runBlocking {
        for (timeout in listOf(false, true)) {
            val worker = CoroutineScope(Dispatchers.Unconfined)
            val slow = AnalyticsConsentGate(tracker, {
                if (timeout) awaitCancellation() else throw IOException()
            }, Dispatchers.Unconfined, timeoutMillis = 25L, scope = worker)
            val complete = CompleteTodayUseCase(
                restore, { 4L }, { _, _, _ -> CompletionFeedback(1, false) }, slow::forAction,
            ) { _, _, _ -> }
            assertNotNull(withTimeout(2000L) { complete("WIDGET", 9, day, 4) })
            worker.cancel()
        }
        gate.change(true) {}
        assertEquals(listOf("start"), recorded)
    }

    @Test fun cannotStartBeforeSuccessfulConsentSave() = runBlocking {
        try {
            gate.change(true) { throw IOException() }
            fail("A failed consent change must reach the caller")
        } catch (_: IOException) {
            assertNotNull(action("APP", 9, day, null))
            assertTrue(recorded.isEmpty())
        }
    }

    @Test fun lateDiskGrantCannotUndoWithdrawal() = runBlocking {
        val local = async(start = CoroutineStart.UNDISPATCHED) { action("WIDGET", 9, day, 4) }
        assertTrue(written)
        gate.change(false) {}
        ready.complete(true)
        assertNotNull(local.await())
        assertTrue(recorded.isEmpty())
    }

    @Test fun laterApprovalCannotClaimColdActionWhileReadingConsent() = runBlocking {
        val local = async(start = CoroutineStart.UNDISPATCHED) { action("APP", 9, day, null) }
        gate.change(true) {}
        ready.complete(false)
        assertNotNull(local.await())
        assertEquals(listOf("start"), recorded)
    }

    @Test fun blockingSdkStartupRunsOutsideLocalTransactionAndNeverReplaysOnTimeout() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val backend = object : AnalyticsBackend {
            override fun start() {
                started.countDown()
                check(release.await(4, TimeUnit.SECONDS))
            }
            override fun stop() = Unit
            override fun send(event: String, fields: Map<String, String>) { recorded += event }
        }
        val worker = CoroutineScope(Dispatchers.Default)
        val cold = AnalyticsConsentGate(ConsentAnalytics(backend), { true }, Dispatchers.Unconfined,
            timeoutMillis = 50L, scope = worker)
        val complete = CompleteTodayUseCase(
            restore, { 4L }, { _, _, _ -> CompletionFeedback(1, false) }, cold::forAction,
        ) { _, _, _ -> }
        try {
            cold.initialize()
            assertTrue(withContext(Dispatchers.IO) { started.await(2, TimeUnit.SECONDS) })
            assertNotNull(withTimeout(1500L) { complete("WIDGET", 9, day, 4) })
            assertFalse(restore.isLocked)
        } finally {
            release.countDown()
            worker.coroutineContext[kotlinx.coroutines.Job]!!.children.toList().forEach { it.join() }
            worker.cancel()
        }
        assertTrue(recorded.isEmpty())
    }
}
