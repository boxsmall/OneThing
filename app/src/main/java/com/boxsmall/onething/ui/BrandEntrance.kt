package com.boxsmall.onething.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.boxsmall.onething.R
import com.boxsmall.onething.ui.theme.*

/** A cold-process entrance; the host remembers dismissal across recreation. */
@Composable
internal fun BrandEntrance(onFinished: () -> Unit) {
    var elapsed by remember { mutableLongStateOf(0L) }
    val latestFinish by rememberUpdatedState(onFinished)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) latestFinish()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        if (!ValueAnimator.areAnimatorsEnabled()) { latestFinish(); return@LaunchedEffect }
        val start = withFrameNanos { it }
        while (elapsed < 1200L) {
            withFrameNanos { elapsed = (it - start) / 1_000_000 }
        }
        latestFinish()
    }
    val enter = (elapsed / 420f).coerceIn(0f, 1f)
    val fade = ((1200 - elapsed) / 180f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().testTag("brand-entrance")
        .graphicsLayer { alpha = fade }.background(Paper)
        .clickable(onClickLabel = "进入一件", onClick = onFinished),
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.ic_launcher_foreground), "一件品牌标识",
                Modifier.size(160.dp).graphicsLayer {
                    alpha = enter; scaleX = .9f + .1f * enter; scaleY = scaleX
                })
            Column(Modifier.graphicsLayer { alpha = ((elapsed - 180) / 360f).coerceIn(0f, 1f) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("一件", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text("一次，只坚持一件事。", color = MutedInk, fontSize = 15.sp)
            }
        }
    }
}
