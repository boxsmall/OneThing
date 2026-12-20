package com.boxsmall.onething.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.domain.GoalStats
import com.boxsmall.onething.domain.GoalStatsCalculator
import com.boxsmall.onething.domain.MonthGrid
import com.boxsmall.onething.ui.theme.BrandGreen
import com.boxsmall.onething.ui.theme.BrandYellow
import com.boxsmall.onething.ui.theme.Forest
import com.boxsmall.onething.ui.theme.Hairline
import com.boxsmall.onething.ui.theme.Ink
import com.boxsmall.onething.ui.theme.MutedInk
import com.boxsmall.onething.ui.theme.Paper
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun RecordScreen(goal: GoalSnapshot, today: LocalDate, onBack: () -> Unit) {
    val currentMonth = YearMonth.from(today)
    var monthText by rememberSaveable(goal.id, currentMonth) { mutableStateOf(currentMonth.toString()) }
    val month = minOf(YearMonth.parse(monthText), currentMonth)
    val stats = remember(goal.completionDates, today) {
        GoalStatsCalculator.calculate(goal.completionDates.filterTo(mutableSetOf()) { it <= today }, today)
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val height = maxHeight
        val compact = maxWidth < 360.dp
        val large = LocalDensity.current.fontScale >= 1.3f || stats.totalCompletedDays >= 1000
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = height).padding(horizontal = if (compact) 16.dp else 24.dp, vertical = 14.dp),
        ) {
            ScreenHeader("我的坚持", onBack)
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GoalIconImage(goal.iconKey, if (compact) 42.dp else 48.dp)
                Spacer(Modifier.width(12.dp))
                Text(goal.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            }
            if (large) {
                GoalOverview(goal.startDate, today, stats, true, compact)
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MonthArrow("‹", "上个月", enabled = month > YearMonth.of(1, 1)) {
                    monthText = month.minusMonths(1).toString()
                }
                Text(
                    "${month.year} 年 ${month.monthValue} 月", Modifier.weight(1f),
                    textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                    fontSize = if (compact || large) 16.sp else 20.sp,
                )
                MonthArrow("›", "下个月", enabled = month < currentMonth) {
                    monthText = month.plusMonths(1).toString()
                }
            }
            Spacer(Modifier.height(10.dp))
            MonthCalendar(goal = goal, month = month, today = today)
            Spacer(Modifier.height(12.dp))
            if (month < YearMonth.from(goal.startDate)) {
                Text("这个月，目标还没开始。", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MutedInk)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CalendarKey("已完成", Forest, filled = true)
                    CalendarKey("补记", BrandGreen)
                    CalendarKey("无记录", MutedInk.copy(alpha = .58f))
                }
            }
            if (!large) {
                GoalOverview(goal.startDate, today, stats, false, compact)
            }
            Spacer(Modifier.height(20.dp))
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("返回首页", color = Ink, fontWeight = FontWeight.Bold)
                Text(" ›", Modifier.clearAndSetSemantics {}, color = Ink)
            }
        }
    }
}

@Composable
private fun CalendarKey(label: String, color: Color, filled: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(11.dp).background(if (filled) color else Color.Transparent, CircleShape)
            .border(2.dp, color, CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(label, color = MutedInk, fontSize = 12.sp)
    }
}

