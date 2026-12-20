package com.boxsmall.onething.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.boxsmall.onething.ui.theme.*

@Composable
internal fun WidgetPlacementGuide(xiaomi: Boolean, appName: String) {
    Column(Modifier.fillMaxWidth()) {
        PlacementStep(
            "01", "打开小组件列表",
            if (xiaomi) "在桌面空白处双指捏合，点「添加小部件」。"
            else "长按桌面空白处，点「小组件」或「小工具」。",
        ) { gesture(pinch = xiaomi) }
        HorizontalDivider(color = Hairline)
        PlacementStep(
            "02", "找到「$appName」",
            if (xiaomi) "在列表中搜索。找不到时，打开「全部」，再点「安卓小部件」。"
            else "在列表中搜索应用名，或向下滑动查找。",
            previewName = appName,
        ) { widgetList() }
        HorizontalDivider(color = Hairline)
        PlacementStep(
            "03", "拖到桌面空位",
            "长按组件，拖到 2 × 2 的空位后松手。拖不动时，先解锁桌面布局。",
        ) { placement() }
    }
}

@Composable
private fun PlacementStep(
    number: String,
    title: String,
    body: String,
    previewName: String? = null,
    illustration: DrawScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 12.dp)) {
        val stacked = maxWidth < 256.dp || LocalDensity.current.fontScale > 1.3f
        val small = stacked || maxWidth < 310.dp
        val details: @Composable () -> Unit = {
            Text(body, color = MutedInk, style = MaterialTheme.typography.bodyMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (small) 12.dp else 16.dp)) {
                // Decorative miniature only. The full instructions beside it follow the user's font size.
                Box(Modifier.size(if (small) 76.dp else 92.dp).clearAndSetSemantics {}
                    .background(BrandGreenSoft, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.matchParentSize()) {
                        scale(size.width / 92f, pivot = Offset.Zero) { illustration() }
                    }
                    if (previewName != null) {
                        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            BrandMark(size = if (small) 20.dp else 24.dp)
                            val labelSize = with(LocalDensity.current) { (if (small) 12.dp else 14.dp).toSp() }
                            Text(previewName, fontSize = labelSize, lineHeight = labelSize * 1.25f,
                                color = Ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(number, color = Forest, style = MaterialTheme.typography.labelLarge)
                        Text(title, color = Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    if (!stacked) details()
                }
            }
            if (stacked) details()
        }
    }
}

private fun DrawScope.tile(x: Float, y: Float, width: Float, height: Float, radius: Float, color: Color) {
    drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(radius))
}

private fun DrawScope.gesture(pinch: Boolean) {
    for (y in listOf(10f, 70f)) {
        repeat(4) { i -> tile(10f + i * 20f, y, 12f, 12f, 4f, Color.White) }
    }
    val middle = Offset(46f, 46f)
    if (pinch) {
        // Two touch points move towards one another on the same diagonal.
        for (angle in listOf(-26f, 154f)) {
            rotate(angle, middle) {
                drawCircle(BrandYellow.copy(alpha = .32f), 11f, Offset(18f, 46f))
                drawCircle(BrandYellow, 7f, Offset(18f, 46f))
                val tip = Offset(40f, 46f)
                drawLine(Forest, Offset(28f, 46f), tip, 2.6f, StrokeCap.Round)
                drawLine(Forest, Offset(35f, 41f), tip, 2.6f, StrokeCap.Round)
                drawLine(Forest, Offset(35f, 51f), tip, 2.6f, StrokeCap.Round)
            }
        }
    } else {
        drawCircle(Color.White, 20f, middle)
        drawCircle(BrandYellow.copy(alpha = .32f), 14f, middle)
        drawCircle(BrandYellow, 9f, middle)
        drawArc(Forest, -90f, 285f, false, Offset(26f, 26f), Size(40f, 40f),
            style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.widgetList() {
    for (y in listOf(8f, 66f)) {
        tile(13f, y, 66f, 18f, 6f, Color.White.copy(alpha = .85f))
        tile(18f, y + 4f, 10f, 10f, 3f, Hairline)
        tile(34f, y + 7f, 29f, 4f, 2f, Hairline)
    }
    tile(6f, 30f, 80f, 32f, 9f, Color.White)
    drawRoundRect(Forest, Offset(6f, 30f), Size(80f, 32f), CornerRadius(9f), style = Stroke(1.6f))
}

private fun DrawScope.placement() {
    // Four grid cells form the target. The widget and arrow stay clear of the surrounding icons.
    repeat(4) { row ->
        repeat(4) { col ->
            if (row < 2 || col >= 2) {
                val target = row < 2 && col >= 2
                tile(11f + col * 19f, 11f + row * 19f, 13f, 13f, 4f,
                    if (target) BrandGreen.copy(alpha = .2f) else Color.White)
            }
        }
    }
    drawRoundRect(Forest, Offset(46f, 8f), Size(38f, 38f), CornerRadius(8f),
        style = Stroke(width = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
    rotate(-7f, Offset(27f, 65f)) {
        tile(8f, 46f, 38f, 38f, 9f, Color.White)
        drawRoundRect(Forest, Offset(8f, 46f), Size(38f, 38f), CornerRadius(9f), style = Stroke(1.4f))
        drawCircle(BrandGreen, 5f, Offset(27f, 56f))
        tile(19f, 64f, 16f, 2.6f, 1.3f, Ink)
        tile(14f, 71f, 26f, 8f, 4f, BrandYellow)
    }
    val tip = Offset(64f, 28f)
    drawLine(Forest, Offset(44f, 48f), tip, 3f, StrokeCap.Round)
    drawLine(Forest, Offset(54f, 28f), tip, 3f, StrokeCap.Round)
    drawLine(Forest, Offset(64f, 38f), tip, 3f, StrokeCap.Round)
}
