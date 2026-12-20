package com.boxsmall.onething.core

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Capture eligibility at entry, and only report once the local transaction has committed. */
internal fun interface ActionAnalytics {
    suspend fun track(event: String, fields: Map<String, String>)
}

/** One startup read shared by the application, receivers and foreground actions. */
internal class AnalyticsConsentGate(
    private val tracker: ConsentAnalytics,
    private val readConsent: suspend () -> Boolean,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val timeoutMillis: Long = 750L,
    scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
) : AnalyticsTracker {
    private sealed interface State {
        object Loading : State
        object Off : State
        object On : State
        class Changing : State
    }
    private val state = AtomicReference<State>(if (tracker.available) State.Loading else State.Off)
    private val changes = Mutex()
    private val disabled = ActionAnalytics { _, _ -> }
    private val enabled = ActionAnalytics { event, fields -> track(event, fields) }

    // This job belongs to the process. A slow SDK cannot hold up a Room transaction or its lock.
    private val startup = scope.async(start = CoroutineStart.LAZY) {
        val allowed = try {
            readConsent()
        } catch (_: Exception) {
            false
        }
        if (!allowed) {
            state.compareAndSet(State.Loading, State.Off)
            false
        } else withContext(main) {
            if (state.get() != State.Loading) return@withContext false
            tracker.update(true)
            state.compareAndSet(State.Loading, State.On)
        }
    }

    fun initialize() {
        if (state.get() == State.Loading) startup.start()
    }

    fun forAction(): ActionAnalytics = when (state.get()) {
        State.Off, is State.Changing -> disabled
        State.On -> enabled
        State.Loading -> {
            startup.start()
            ActionAnalytics { event, fields ->
                // Never replay after a new opt-in. Only a pre-existing grant can qualify this action.
                if (withTimeoutOrNull(timeoutMillis) { startup.await() } == true) track(event, fields)
            }
        }
    }

    override fun track(event: String, fields: Map<String, String>) {
        if (state.get() == State.On) tracker.track(event, fields)
    }

    suspend fun change(allowed: Boolean, save: suspend () -> Unit) = withContext(NonCancellable) {
        // Invalidate any outstanding startup read before waiting for persistence or the main thread.
        val choice = State.Changing()
        state.set(choice)
        changes.withLock {
            if (!allowed) withContext(main) { tracker.update(false) }
            save()
            if (allowed) withContext(main) {
                if (state.get() === choice) {
                    tracker.update(true)
                    state.compareAndSet(choice, State.On)
                }
            } else {
                state.compareAndSet(choice, State.Off)
            }
        }
    }
}
