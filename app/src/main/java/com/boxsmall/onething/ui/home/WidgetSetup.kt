package com.boxsmall.onething.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.widget.OneThingWidgetReceiver
import com.boxsmall.onething.widget.requestPinWidget
import com.boxsmall.onething.widget.supportsWidgetPinning
import com.boxsmall.onething.widget.widgetBindingChanges
import com.boxsmall.onething.widget.widgetState
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private enum class WidgetStep { PREVIEW, WAITING, HELP, MANUAL, SUCCESS }
internal enum class WidgetBinding { UNKNOWN, UNCHANGED, ADDED }

internal fun boundWidgetIds(context: Context): IntArray? = runCatching {
    AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, OneThingWidgetReceiver::class.java))
}.getOrNull()

internal fun widgetBinding(before: IntArray?, after: IntArray?): WidgetBinding = when {
    before == null || after == null -> WidgetBinding.UNKNOWN
    after.any { it !in before } -> WidgetBinding.ADDED
    else -> WidgetBinding.UNCHANGED
}

private fun goToDesktop(context: Context): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    })
}.isSuccess

@Composable
internal fun WidgetSetupDialog(
    xiaomi: Boolean,
    fromSettings: Boolean,
    onOpenAppInfo: () -> Boolean,
    onDismiss: () -> Unit,
    goal: GoalSnapshot? = null,
    hideName: Boolean = false,
    today: LocalDate = LocalDate.now(),
    busy: Boolean = false,
    onHideNameChange: (Boolean) -> Unit = {},
    context: Context = LocalContext.current,
    readIds: () -> IntArray? = { boundWidgetIds(context) },
    canPin: () -> Boolean = { supportsWidgetPinning(context) },
    onPin: () -> Boolean = { requestPinWidget(context) },
    openHome: () -> Boolean = { goToDesktop(context) },
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var step by rememberSaveable { mutableStateOf(WidgetStep.PREVIEW) }
    var manualOrigin by rememberSaveable { mutableStateOf(WidgetStep.PREVIEW) }
    var baseline by rememberSaveable { mutableStateOf(readIds()) }
    var supported by remember { mutableStateOf(canPin()) }
    var visitedInfo by rememberSaveable { mutableStateOf(false) }
    var infoFailed by rememberSaveable { mutableStateOf(false) }
    var homeFailed by rememberSaveable { mutableStateOf(false) }
    var visitedHome by rememberSaveable { mutableStateOf(false) }
    var requestFailed by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<WidgetBinding?>(null) }
    var checks by remember { mutableIntStateOf(0) }
    val readCurrentIds by rememberUpdatedState(readIds)
    val supportsPin by rememberUpdatedState(canPin)

    // Re-entering from Settings, rotating, or receiving a delayed launcher update
    // can only verify a placement. Only the two explicit add buttons request one.
    LaunchedEffect(lifecycle, step, checks) {
        if (step == WidgetStep.SUCCESS) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            widgetBindingChanges.collectLatest {
                supported = supportsPin()
                if (step == WidgetStep.PREVIEW) {
                    baseline = readCurrentIds()
                    return@collectLatest
                }
                val waiting = step == WidgetStep.WAITING
                val intervals = if (waiting) listOf(0L, 350L, 650L, 1500L) else listOf(0L)
                for (pause in intervals) {
                    delay(pause)
                    val binding = widgetBinding(baseline, readCurrentIds())
                    if (binding == WidgetBinding.ADDED) {
                        step = WidgetStep.SUCCESS
                        return@collectLatest
                    }
                    result = binding
                }
                if (waiting) step = WidgetStep.HELP
            }
        }
    }

    fun showManual(failed: Boolean = false) {
        requestFailed = failed
        manualOrigin = step
        visitedHome = false
        homeFailed = false
        step = WidgetStep.MANUAL
    }
    fun startPlacement(manual: Boolean) {
        if (step != WidgetStep.PREVIEW && step != WidgetStep.HELP) return
        val ids = readIds()
        // A late confirmation between the last check and the retry tap wins.
        if (widgetBinding(baseline, ids) == WidgetBinding.ADDED) {
            step = WidgetStep.SUCCESS
            return
        }
        if (step == WidgetStep.HELP && (ids == null || baseline == null)) {
            result = WidgetBinding.UNKNOWN
            return
        }
        if (step == WidgetStep.PREVIEW) baseline = ids
        result = null
        supported = canPin()
        when {
            manual || !supported -> showManual()
            onPin() -> step = WidgetStep.WAITING
            else -> showManual(failed = true)
        }
    }
    fun visitDesktop() {
        homeFailed = !openHome()
        if (!homeFailed && step == WidgetStep.SUCCESS) {
            onDismiss()
        } else if (!homeFailed) {
            visitedHome = true
            checks++
        }
    }
    fun back() {
        when (step) {
            WidgetStep.SUCCESS, WidgetStep.PREVIEW -> onDismiss()
            WidgetStep.MANUAL -> step = manualOrigin
            else -> step = WidgetStep.PREVIEW
        }
    }

    val state = widgetState(goal, today, 0, hideName)
    when (step) {
        WidgetStep.PREVIEW -> WidgetOfferDialog(
            onAdd = { startPlacement(manual = false) }, onSkip = onDismiss,
            hideName = hideName, goal = goal, onHideNameChange = onHideNameChange,
            busy = busy, today = today, fromSettings = fromSettings, supported = supported,
            existing = baseline?.size ?: 0, onManual = { startPlacement(manual = true) },
        )
        WidgetStep.WAITING -> WidgetWaitingPage(onBack = ::back, onHelp = { step = WidgetStep.HELP })
        WidgetStep.HELP -> WidgetHelpPage(
            onBack = ::back, xiaomi = xiaomi, visitedInfo = visitedInfo, infoFailed = infoFailed,
            unknown = result == WidgetBinding.UNKNOWN, homeFailed = homeFailed,
            onInfo = {
                infoFailed = !onOpenAppInfo()
                visitedInfo = !infoFailed
            },
            onRetry = { startPlacement(manual = false) },
            onManual = { showManual() }, onHome = ::visitDesktop,
        )
        WidgetStep.MANUAL -> WidgetManualPage(
            onBack = ::back, xiaomi = xiaomi, homeFailed = homeFailed, visited = visitedHome,
            unknown = result == WidgetBinding.UNKNOWN, requestFailed = requestFailed, onHome = ::visitDesktop,
        )
        WidgetStep.SUCCESS -> WidgetSuccessPage(
            state = state, fromSettings = fromSettings, onDismiss = onDismiss,
            homeFailed = homeFailed, onHome = ::visitDesktop,
        )
    }
}
