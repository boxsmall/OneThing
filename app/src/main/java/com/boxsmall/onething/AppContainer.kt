package com.boxsmall.onething

import android.content.Context
import androidx.core.content.edit
import android.annotation.SuppressLint
import com.boxsmall.onething.backup.BackupManager
import com.boxsmall.onething.core.AnalyticsConsentGate
import com.boxsmall.onething.core.AnalyticsTracker
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.core.EventPolicy
import com.boxsmall.onething.core.SystemDateProvider
import com.boxsmall.onething.core.buildAnalytics
import com.boxsmall.onething.data.GoalRepository
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.data.settings.SettingsStore
import com.boxsmall.onething.domain.CompleteTodayUseCase
import com.boxsmall.onething.domain.CompletionFeedback
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.notification.ReminderScheduler
import com.boxsmall.onething.notification.ReminderScheduleResult
import com.boxsmall.onething.notification.reminderScheduleDecision
import com.boxsmall.onething.widget.refreshWidgets
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AppContainer(context: Context, val dateProvider: DateProvider = SystemDateProvider()) {
    private val app = context.applicationContext
    private val database = OneThingDatabase.create(app)
    private val actions = app.getSharedPreferences("completion_actions", Context.MODE_PRIVATE)
    private val restoreMutex = Mutex()
    val settingsStore = SettingsStore(app)
    private val consent = AnalyticsConsentGate(buildAnalytics(app), settingsStore::readAnalyticsConsent)
    val analyticsTracker: AnalyticsTracker get() = consent
    val reminderScheduler = ReminderScheduler(app)
    val goalRepository = GoalRepository(
        database = database,
        goalDao = database.goalDao(),
        completionDao = database.completionDao(),
        dateProvider = dateProvider,
    )

    @Volatile private var restoring = false
    val actionGeneration: Long get() =
        if (restoring) -1L else actions.getLong("generation", 0L)

    // SharedPreferences.edit(commit = true) does not report a failed write.
    @SuppressLint("UseKtx")
    private fun invalidateOldActions(next: Long) {
        check(actions.edit().clear().putLong("generation", next).commit())
    }

    val backupManager = BackupManager(
        app, database, settingsStore, dateProvider,
        beforeRestore = {
            val next = actionGeneration + 1
            restoring = true
            // Invalidate existing desktop and notification actions before changing any rows.
            invalidateOldActions(next)
            reminderScheduler.resetAfterRestore()
        },
        afterRestore = {
            restoring = false
            runCatching { refreshReminder() }
            runCatching { refreshWidgets(app) }
        },
        restoreMutex = restoreMutex,
    )

    private val completion = CompleteTodayUseCase(
        restoreMutex,
        { actionGeneration },
        goalRepository::completeTodayWithFeedback,
        consent::forAction,
    ) { id, date, feedback ->
        actions.edit {
            putLong("goal", id)
            putLong("day", date.toEpochDay())
            putInt("streak", feedback.currentStreak)
        }
    }

    suspend fun completeToday(
        source: String = "APP",
        expectedGoalId: Long? = null,
        expectedDate: LocalDate? = null,
        expectedGeneration: Long? = null,
    ): CompletionFeedback? {
        if (source != "APP" && (expectedGoalId == null || expectedDate == null)) return null
        val id = expectedGoalId ?: goalRepository.observeActiveGoal().first()?.id ?: return null
        val date = expectedDate ?: dateProvider.today()
        return completion(source, id, date, expectedGeneration)
    }

    private fun clearFeedback() {
        actions.edit { remove("goal").remove("day").remove("streak") }
    }

    suspend fun takePendingFeedback(): CompletionFeedback? = restoreMutex.withLock {
        val id = actions.getLong("goal", -1L)
        if (id < 0L) return@withLock null
        val date = LocalDate.ofEpochDay(actions.getLong("day", 0L))
        val streak = actions.getInt("streak", 0)
        val goal = goalRepository.observeActiveGoal().first()
        clearFeedback()
        if (goal?.id != id || date !in goal.completionDates || dateProvider.today() < date ||
            streak !in setOf(3, 7, 30)
        ) return@withLock null
        CompletionFeedback(streak, false, previousDay = date < dateProvider.today())
    }

    suspend fun endGoal(): Boolean = restoreMutex.withLock {
        if (!goalRepository.endActiveGoal()) return@withLock false
        clearFeedback()
        true
    }

    suspend fun undoToday(goalId: Long, today: LocalDate): Boolean {
        val events = consent.forAction()
        val source = restoreMutex.withLock {
            val original = goalRepository.undoToday(goalId, today) ?: return false
            clearFeedback()
            original
        }
        events.track("undo", mapOf("source" to source.lowercase()))
        return true
    }

    suspend fun backfillYesterday(goalId: Long, today: LocalDate): Boolean {
        val events = consent.forAction()
        val receipt = restoreMutex.withLock {
            val feedback = goalRepository.backfillYesterday(goalId, today) ?: return false
            // The committed Room history, not this convenience preference, controls eligibility.
            try {
                settingsStore.setLastBackfillEpochDay(today.toEpochDay())
            } catch (_: IOException) {
                // A failure updating the hint must not report an already committed backfill as failed.
            }
            feedback
        }
        events.track("complete", mapOf(
            "source" to "backfill", "streak" to EventPolicy.streak(receipt.currentStreak),
        ))
        return true
    }

    internal fun loadConsent() = consent.initialize()

    suspend fun setAnalyticsConsent(value: Boolean) = consent.change(value) {
        settingsStore.setAnalyticsConsent(value)
    }

    /** Only the explicit exit confirmation calls this. First-run refusal stays in the app. */
    internal suspend fun withdrawAnalytics(onSaved: () -> Unit) = consent.change(false) {
        restoreMutex.withLock {
            settingsStore.setAnalyticsConsent(false)
            withContext(Dispatchers.Main.immediate) { onSaved() }
        }
    }

    internal fun applyReminderState(
        settings: AppSettings,
        activeGoal: GoalSnapshot?,
    ): ReminderScheduleResult {
        val decision = reminderScheduleDecision(settings, activeGoal, dateProvider.today())
        return reminderScheduler.applySettings(
            settings = settings.copy(reminderEnabled = decision.enabled),
            skipToday = decision.skipToday,
            activeGoalId = activeGoal?.id,
            generation = actionGeneration,
        )
    }

    internal suspend fun refreshReminder(): ReminderScheduleResult =
        applyReminderState(
            settings = settingsStore.settings.first(),
            activeGoal = goalRepository.observeActiveGoal().first(),
        )
}
