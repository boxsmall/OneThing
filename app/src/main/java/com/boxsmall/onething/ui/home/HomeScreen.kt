package com.boxsmall.onething.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.domain.GoalProgressCalculator
import com.boxsmall.onething.domain.GoalProgressKind
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.domain.GoalStatsCalculator
import com.boxsmall.onething.domain.WeekWindow
import com.boxsmall.onething.ui.theme.BrandGreen
import com.boxsmall.onething.ui.theme.BrandGreenSoft
import com.boxsmall.onething.ui.theme.BrandYellow
import com.boxsmall.onething.ui.theme.Forest
import com.boxsmall.onething.ui.theme.Hairline
import com.boxsmall.onething.ui.theme.Ink
import com.boxsmall.onething.ui.theme.MutedInk
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun HomeScreen(
    goal: GoalSnapshot,
    today: LocalDate,
    busy: Boolean,
    onComplete: () -> Unit,
    onSettings: () -> Unit,
    onRecord: () -> Unit,
    onUndo: () -> Unit = {},
    beforeNoon: Boolean = false,
    onBackfill: () -> Unit = {},
    onInterrupted: ((Int) -> Unit)? = null,
) {
    val progress = GoalProgressCalculator.calculate(goal, today)
    val completedToday = progress.kind == GoalProgressKind.ACTIVE_DONE
    val interrupted = progress.kind == GoalProgressKind.ACTIVE_INTERRUPTED
    val stats = remember(goal.completionDates, today) {
        GoalStatsCalculator.calculate(goal.completionDates.filterTo(mutableSetOf()) { it <= today }, today)
    }
    val tooEarly = today < goal.startDate
    val canBackfill = beforeNoon && goal.canBackfillYesterday(today, LocalTime.MIN)
    var confirmationDay by rememberSaveable(goal.id, today) { mutableStateOf<Long?>(null) }
    var expired by rememberSaveable(goal.id, today, beforeNoon) { mutableStateOf(false) }
    LaunchedEffect(canBackfill, beforeNoon) {
        if (!canBackfill && confirmationDay != null) {
            expired = !beforeNoon
            confirmationDay = null
        }
    }
    if (interrupted && onInterrupted != null) {
        LaunchedEffect(goal.id, today) { onInterrupted(progress.gapDays) }
    }
    if (canBackfill && confirmationDay == today.toEpochDay()) {
        BackfillConfirmation(goal, today.minusDays(1), busy, onCancel = { confirmationDay = null }) {
            confirmationDay = null
            onBackfill()
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize().testTag("home-screen"), contentAlignment = Alignment.TopCenter) {
        val height = maxHeight
        val compact = maxWidth < 360.dp || maxHeight < 660.dp || LocalDensity.current.fontScale > 1.25f
        val dateText = today.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE))
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = height).padding(horizontal = if (compact) 16.dp else 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(dateText, Modifier.weight(1f), color = Ink, fontSize = if (compact) 12.sp else 14.sp)
                TextButton(onClick = onSettings, modifier = Modifier.semantics { contentDescription = "设置" }) {
                    Text("设置 ›", color = Ink, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(if (compact) 10.dp else 36.dp))
            GoalIconImage(goal.iconKey, if (compact) 56.dp else 70.dp)
            Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
            Text(
                goal.name, textAlign = TextAlign.Center,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Box(
                Modifier.fillMaxWidth().heightIn(min = if (compact) 136.dp else 194.dp).padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val title = when {
                        tooEarly -> "请检查系统日期"
                        completedToday -> "今天已完成"
                        interrupted && progress.gapDays == 1 -> "昨天没有记录"
                        interrupted -> "今天继续"
                        stats.currentStreak == 0 -> "今天开始"
                        else -> null
                    }
                    if (completedToday) {
                        Text("✓", Modifier.clearAndSetSemantics {}, color = Forest,
                            fontWeight = FontWeight.Bold, fontSize = if (compact) 32.sp else 48.sp)
                    }
                    if (title != null) {
                        Text(title, color = if (completedToday) Forest else Ink,
                            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    } else {
                        val digits = stats.currentStreak.toString()
                        val numberSize = when {
                            digits.length > 5 -> 22.sp
                            compact || digits.length >= 4 -> 32.sp
                            else -> 52.sp
                        }
                        Text(
                            buildAnnotatedString {
                                append("连续 ")
                                withStyle(SpanStyle(fontSize = numberSize)) { append(digits) }
                                append(" 天")
                            },
                            fontWeight = FontWeight.Bold, fontSize = if (compact) 15.sp else 20.sp,
                            lineHeight = numberSize * 1.2f, textAlign = TextAlign.Center,
                        )
                    }
                    val detail = when {
                        tooEarly -> "今天早于目标开始日 " + goal.startDate.format(DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日"))
                        completedToday && stats.totalCompletedDays == 1 -> "第 1 天，已记录"
                        completedToday && stats.currentStreak == 1 -> "今天重新开始了"
                        completedToday -> "已连续坚持 ${stats.currentStreak} 天"
                        interrupted -> "累计完成 ${stats.totalCompletedDays} 天"
                        stats.currentStreak > 0 -> "截至昨天"
                        else -> null
                    }
                    if (detail != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(detail, color = MutedInk, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            SevenDayStrip(goal, today)
            Spacer(Modifier.height(if (compact) 8.dp else 20.dp))
            val yesterday = today.minusDays(1)
            Box(Modifier.heightIn(min = if (compact && !completedToday) 0.dp else 48.dp)) {
                when {
                    canBackfill -> TextButton(
                        enabled = !busy, onClick = { confirmationDay = today.toEpochDay() },
                        modifier = Modifier.testTag("home-backfill"),
                    ) {
                        Text(buildAnnotatedString {
                            withStyle(SpanStyle(color = Forest, fontWeight = FontWeight.Bold)) { append("补记昨天 ›") }
                            withStyle(SpanStyle(color = MutedInk, fontSize = 13.sp)) { append("    今天 12:00 前") }
                        }, textAlign = TextAlign.Center)
                    }
                    expired -> Text(
                        "已过今天的补记时间，记录未更改。",
                        Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).padding(12.dp),
                        textAlign = TextAlign.Center, color = MutedInk, style = MaterialTheme.typography.bodyMedium,
                    )
                    yesterday in goal.backfillDates -> Text(
                        "已补记 " + yesterday.format(DateTimeFormatter.ofPattern("M 月 d 日")),
                        Modifier.fillMaxWidth().background(BrandGreenSoft, RoundedCornerShape(12.dp)).padding(12.dp),
                        textAlign = TextAlign.Center, color = Forest, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (completedToday) {
                if (today !in goal.backfillDates) {
                    TextButton(onClick = onUndo, enabled = !busy, modifier = Modifier.testTag("home-undo")) {
                        Text("撤销今日打卡", color = MutedInk, fontWeight = FontWeight.SemiBold)
                    }
                }
                // Leave the former primary action area empty to avoid accidental double taps.
                Spacer(Modifier.height(76.dp))
            } else {
                PrimaryButton(text = "我完成了", enabled = !busy && !tooEarly, animatePress = true, onClick = onComplete)
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onRecord) {
                Text("查看记录 ›", color = Ink, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun BackfillConfirmation(
    goal: GoalSnapshot,
    yesterday: LocalDate,
    busy: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    BackHandler(onBack = onCancel)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val gap = (maxHeight - 600.dp).coerceIn(24.dp, 108.dp)
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenHeader("补记昨天", onCancel)
            Spacer(Modifier.height(gap / 2))
            GoalIconImage(goal.iconKey)
            Spacer(Modifier.height(18.dp))
            Text(goal.name, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text("仅限今天中午 12:00 前", color = MutedInk, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(gap))
            val shape = RoundedCornerShape(24.dp)
            Column(Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, Hairline, shape).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("确认补记昨天？", style = MaterialTheme.typography.titleLarge)
                Text(yesterday.format(DateTimeFormatter.ofPattern("M 月 d 日    EEEE", Locale.SIMPLIFIED_CHINESE)),
                    fontWeight = FontWeight.Bold)
                Text("请确认当天已完成「${goal.name}」。补记计入连续和累计天数。", color = MutedInk)
                Text("每 7 天限补一次，确认后无法撤销。", color = Forest, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onCancel) { Text("取消", color = MutedInk) }
                    TextButton(enabled = !busy, onClick = onConfirm) { Text("确认补记", color = Forest) }
                }
            }
        }
    }
}

@Composable
private fun SevenDayStrip(goal: GoalSnapshot, today: LocalDate) {
    val days = WeekWindow.endingToday(today)
    val weekDay = DateTimeFormatter.ofPattern("E", Locale.SIMPLIFIED_CHINESE)
    val dateLabel = DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE)
    val progressDescription = days.joinToString(separator = "；", prefix = "最近七天：") { date ->
        val dayState = when {
            date.isBefore(goal.startDate) -> "目标开始前"
            goal.endDate != null && date.isAfter(goal.endDate) -> "目标结束后"
            date in goal.backfillDates -> "已补记"
            date in goal.completionDates -> "已完成"
            else -> "未完成"
        }
        val todayLabel = if (date == today) "，今天" else ""
        "${dateLabel.format(date)}$todayLabel，$dayState"
    }
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = progressDescription },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("近 7 天", color = MutedInk, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEach { date ->
                val completed = date in goal.completionDates
                val backfilled = date in goal.backfillDates
                val inactive = date < goal.startDate
                val color = when {
                    completed -> BrandGreen
                    inactive -> Hairline
                    date == today -> BrandYellow
                    else -> MutedInk.copy(alpha = .68f)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(if (inactive) 13.dp else 19.dp)
                            .background(if (completed && !backfilled) BrandGreen else Color.Transparent, CircleShape)
                            .border(if (inactive) 1.dp else 2.dp, color, CircleShape))
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(if (date == today) "今" else weekDay.format(date).removePrefix("周").removePrefix("星期"),
                        color = if (date == today) Ink else MutedInk, fontSize = 13.sp,
                        fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
