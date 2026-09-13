package com.boxsmall.onething.ui

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
) {
    val feedback = remember(currentStreak, firstCompletion) { CompletionFeedback(currentStreak, firstCompletion) }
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
            .semantics { contentDescription = "完成反馈。${feedback.title}，连续第 $currentStreak 天，${feedback.subtitle}" }
            .graphicsLayer { this.alpha = alpha }
            .background(Paper)
            .clickable(role = Role.Button, onClickLabel = "返回已完成首页") {
                if (exitStarted == null) exitStarted = elapsed
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.widthIn(max = 250.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                if (composition != null && !reducedMotion) {
                    LottieAnimation(composition, progress = { (elapsed / 3000f).coerceAtMost(0.9333f) },
                        modifier = Modifier.fillMaxSize())
                } else {
                    // Static successful state also covers malformed or unavailable animation assets.
                    Text("✓", color = BrandGreen, fontSize = 80.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(
                Modifier.graphicsLayer { this.alpha = if (reducedMotion) 1f else ((elapsed - 1800) / 300f).coerceIn(0f, 1f) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(feedback.title, color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text("连续第 $currentStreak 天", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Text(feedback.subtitle, color = MutedInk, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
