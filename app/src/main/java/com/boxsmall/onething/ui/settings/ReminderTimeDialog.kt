package com.boxsmall.onething.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.ui.theme.*
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
internal fun ReminderTimeDialog(
    initialHour: Int,
    initialMinute: Int,
    busy: Boolean,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val hours = rememberPagerState(initialPage = 24 * 100 + initialHour) { 24 * 201 }
    val minutes = rememberPagerState(initialPage = 60 * 100 + initialMinute) { 60 * 201 }
    val hour = hours.currentPage % 24
    val minute = minutes.currentPage % 60
    FormDialog(onDismiss) {
        ScreenHeader("提醒时间", onDismiss)
        Spacer(Modifier.height(52.dp))
        Text("每天什么时候提醒你？", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(30.dp))
        Row(Modifier.widthIn(max = 264.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeWheel(hours, 24, "小时", Modifier.weight(1f))
            Text(":", color = Ink, style = MaterialTheme.typography.headlineMedium)
            TimeWheel(minutes, 60, "分钟", Modifier.weight(1f))
        }
        Spacer(Modifier.height(36.dp))
        Text(String.format(Locale.ROOT, "每天 %02d:%02d 左右", hour, minute),
            style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Text("如果当天已经打卡，就不再提醒。", color = MutedInk, style = MaterialTheme.typography.bodyMedium)
        FormGap()
        PrimaryButton("确定", !busy && !hours.isScrollInProgress && !minutes.isScrollInProgress) {
            onConfirm(hour, minute)
        }
        FormLink("取消", onDismiss)
    }
}

@Composable
private fun TimeWheel(state: PagerState, count: Int, label: String, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val height = with(LocalDensity.current) { maxOf(66.dp, 50.sp.toDp()) }
    fun select(page: Int) {
        scope.launch { state.animateScrollToPage(page.coerceIn(0, state.pageCount - 1)) }
    }
    VerticalPager(
        state = state,
        modifier = modifier.height(height * 3).testTag("time-$count").clearAndSetSemantics {
            contentDescription = label
            stateDescription = (state.currentPage % count).toString()
            customActions = listOf(
                CustomAccessibilityAction("增加一$label") { select(state.currentPage + 1); true },
                CustomAccessibilityAction("减少一$label") { select(state.currentPage - 1); true },
            )
        },
        pageSize = PageSize.Fixed(height),
        contentPadding = PaddingValues(vertical = height),
    ) { page ->
        val selected = page == state.currentPage
        Box(
            Modifier.fillMaxSize().background(if (selected) BrandGreenSoft else Color.Transparent, RoundedCornerShape(16.dp))
                .clickable { select(page) },
            contentAlignment = Alignment.Center,
        ) {
            Text((page % count).toString().padStart(2, '0'), fontWeight = FontWeight.Bold,
                color = if (selected) Forest else MutedInk, fontSize = if (selected) 32.sp else 20.sp,
                lineHeight = if (selected) 42.sp else 28.sp)
        }
    }
}
