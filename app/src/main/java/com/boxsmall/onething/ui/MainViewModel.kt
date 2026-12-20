package com.boxsmall.onething.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.boxsmall.onething.AppContainer
import com.boxsmall.onething.backup.BackupPreview
import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.domain.CompletionFeedback
import com.boxsmall.onething.domain.GoalIcon
import com.boxsmall.onething.domain.GoalSnapshot
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val currentDate: LocalDate,
    val settings: AppSettings? = null,
    val activeGoal: GoalSnapshot? = null,
    val history: List<GoalSnapshot> = emptyList(),
    val operationInProgress: Boolean = false,
    val showCelebration: Boolean = false,
    val completionFeedback: CompletionFeedback? = null,
    val message: String? = null,
    val beforeNoon: Boolean = false,
    val loadFailed: Boolean = false,
)

class MainViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val transientState = MutableStateFlow(TransientState())
    private data class ClockState(val day: LocalDate, val beforeNoon: Boolean)
    private fun clock() = ClockState(container.dateProvider.today(), LocalTime.now() < LocalTime.NOON)
    private val currentDate = MutableStateFlow(clock())
    private val createdGoal = MutableStateFlow<Long?>(null)
    internal val widgetOffer = createdGoal.asStateFlow()

    internal data class ImportPreview(val data: BackupPreview, val fromSnapshot: Boolean)
    private val preview = MutableStateFlow<ImportPreview?>(null)
    private var previewGeneration = 0L
    internal val backupPreview = preview.asStateFlow()

    internal val backupResult = MutableStateFlow<BackupResult?>(null)
    private val loadAttempt = MutableStateFlow(0)

    fun retryLoading() {
        loadAttempt.value++
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MainUiState> = loadAttempt.flatMapLatest {
        observeState().catch {
            emit(MainUiState(currentDate = currentDate.value.day, loadFailed = true))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(currentDate = currentDate.value.day),
    )

    private fun observeState() = combine(
        container.settingsStore.settings,
        container.goalRepository.observeActiveGoal(),
        container.goalRepository.observeHistory(),
        transientState,
        currentDate,
    ) { settings, activeGoal, history, transient, today ->
        MainUiState(
            currentDate = today.day,
            beforeNoon = today.beforeNoon,
            settings = settings,
            activeGoal = activeGoal,
            history = history,
            operationInProgress = transient.operationInProgress,
            showCelebration = transient.showCelebration,
            completionFeedback = transient.completionFeedback,
            message = transient.message,
        )
    }

    fun refreshSystemState() {
        val now = clock()
        if (now.day != currentDate.value.day && transientState.value.showCelebration) dismissCelebration()
        currentDate.value = now
        viewModelScope.launch { readOptional { container.refreshReminder() } }
    }

    fun completeOnboarding() = launchOperation {
        container.settingsStore.completeOnboarding()
    }

    fun createGoal(
        name: String,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        iconKey: String = "other",
    ) = launchOperation {
        // A widget can open the creation form directly, before the initial welcome screen.
        if (uiState.value.settings?.onboardingCompleted == false) container.settingsStore.completeOnboarding()
        val toggled = uiState.value.settings?.reminderEnabled != reminderEnabled
        container.settingsStore.updateReminder(
            enabled = reminderEnabled,
            hour = reminderHour,
            minute = reminderMinute,
        )
        createdGoal.value = container.goalRepository.createGoal(name, iconKey)
        if (toggled) track("reminder_toggle", mapOf("enabled" to reminderEnabled.toString()))
        track("goal_create", mapOf("icon" to GoalIcon.fromKey(iconKey).key))
    }

    fun dismissWidgetOffer() {
        createdGoal.value = null
    }

    fun setHideWidgetName(value: Boolean) = launchOperation {
        container.settingsStore.setHideWidgetName(value)
    }

    // Keep the exact target shown on screen. A late click must not act on tomorrow's goal.
    fun completeToday(
        goalId: Long? = uiState.value.activeGoal?.id,
        date: LocalDate = uiState.value.currentDate,
    ) = launchOperation {
        if (goalId == null) return@launchOperation
        val feedback = container.completeToday(expectedGoalId = goalId, expectedDate = date)
        if (feedback == null) {
            // The widget, notification or day boundary may have won the race.
            refreshSystemState()
        } else if (currentDate.value.day == date) {
            transientState.value = TransientState(showCelebration = true, completionFeedback = feedback)
        }
    }

    fun dismissCelebration() {
        transientState.value = TransientState()
    }

    fun showPendingFeedback() {
        if (transientState.value.showCelebration || transientState.value.operationInProgress) return
        viewModelScope.launch {
            val feedback = readOptional { container.takePendingFeedback() } ?: return@launch
            if (!transientState.value.operationInProgress && !transientState.value.showCelebration) {
                transientState.value = TransientState(showCelebration = true, completionFeedback = feedback)
            }
        }
    }

    fun undoToday(goalId: Long, date: LocalDate) {
        if (transientState.value.showCelebration) dismissCelebration()
        launchOperation {
            check(container.undoToday(goalId, date)) { "今天没有可以撤销的记录" }
        }
    }

    fun backfillYesterday(goalId: Long, date: LocalDate) = launchOperation {
        check(container.backfillYesterday(goalId, date)) { "已无法补记昨天，请检查日期或补记次数" }
    }

    fun endGoal(onEnded: () -> Unit = {}) = launchOperation {
        val goal = checkNotNull(uiState.value.activeGoal) { "当前目标不存在" }
        check(container.endGoal()) { "当前目标不存在" }
        track("goal_end", mapOf(
            "days" to countBand(ChronoUnit.DAYS.between(goal.startDate, uiState.value.currentDate) + 1),
            "total" to countBand(goal.completionDates.size.toLong()),
        ))
        onEnded()
    }

    fun renameActiveGoal(name: String) = launchOperation {
        check(container.goalRepository.renameActiveGoal(name)) { "当前目标不存在" }
    }

    fun updateGoalIcon(iconKey: String) = launchOperation {
        check(container.goalRepository.updateActiveIcon(iconKey)) { "当前目标不存在" }
    }

    fun updateReminder(enabled: Boolean, hour: Int, minute: Int) = launchOperation {
        val toggled = uiState.value.settings?.reminderEnabled != enabled
        container.settingsStore.updateReminder(enabled, hour, minute)
        if (toggled) track("reminder_toggle", mapOf("enabled" to enabled.toString()))
    }

    // A permission result is not a user tap and must survive an overlapping feedback animation.
    fun disableDeniedReminder() {
        viewModelScope.launch {
            try {
                container.settingsStore.disableReminder()
                track("reminder_toggle", mapOf("enabled" to "false"))
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                transientState.value = transientState.value.copy(message = "未能保存提醒设置，请稍后重试。")
            }
        }
    }

    fun reportInterrupted(gap: Int) {
        val bucket = when {
            gap <= 1 -> "1"
            gap < 7 -> "2-6"
            else -> "7+"
        }
        track("interrupted_view", mapOf("gap" to bucket))
    }

    private fun track(event: String, params: Map<String, String> = emptyMap()) {
        // A statistics failure must never turn a committed action into an apparent failure.
        runCatching { container.analyticsTracker.track(event, params) }
    }

    fun sharedCard() = track("share_card")

    fun setAnalyticsConsent(value: Boolean) = launchOperation { container.setAnalyticsConsent(value) }

    fun withdrawAnalytics(onSaved: () -> Unit) = launchOperation {
        container.withdrawAnalytics(onSaved)
    }

    fun exportBackup(uri: Uri, csv: Boolean) = launchOperation {
        if (csv) container.backupManager.exportCsv(uri) else container.backupManager.exportJson(uri)
        track("backup_export")
        transientState.value = TransientState(message = if (csv) "已导出表格" else "已导出备份")
    }

    // Secondary reads must not turn an unavailable data store into a process crash.
    private suspend fun <T> readOptional(read: suspend () -> T): T? = try {
        read()
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        null
    }

    suspend fun hasSnapshot() = readOptional { container.backupManager.hasSnapshot() } ?: false

    fun previewBackup(uri: Uri?) = launchOperation {
        clearPreview()
        val generation = previewGeneration
        val incoming = try {
            if (uri == null) container.backupManager.previewSnapshot() else container.backupManager.preview(uri)
        } catch (error: Exception) {
            if (error is CancellationException || uri == null) throw error
            if (generation == previewGeneration) backupResult.value = BackupResult.Unreadable
            return@launchOperation
        }
        if (generation == previewGeneration) preview.value = ImportPreview(incoming, fromSnapshot = uri == null)
    }

    fun clearPreview() {
        previewGeneration++
        backupResult.value = null
        preview.value = null
    }

    fun confirmRestore() = launchOperation {
        val source = preview.value ?: return@launchOperation
        val selected = source.data
        preview.value = null
        container.backupManager.restore(selected)
        track("backup_import")
        backupResult.value = BackupResult.Restored(
            selected.goalCount, selected.completionCount, source.fromSnapshot, selected.data.settings,
        )
        refreshSystemState()
    }

    fun clearMessage() {
        transientState.value = transientState.value.copy(message = null)
    }

    private fun launchOperation(block: suspend () -> Unit) {
        if (transientState.value.operationInProgress || transientState.value.showCelebration) return
        transientState.value = TransientState(operationInProgress = true)
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess {
                    if (!transientState.value.showCelebration) {
                        transientState.value = transientState.value.copy(operationInProgress = false)
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    transientState.value = TransientState(
                        message = when (error) {
                            is java.io.IOException -> "文件读写失败，请检查存储空间和文件权限后重试。"
                            is SecurityException -> "无法访问所选内容，请检查权限后重试。"
                            else -> error.message?.takeIf { it.length <= 72 && it.isNotEmpty() && it.first() in '\u4e00'..'\u9fff' }
                                ?: "操作未完成，请稍后重试。"
                        },
                    )
                }
        }
    }

    private data class TransientState(
        val operationInProgress: Boolean = false,
        val showCelebration: Boolean = false,
        val completionFeedback: CompletionFeedback? = null,
        val message: String? = null,
    )

    class Factory(
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(MainViewModel::class.java))
            return MainViewModel(container) as T
        }
    }
}

internal fun countBand(value: Long): String = when {
    value <= 0 -> "0"
    value == 1L -> "1"
    value < 7L -> "2-6"
    value < 30L -> "7-29"
    else -> "30+"
}