@Composable
private fun GoalOverview(start: LocalDate, today: LocalDate, stats: GoalStats, large: Boolean, compact: Boolean) {
    val format = if (large || start.year != today.year) "yyyy 年 M 月 d 日" else "M 月 d 日"
    val startLabel = start.format(DateTimeFormatter.ofPattern(format)) + "开始"
    val values = listOf("当前连续" to stats.currentStreak, "累计完成" to stats.totalCompletedDays,
        "最长连续" to stats.longestStreak)
    val shape = RoundedCornerShape(16.dp)
    val card = Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, Hairline, shape)
    Spacer(Modifier.height(24.dp))
    if (large) {
        Column(Modifier.fillMaxWidth(),
            horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally) {
            Text("目标总览", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(startLabel, style = MaterialTheme.typography.bodyMedium, color = MutedInk)
        }
        values.forEachIndexed { index, (label, count) ->
            Spacer(Modifier.height(12.dp))
            Row(
                card.clearAndSetSemantics { contentDescription = "$label，$count 天" }
                    .padding(horizontal = if (compact) 14.dp else 20.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), fontSize = 15.sp)
                Text("$count\u00a0天", color = if (index == 0) Forest else Ink,
                    fontSize = if (compact) 19.sp else 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("目标总览", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text(startLabel, color = MutedInk, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(card.padding(horizontal = 6.dp, vertical = 20.dp)) {
            values.forEach { (label, count) ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Metric(label, "$count 天") }
            }
        }
    }
}

@Composable
private fun MonthArrow(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            modifier = Modifier.clearAndSetSemantics {},
            color = MutedInk.copy(alpha = if (enabled) 1f else .3f),
            fontSize = 30.sp,
        )
    }
}

@Composable
private fun MonthCalendar(goal: GoalSnapshot, month: YearMonth, today: LocalDate) {
    val dates = remember(month) { MonthGrid.dates(month) }
    val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            weekLabels.forEach { label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    color = MutedInk,
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        dates.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    CalendarDay(
                        date = date,
                        goal = goal,
                        today = today,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate?,
    goal: GoalSnapshot,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    val scaledSize = with(LocalDensity.current) { 24.sp.toDp() }.coerceIn(34.dp, 46.dp)
    Box(modifier = modifier.height(scaledSize + 10.dp), contentAlignment = Alignment.Center) {
        if (date == null) return@Box
        val completed = date <= today && date in goal.completionDates
        val backfilled = date <= today && date in goal.backfillDates
        val withinGoal = !date.isBefore(goal.startDate) &&
            (goal.endDate == null || !date.isAfter(goal.endDate)) &&
            !date.isAfter(today)
        val missed = withinGoal && date.isBefore(today) && !completed
        val shape = CircleShape
        val dateDescription = DateTimeFormatter
            .ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE)
            .format(date)
        val dayState = when {
            date.isBefore(goal.startDate) -> "目标开始前"
            backfilled -> "已补记"
            date == today && completed -> "今天，已完成"
            date == today -> "今天，未完成"
            completed -> "已完成"
            goal.endDate != null && date.isAfter(goal.endDate) -> "目标结束后"
            date.isAfter(today) -> "未来日期"
            missed -> "未完成"
            else -> "未完成"
        }
        Box(
            modifier = Modifier
                .widthIn(max = scaledSize).fillMaxWidth().aspectRatio(1f)
                .clearAndSetSemantics {
                    contentDescription = "$dateDescription，$dayState"
                }
                .clip(shape)
                .background(
                    when {
                        completed && !backfilled -> Forest
                        else -> Color.Transparent
                    },
                )
                .border(
                    width = when {
                        backfilled || (date == today && withinGoal && !completed) -> 2.dp
                        missed -> 1.dp
                        else -> 0.dp
                    },
                    color = when {
                        backfilled -> BrandGreen
                        date == today && withinGoal && !completed -> BrandYellow
                        missed -> MutedInk.copy(alpha = .45f)
                        else -> Color.Transparent
                    },
                    shape = shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                date.dayOfMonth.toString(),
                color = when {
                    backfilled -> Ink
                    completed -> Paper
                    missed -> MutedInk
                    withinGoal -> Ink
                    else -> MutedInk.copy(alpha = .75f)
                },
                fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal,
                fontSize = if (LocalDensity.current.fontScale >= 1.6f) 12.sp else 14.sp,
                lineHeight = 17.sp,
                maxLines = 1,
            )
        }
    }
}
