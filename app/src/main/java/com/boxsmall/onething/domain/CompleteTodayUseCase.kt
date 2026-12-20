package com.boxsmall.onething.domain

import com.boxsmall.onething.core.ActionAnalytics
import com.boxsmall.onething.core.EventPolicy
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** App, widget, and notification operations share one gate with full backup replacement. */
internal class CompleteTodayUseCase(
    private val mutex: Mutex,
    private val generation: () -> Long,
    private val write: suspend (String, Long, LocalDate) -> CompletionFeedback?,
    private val eventsForAction: () -> ActionAnalytics,
    private val rememberMilestone: (Long, LocalDate, CompletionFeedback) -> Unit,
) {
    suspend operator fun invoke(
        source: String,
        goalId: Long?,
        date: LocalDate?,
        expectedGeneration: Long?,
    ): CompletionFeedback? {
        if (goalId == null || date == null) return null
        if (source !in setOf("APP", "WIDGET", "NOTIFICATION")) return null
        if (source != "APP" && expectedGeneration == null) return null
        val analytics = eventsForAction()
        val receipt = mutex.withLock {
            if (expectedGeneration != null && generation() != expectedGeneration) return null
            val feedback = write(source, goalId, date) ?: return null
            if (source != "APP" && feedback.currentStreak in setOf(3, 7, 30)) {
                rememberMilestone(goalId, date, feedback)
            }
            feedback
        }
        analytics.track("complete", mapOf(
            "source" to source.lowercase(),
            "streak" to EventPolicy.streak(receipt.currentStreak),
        ))
        return receipt
    }
}
