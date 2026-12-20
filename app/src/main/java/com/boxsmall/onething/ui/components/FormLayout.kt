package com.boxsmall.onething.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.boxsmall.onething.R
import com.boxsmall.onething.ui.theme.BrandGreen
import com.boxsmall.onething.ui.theme.MutedInk
import com.boxsmall.onething.ui.theme.Paper

@Composable
internal fun BrandMark(success: Boolean = false, size: Dp = 108.dp) {
    Image(
        painterResource(R.drawable.ic_launcher_foreground),
        if (success) "已完成" else "一件品牌标识",
        Modifier.size(size).drawWithContent {
            drawContent()
            if (success) {
                // Match the dot in the 108-unit launcher vector after its 0.85 scale.
                val unit = this.size.width / 108f
                val center = Offset(77.8f * unit, 74.4f * unit)
                drawCircle(BrandGreen, 7.7f * unit, center)
                val middle = center + Offset(-1f, 2.4f) * unit
                drawLine(Color.White, center + Offset(-3.4f, 0f) * unit, middle, 1.45f * unit, StrokeCap.Round)
                drawLine(Color.White, middle, center + Offset(3.6f, -2.6f) * unit, 1.45f * unit, StrokeCap.Round)
            }
        },
    )
}

@Composable
internal fun FormPage(
    modifier: Modifier = Modifier,
    columnModifier: Modifier = Modifier,
    content: @Composable ColumnScope.(compact: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val viewport = maxHeight
        val compact = maxWidth < 360.dp || viewport < 680.dp || LocalDensity.current.fontScale > 1.25f
        // A weighted gap takes only spare space. Large text and the IME can still scroll.
        Column(
            columnModifier.widthIn(max = 520.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).heightIn(min = viewport)
                .padding(horizontal = if (compact) 16.dp else 24.dp, vertical = if (compact) 12.dp else 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content(compact) }
    }
}

@Composable
internal fun FormDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.(Boolean) -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        FormPage(Modifier.background(Paper).windowInsetsPadding(WindowInsets.safeDrawing), content = content)
    }
}

@Composable
internal fun ColumnScope.FormGap() {
    Spacer(Modifier.height(24.dp))
    Spacer(Modifier.weight(1f))
}

@Composable
internal fun FormLink(label: String, onClick: () -> Unit) {
    Spacer(Modifier.height(4.dp))
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = MutedInk)
    }
}
