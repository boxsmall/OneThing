package com.boxsmall.onething.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import com.boxsmall.onething.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.boxsmall.onething.ui.theme.MutedInk
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.boxsmall.onething.domain.GoalStatsCalculator
import com.boxsmall.onething.domain.millisecondsUntilNextLocalDay
import com.boxsmall.onething.ui.theme.BrandGreen
import com.boxsmall.onething.ui.theme.Paper
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OneThingApp(
    viewModel: MainViewModel,
    reminderOpenGeneration: Int = 0,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val snackbar = remember { SnackbarHostState() }
    var page by rememberSaveable { mutableStateOf(AppPage.HOME) }
    var historyReturnPage by rememberSaveable { mutableStateOf(AppPage.HOME) }
    var endedGoalId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showEndConfirmation by rememberSaveable { mutableStateOf(false) }
    var showNotificationSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var backupReturn by rememberSaveable { mutableStateOf(AppPage.SETTINGS) }
    val backTarget = if (page == AppPage.BACKUP) backupReturn else backDestination(page, historyReturnPage)
    val widgetOffer by viewModel.widgetOffer.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    fun openSettings() {
        if (!openApplicationSettings(context)) {
            scope.launch { snackbar.showSnackbar("无法打开应用信息，请在系统设置中找到「一件」。") }
        }
    }
    var showWidgetSetup by rememberSaveable { mutableStateOf(false) }

    val awaitingChoice = state.settings?.let {
        it.analyticsConsent == null && (it.onboardingCompleted || reminderOpenGeneration > 0)
    } == true
    SystemDateRefreshEffect(onRefresh = viewModel::refreshSystemState)
    val active = state.activeGoal
    val settings = state.settings
    val restoreResult by viewModel.backupResult.collectAsStateWithLifecycle()
    val draft = if (settings != null && active == null) {
        rememberSaveable(saver = GoalDraft.Saver) {
            GoalDraft(settings.reminderEnabled, settings.reminderHour, settings.reminderMinute)
        }
    } else null
    LaunchedEffect(restoreResult) {
        val restored = (restoreResult as? BackupResult.Restored)?.settings
        if (restored != null && draft != null) {
            draft.name = ""
            draft.icon = "other"
            draft.changeReminder(restored.reminderEnabled, restored.reminderHour, restored.reminderMinute)
        }
    }
    val displayedDay = state.currentDate
    val resumedOwner = LocalLifecycleOwner.current
    LaunchedEffect(reminderOpenGeneration) {
        if (reminderOpenGeneration > 0) {
            page = AppPage.HOME
            endedGoalId = null
            showEndConfirmation = false
            showWidgetSetup = false
            viewModel.clearPreview()
            viewModel.dismissWidgetOffer()
        }
    }
    BackHandler(enabled = showEndConfirmation || state.showCelebration || backTarget != null) {
        if (showEndConfirmation) {
            showEndConfirmation = false
        } else if (state.showCelebration) {
            viewModel.dismissCelebration()
        } else {
            page = requireNotNull(backTarget)
        }
    }

    var requestingPermission by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            requestingPermission = false
            if (!granted) {
                showNotificationSettingsDialog = true
                viewModel.disableDeniedReminder()
            }
        },
    )

    val needsPermission = Build.VERSION.SDK_INT >= 33 && active != null &&
        settings?.onboardingCompleted == true && settings.reminderEnabled &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    val ready = !awaitingChoice && !state.operationInProgress && !requestingPermission &&
        !showNotificationSettingsDialog && !state.showCelebration
    LaunchedEffect(ready, needsPermission, active?.id) {
        if (ready && needsPermission) {
            requestingPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(resumedOwner, page, active?.id, active?.completionDates, ready, needsPermission, displayedDay) {
        if (ready && !needsPermission && page == AppPage.HOME && active != null) {
            resumedOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.showPendingFeedback() }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = Paper,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar, Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            when {
                state.loadFailed -> RecordLoadError(onRetry = viewModel::retryLoading)
                state.settings == null -> LoadingScreen()
                state.settings?.onboardingCompleted == false && reminderOpenGeneration == 0 -> WelcomeScreen(
                    busy = state.operationInProgress,
                    onContinue = viewModel::completeOnboarding,
                )
                page == AppPage.END_RESULT -> {
                    val endedGoal = state.history.firstOrNull { it.id == endedGoalId }
                    if (endedGoal == null) {
                        var delayed by remember(endedGoalId) { mutableStateOf(false) }
                        LaunchedEffect(endedGoalId) { delay(1500); delayed = true }
                        if (!delayed) LoadingScreen() else RecordLoadError(
                            onRetry = viewModel::retryLoading,
                            onHome = { endedGoalId = null; page = AppPage.HOME },
                        )
                    } else {
                        EndResultScreen(
                            goal = endedGoal,
                            today = state.currentDate,
                            onShared = viewModel::sharedCard,
                            onStartNext = {
                                endedGoalId = null
                                page = AppPage.HOME
                            },
                            onHistory = {
                                historyReturnPage = AppPage.END_RESULT
                                page = AppPage.HISTORY
                            },
                        )
                    }
                }
                state.activeGoal == null && (page == AppPage.HOME || page == AppPage.RECORD) -> CreateGoalScreen(
                    busy = state.operationInProgress,
                    hasHistory = state.history.isNotEmpty(),
                    initialReminderEnabled = state.settings?.reminderEnabled ?: true,
                    initialReminderHour = state.settings?.reminderHour ?: 20,
                    initialReminderMinute = state.settings?.reminderMinute ?: 0,
                    onCreate = viewModel::createGoal,
                    draft = requireNotNull(draft),
                    onRestore = { backupReturn = AppPage.HOME; page = AppPage.BACKUP },
                    onSettings = { page = AppPage.SETTINGS },
                    onHistory = {
                        historyReturnPage = AppPage.HOME
                        page = AppPage.HISTORY
                    },
                )
                page == AppPage.HISTORY -> HistoryScreen(
                    history = state.history,
                    today = state.currentDate,
                    returnLabel = when (historyReturnPage) {
                        AppPage.SETTINGS -> "返回设置"
                        AppPage.END_RESULT -> "返回结束结果"
                        else -> "返回创建目标"
                    },
                    onBack = { page = historyReturnPage },
                )
                page == AppPage.RECORD -> RecordScreen(
                    goal = requireNotNull(state.activeGoal),
                    today = state.currentDate,
                    onBack = { page = AppPage.HOME },
                )
                page == AppPage.SETTINGS -> SettingsScreen(
                    currentGoalName = state.activeGoal?.name.orEmpty(),
                    currentIconKey = state.activeGoal?.iconKey ?: "other",
                    onIconChange = viewModel::updateGoalIcon,
                    reminderEnabled = draft?.reminderEnabled ?: settings?.reminderEnabled ?: true,
                    reminderHour = draft?.reminderHour ?: settings?.reminderHour ?: 20,
                    reminderMinute = draft?.reminderMinute ?: settings?.reminderMinute ?: 0,
                    busy = state.operationInProgress,
                    onRenameGoal = viewModel::renameActiveGoal,
                    onReminderChange = { enabled, hour, minute ->
                        draft?.changeReminder(enabled, hour, minute)
                        viewModel.updateReminder(enabled, hour, minute)
                    },
                    onHistory = {
                        historyReturnPage = AppPage.SETTINGS
                        page = AppPage.HISTORY
                    },
                    onAbout = { page = AppPage.ABOUT },
                    onBackup = { backupReturn = AppPage.SETTINGS; page = AppPage.BACKUP },
                    onPrivacy = { page = AppPage.PRIVACY },
                    hideWidgetName = state.settings?.hideWidgetName == true,
                    onHideWidgetName = viewModel::setHideWidgetName,
                    onAddWidget = { showWidgetSetup = true },
                    onEndGoal = { showEndConfirmation = true },
                    onBack = { page = AppPage.HOME },
                    showReminderReliabilityGuidance = isXiaomiFamilyDevice(),
                    onOpenSystemSettings = ::openSettings,
                )
                page == AppPage.PRIVACY -> PrivacyScreen(
                    consent = state.settings?.analyticsConsent == true,
                    busy = state.operationInProgress,
                    onConsent = { enabled ->
                        if (!enabled && BuildConfig.ANALYTICS_AVAILABLE) {
                            // The SDK retains background work after disable(). The user confirmed
                            // exiting this app. Close only after the device-local opt-out is durable.
                            viewModel.withdrawAnalytics {
                                try {
                                    activity?.finishAndRemoveTask()
                                } finally {
                                    android.os.Process.killProcess(android.os.Process.myPid())
                                }
                            }
                        } else {
                            viewModel.setAnalyticsConsent(enabled)
                        }
                    },
                    onBack = { page = AppPage.SETTINGS },
                )
                page == AppPage.BACKUP -> BackupScreen(
                    viewModel = viewModel,
                    busy = state.operationInProgress,
                    today = state.currentDate,
                    onBack = { page = backupReturn },
                    returnLabel = if (backupReturn == AppPage.HOME) "返回创建目标" else "返回设置",
                    onHome = { page = AppPage.HOME },
                )
                page == AppPage.ABOUT -> AboutScreen(
                    onBack = { page = AppPage.SETTINGS },
                )
                else -> HomeScreen(
                    goal = requireNotNull(state.activeGoal),
                    today = state.currentDate,
                    busy = state.operationInProgress,
                    onComplete = { viewModel.completeToday(active?.id, displayedDay) },
                    onSettings = { page = AppPage.SETTINGS },
                    onRecord = { page = AppPage.RECORD },
                    onUndo = { active?.let { viewModel.undoToday(it.id, displayedDay) } },
                    beforeNoon = state.beforeNoon,
                    onBackfill = { active?.let { viewModel.backfillYesterday(it.id, displayedDay) } },
                    onInterrupted = if (awaitingChoice) null else viewModel::reportInterrupted,
                )
            }

            if (state.showCelebration) {
                val streak = state.activeGoal?.let { goal ->
                    GoalStatsCalculator.calculate(goal.completionDates, state.currentDate).currentStreak
                } ?: 1
                CompletionOverlay(
                    currentStreak = state.completionFeedback?.currentStreak ?: streak,
                    firstCompletion = state.completionFeedback?.firstCompletion == true,
                    previousDay = state.completionFeedback?.previousDay == true,
                    onDismiss = viewModel::dismissCelebration,
                    onUndo = { active?.let { viewModel.undoToday(it.id, displayedDay) } },
                )
            }

            if (showEndConfirmation) {
                state.activeGoal?.let { goal ->
                    EndGoalConfirmationScreen(
                        goal = goal,
                        today = state.currentDate,
                        busy = state.operationInProgress,
                        onConfirm = {
                            val goalId = state.activeGoal?.id
                            showEndConfirmation = false
                            viewModel.endGoal {
                                endedGoalId = goalId
                                page = AppPage.END_RESULT
                            }
                        },
                        onDismiss = { showEndConfirmation = false },
                    )
                }
            }
        }
    }

    if (awaitingChoice) {
        AnalyticsChoiceDialog(
            busy = state.operationInProgress,
            onChoice = viewModel::setAnalyticsConsent,
            errorMessage = state.message,
        )
    } else if (showNotificationSettingsDialog) {
        val close = { showNotificationSettingsDialog = false }
        FormDialog(onDismiss = close) {
            ScreenHeader("每日提醒", close)
            Spacer(Modifier.height(24.dp))
            val saved = settings?.reminderEnabled == false
            ToggleCard("提醒通知", checked = false, enabled = false, subtitle = if (saved) "已关闭" else "未获系统授权") {}
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(24.dp))
            DetailCard {
                Text("通知权限未开启", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                Text(if (saved) "提醒已关闭。你仍然可以在应用或桌面上打卡。" else "当前无法发送通知，仍可正常打卡。", color = MutedInk)
                Spacer(Modifier.height(12.dp))
                Text("1. 在系统设置中允许「一件」发送通知。")
                Text("2. 回到一件，重新开启每日提醒。")
                TextButton(onClick = { close(); openSettings() }) { Text("打开系统设置", color = com.boxsmall.onething.ui.theme.Forest) }
                TextButton(onClick = close) { Text("稍后", color = MutedInk) }
            }
            Spacer(Modifier.weight(1f))
        }
    } else if (showWidgetSetup) {
        WidgetSetupDialog(
            xiaomi = isXiaomiFamilyDevice(),
            fromSettings = page == AppPage.SETTINGS,
            onOpenAppInfo = { openApplicationSettings(context) },
            onDismiss = { showWidgetSetup = false },
            goal = active,
            busy = state.operationInProgress,
            hideName = settings?.hideWidgetName == true,
            onHideNameChange = viewModel::setHideWidgetName,
            today = displayedDay,
        )
    } else if (widgetOffer != null && widgetOffer == active?.id && page == AppPage.HOME &&
        !requestingPermission && !needsPermission && !state.showCelebration
    ) {
        LaunchedEffect(widgetOffer) {
            showWidgetSetup = boundWidgetIds(context)?.isNotEmpty() != true
            viewModel.dismissWidgetOffer()
        }
    }
}

