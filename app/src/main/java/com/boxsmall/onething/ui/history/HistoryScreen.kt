package com.boxsmall.onething.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.domain.GoalStatsCalculator
import com.boxsmall.onething.ui.theme.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

internal data class GoalSummary(val end: LocalDate, val duration: Long, val completed: Int, val longest: Int)

internal fun GoalSnapshot.summary(today: LocalDate): GoalSummary {
    // Match the end date used by GoalDao.end even after a clock rollback.
    val end = endDate ?: maxOf(startDate, today, completionDates.maxOrNull() ?: startDate)
    val stats = GoalStatsCalculator.calculate(completionDates, end)
    return GoalSummary(end, ChronoUnit.DAYS.between(startDate, end) + 1, stats.totalCompletedDays, stats.longestStreak)
}

private val dateFormat = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.ROOT)

private fun GoalSnapshot.range(end: LocalDate) = "${startDate.format(dateFormat)}  —  ${end.format(dateFormat)}"

@Composable
internal fun DetailCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = Color.White, contentColor = Ink, border = BorderStroke(1.dp, Hairline),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

@Composable
internal fun DetailLink(
    text: String,
    onClick: () -> Unit,
    color: Color = MutedInk,
    enabled: Boolean = true,
    arrow: Boolean = false,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(text, color = if (enabled) color else MutedInk, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge)
        if (arrow) Text(" ›", color = color)
    }
}

@Composable
internal fun DetailValue(label: String, value: String, color: Color = Ink) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MutedInk, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(8.dp))
        Text(value, Modifier.weight(1.15f), color = color, textAlign = TextAlign.End,
            fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun EndResultScreen(
    goal: GoalSnapshot,
    today: LocalDate,
    onStartNext: () -> Unit,
    onHistory: () -> Unit,
    onShared: () -> Unit = {},
) {
    val summary = remember(goal, today) { goal.summary(today) }
    val empty = summary.completed == 0
    FormPage { compact ->
        Spacer(Modifier.height(if (compact) 36.dp else 72.dp))
        Box(Modifier.height(108.dp), contentAlignment = Alignment.Center) {
            if (empty) GoalIconImage(goal.iconKey) else BrandMark(success = true)
        }
        Spacer(Modifier.height(22.dp))
        Text(if (empty) "这件事已结束" else "这段记录已保存",
            style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Text(goal.name, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(if (empty) "本次没有打卡记录。\n目标已保存在「我的历史」。"
            else "${summary.duration} 天里，完成了 ${summary.completed} 天。",
            color = MutedInk, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(if (empty) 24.dp else 48.dp))
        SummaryCardActions(goal, onShared)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(28.dp))
        PrimaryButton(text = "开始下一件事", enabled = true, onClick = onStartNext)
        Spacer(Modifier.height(4.dp))
        DetailLink("查看我的历史 ›", onHistory)
    }
}

private object HistoryArrangement : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var y = 0
        sizes.forEachIndexed { i, size ->
            outPositions[i] = if (i == sizes.lastIndex) maxOf(y, totalSize - size) else y
            y += size
        }
    }
}

@Composable
internal fun HistoryScreen(
    history: List<GoalSnapshot>,
    today: LocalDate,
    returnLabel: String,
    onBack: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = HistoryArrangement,
        ) {
            item { ScreenHeader("我的历史", onBack) }
            if (history.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().fillParentMaxHeight(.68f),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        BrandMark()
                        Spacer(Modifier.height(28.dp))
                        Text("还没有结束过的目标", style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Text("结束一件事后，\n你可以在这里回顾这段记录。", color = MutedInk,
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                item {
                    Text("已结束的目标会保存在这里。", Modifier.padding(top = 20.dp, bottom = 6.dp),
                        color = MutedInk, style = MaterialTheme.typography.bodyMedium)
                }
                items(history, key = { it.id }) { goal -> HistoryCard(goal, today) }
            }
            item { DetailLink(returnLabel, onBack, Ink, arrow = true) }
        }
    }
}

@Composable
private fun HistoryCard(goal: GoalSnapshot, today: LocalDate) {
    val summary = remember(goal, today) { goal.summary(today) }
    DetailCard(Modifier.padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GoalIconImage(goal.iconKey, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(goal.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(5.dp))
                Text(goal.range(summary.end), color = MutedInk, fontSize = 12.sp)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = LocalDensity.current.fontScale
            SummaryMetrics(summary, vertical = maxWidth.value / scale < 260f || summary.duration >= 10000)
        }
    }
}

@Composable
private fun SummaryMetrics(summary: GoalSummary, vertical: Boolean) {
    val values = listOf("目标历时" to summary.duration, "累计完成" to summary.completed.toLong(),
        "最长连续" to summary.longest.toLong())
    fun color(index: Int) = if (index == 1 && summary.completed > 0) Forest else Ink
    if (vertical) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            values.forEachIndexed { index, (label, days) -> DetailValue(label, "$days 天", color(index)) }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            values.forEachIndexed { index, (label, days) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$days 天", color = color(index), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(label, color = MutedInk, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun EndGoalConfirmationScreen(
    goal: GoalSnapshot,
    today: LocalDate,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val summary = remember(goal, today) { goal.summary(today) }
    Surface(Modifier.fillMaxSize(), color = Paper, contentColor = Ink) {
        FormPage {
            ScreenHeader("结束这件事", onDismiss)
            Spacer(Modifier.height(40.dp))
            GoalIconImage(goal.iconKey, 60.dp)
            Spacer(Modifier.height(20.dp))
            Text(goal.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Text(goal.range(summary.end), color = MutedInk, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(28.dp))
            DetailCard { SummaryMetrics(summary, vertical = true) }
            Spacer(Modifier.height(24.dp))
            Text("结束后，记录会保存在「我的历史」。\n你可以开始下一件事。", color = MutedInk,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(32.dp))
            PrimaryButton("继续坚持", !busy, containerColor = Hairline, contentColor = Ink, onClick = onDismiss)
            Spacer(Modifier.height(14.dp))
            PrimaryButton("确认结束", !busy, containerColor = Danger, contentColor = Color.White, onClick = onConfirm)
        }
    }
}
