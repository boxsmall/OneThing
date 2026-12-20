package com.boxsmall.onething.ui

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import com.boxsmall.onething.R
import com.boxsmall.onething.domain.CompletionFeedback
import com.boxsmall.onething.ui.theme.*
import kotlinx.coroutines.delay

@Composable
internal fun CompletionOverlay(
    currentStreak: Int,
    onDismiss: () -> Unit,
    firstCompletion: Boolean = false,
    onUndo: (() -> Unit)? = null,
    previousDay: Boolean = false,
) {
    val feedback = remember(currentStreak, firstCompletion, previousDay) {
        CompletionFeedback(currentStreak, firstCompletion, previousDay)
    }
    val resource = when (currentStreak) {
        3 -> R.raw.complete_streak_3
        7 -> R.raw.complete_streak_7
        30 -> R.raw.complete_streak_30
        else -> R.raw.complete_success
    }
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(resource))
    val reducedMotion = remember { !ValueAnimator.areAnimatorsEnabled() }
    val haptic = LocalHapticFeedback.current
    val accessibility = LocalAccessibilityManager.current
    val holdUntil = accessibility?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = 3000L, containsIcons = true, containsText = true, containsControls = true,
    ) ?: 3000L
    var elapsed by remember { mutableLongStateOf(0L) }
    var exitStarted by remember { mutableStateOf<Long?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    val latestDismiss by rememberUpdatedState(onDismiss)
    val finish = {
        if (!dismissed) {
            dismissed = true
            latestDismiss()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) finish()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        val started = SystemClock.uptimeMillis()
        while (!dismissed) {
            elapsed = SystemClock.uptimeMillis() - started
            if (exitStarted == null && elapsed >= holdUntil - 200L) exitStarted = elapsed
            if (exitStarted?.let { elapsed - it >= 200L } == true) finish()
            delay(16)
        }
    }
    val alpha = when {
        reducedMotion -> 1f
        exitStarted != null -> (1f - (elapsed - requireNotNull(exitStarted)) / 200f).coerceIn(0f, 1f)
        else -> (elapsed / 180f).coerceIn(0f, 1f)
    }
    Box(
        Modifier.fillMaxSize().testTag("completion-overlay")
            .semantics { liveRegion = LiveRegionMode.Polite }
            .graphicsLayer { this.alpha = alpha }
            .background(Paper)
            .clickable(role = Role.Button, onClickLabel = "返回首页") {
                if (exitStarted == null) exitStarted = elapsed
            },
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val compact = maxHeight < 620.dp
            val viewport = maxHeight
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .heightIn(min = viewport).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1.2f))
                Box(Modifier.size(if (compact) 160.dp else 220.dp), contentAlignment = Alignment.Center) {
                    if (composition != null && !reducedMotion) {
                        LottieAnimation(composition, progress = { (elapsed / 3000f).coerceAtMost(0.9333f) },
                            modifier = Modifier.fillMaxSize())
                    } else {
                        BrandMark(success = true)
                    }
                }
                Column(
                    Modifier.graphicsLayer {
                        this.alpha = if (reducedMotion) 1f else ((elapsed - 1200) / 240f).coerceIn(0f, 1f)
                    }.heightIn(min = 86.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (previousDay) Text(feedback.subtitle, color = MutedInk, fontSize = 17.sp)
                    Text(feedback.title, color = Ink, fontSize = if (compact) 24.sp else 30.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (!previousDay && feedback.subtitle.isNotEmpty()) {
                        Text(feedback.subtitle, color = MutedInk, fontSize = 17.sp, textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (previousDay) {
                    TextButton(onClick = finish) { Text("返回首页", color = Ink, fontWeight = FontWeight.Bold) }
                } else if (onUndo != null) {
                    TextButton(
                        enabled = !dismissed && exitStarted == null,
                        onClick = {
                            dismissed = true
                            onUndo()
                        },
                        modifier = Modifier.testTag("overlay-undo"),
                    ) { Text("撤销今日打卡", color = MutedInk, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.weight(.8f))
            }
        }
    }
}
