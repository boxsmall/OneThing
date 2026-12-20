package com.boxsmall.onething

import android.app.Application
import com.boxsmall.onething.widget.refreshWidgets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class OneThingApplication : Application() {
    private var brandEntranceClaimed = false
    fun claimBrandEntrance(): Boolean {
        if (brandEntranceClaimed) return false
        brandEntranceClaimed = true
        return true
    }
    val container: AppContainer by lazy { AppContainer(this) }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            runCatching { container.backupManager.recoverPendingRestore() }
            container.loadConsent()
            combine(
                container.settingsStore.settings,
                container.goalRepository.observeActiveGoal(),
            ) { settings, activeGoal -> settings to activeGoal }
                .retryWhen { cause, attempt ->
                    if (cause is CancellationException || cause !is Exception) return@retryWhen false
                    delay((attempt + 1).coerceAtMost(30) * 1000L)
                    true
                }
                .collectLatest { (settings, activeGoal) ->
                    runCatching { container.applyReminderState(settings, activeGoal) }
                    try {
                        refreshWidgets(this@OneThingApplication)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: RuntimeException) {
                        // A failing launcher must not cancel future reminder or widget updates.
                    }
                }
        }
    }
}