private fun isXiaomiFamilyDevice(): Boolean =
    listOf(Build.MANUFACTURER, Build.BRAND).any { value ->
        value.lowercase(Locale.ROOT) in setOf("xiaomi", "redmi", "poco")
    }

private fun openApplicationSettings(context: Context): Boolean = runCatching {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )
}.isSuccess

@Composable
private fun SystemDateRefreshEffect(onRefresh: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var clockChangeGeneration by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                clockChangeGeneration += 1
                onRefresh()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(lifecycleOwner, clockChangeGeneration) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            onRefresh()
            while (true) {
                delay(untilNextHomeRefresh(ZonedDateTime.now()))
                onRefresh()
            }
        }
    }
}

@Composable
private fun RecordLoadError(onRetry: () -> Unit, onHome: (() -> Unit)? = null) {
    FormPage {
        Spacer(Modifier.weight(1f))
        BrandMark()
        Spacer(Modifier.height(30.dp))
        Text("暂时无法读取记录", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text("请稍后重试，或重新打开应用。", color = MutedInk)
        FormGap()
        PrimaryButton("重新读取", true, onClick = onRetry)
        if (onHome != null) FormLink("返回首页", onHome)
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = BrandGreen)
    }
}

internal fun untilNextHomeRefresh(now: ZonedDateTime): Long =
    if (now.toLocalTime() < LocalTime.NOON) {
        Duration.between(now, now.with(LocalTime.NOON)).toMillis().coerceAtLeast(1L)
    } else {
        millisecondsUntilNextLocalDay(now)
    }
