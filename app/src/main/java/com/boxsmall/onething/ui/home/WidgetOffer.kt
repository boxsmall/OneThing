package com.boxsmall.onething.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.R
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.ui.theme.*
import com.boxsmall.onething.widget.WidgetState
import com.boxsmall.onething.widget.widgetState
import java.time.LocalDate

@Composable
private fun WidgetPage(
    title: String,
    stage: Int,
    onBack: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    FormDialog(onDismiss = onBack) { compact ->
        ScreenHeader(title, onBack)
        Spacer(Modifier.height(12.dp))
        val labels = listOf("预览", "放到桌面", "完成")
        val current = labels[stage - 1]
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = "共 3 步，第 ${stage} 步，$current"
        }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEachIndexed { index, label ->
                val selected = index + 1 == stage
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(4.dp)
                        .background(if (index < stage) Forest else Hairline, CircleShape))
                    if (LocalDensity.current.fontScale <= 1.35f) {
                        Spacer(Modifier.height(7.dp))
                        Text(label, color = if (selected) Forest else MutedInk, fontSize = 13.sp,
                            lineHeight = 19.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
        if (LocalDensity.current.fontScale > 1.35f) {
            Text("第 ${stage} 步 · $current", color = Forest, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(if (compact) 14.dp else 22.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp), content = body)
        FormGap()
        actions()
    }
}

@Composable
private fun WidgetExample(state: WidgetState, framed: Boolean = false) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.width(172.dp).heightIn(min = 172.dp)
            .background(if (framed) Color.White else Paper, shape)
            .border(1.dp, if (framed) Hairline else Paper, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            WidgetState.Create -> {
                BrandMark(size = 76.dp)
                Text(stringResource(R.string.widget_create), color = Ink)
            }
            is WidgetState.Done -> {
                Text("✓", color = Forest, style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.widget_today_done), color = Forest, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.widget_done, state.streak), color = Forest)
            }
            is WidgetState.Ready -> {
                GoalIconImage(state.iconKey, 48.dp)
                state.name?.let {
                    Text(it, color = Ink, style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(stringResource(R.string.widget_action_complete),
                    Modifier.background(BrandLogoYellow, CircleShape).padding(horizontal = 16.dp, vertical = 6.dp),
                    color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun WidgetOfferDialog(
    onAdd: () -> Unit,
    onSkip: () -> Unit,
    hideName: Boolean = false,
    goal: GoalSnapshot? = null,
    onHideNameChange: (Boolean) -> Unit = {},
    busy: Boolean = false,
    today: LocalDate = LocalDate.now(),
    fromSettings: Boolean = false,
    supported: Boolean = true,
    existing: Int = 0,
    onManual: (() -> Unit)? = null,
) {
    val state = widgetState(goal, today, 0, hideName)
    WidgetPage("添加桌面小组件", 1, onSkip, actions = {
        val action = when {
            !supported -> "查看手动添加步骤"
            existing > 0 -> "再添加一个"
            else -> "添加到桌面"
        }
        PrimaryButton(action, enabled = !busy, onClick = onAdd)
        if (supported && onManual != null) {
            TextButton(onClick = onManual, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("手动添加小组件", color = Forest)
            }
        }
        if (!fromSettings) FormLink("暂时跳过", onSkip)
    }) {
        Box(
            Modifier.fillMaxWidth().background(Color(0xFFEDEBE5), RoundedCornerShape(20.dp))
                .padding(vertical = 22.dp), contentAlignment = Alignment.Center,
        ) {
            WidgetExample(state)
        }
        Text(when (state) {
            WidgetState.Create -> "在桌面开始第一件事"
            is WidgetState.Done -> "今天已完成，明天在桌面打卡"
            is WidgetState.Ready -> "在桌面点一下就能打卡"
        }, color = Ink, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(when {
            existing > 0 -> "桌面已有 $existing 个，添加后原组件会保留。"
            !supported -> "当前桌面需要手动添加。\n下一步会演示如何找到并放置小组件。"
            else -> "先在桌面留出 2 × 2 的空位。\n点「添加到桌面」后，按提示确认。"
        }, color = MutedInk, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (goal != null) {
            ToggleCard("隐藏目标名称", hideName, !busy, subtitle = when {
                existing > 0 -> "同时应用到已有的小组件"
                state is WidgetState.Done -> "未打卡时生效，图标仍会显示"
                else -> "仍会显示目标图标"
            }, onChange = onHideNameChange)
        }
    }
}

@Composable
internal fun WidgetWaitingPage(onBack: () -> Unit, onHelp: () -> Unit) {
    WidgetPage("确认添加", 2, onBack, actions = {
        FormLink("没看到提示？", onHelp)
    }) {
        Spacer(Modifier.height(34.dp))
        BrandMark(size = 108.dp)
        Text("等待桌面确认", color = Ink, style = MaterialTheme.typography.titleLarge)
        Text("如果出现添加窗口，点「添加」或拖到空位。\n回到这里会自动检查结果。",
            color = MutedInk, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun WidgetManualPage(
    onBack: () -> Unit,
    xiaomi: Boolean,
    homeFailed: Boolean,
    visited: Boolean,
    unknown: Boolean,
    requestFailed: Boolean,
    onHome: () -> Unit,
) {
    WidgetPage("手动添加小组件", 2, onBack, actions = {
        PrimaryButton("前往桌面", enabled = true, onClick = onHome)
    }) {
        if (requestFailed && !visited) {
            Text("桌面没有打开添加窗口，可以按下图手动添加。", color = Ink)
        }
        WidgetPlacementGuide(xiaomi, stringResource(R.string.app_name))
        Text(when {
            homeFailed -> homeFallback
            unknown -> unknownResult
            visited -> "还没检测到新的小组件。请确认已把它放到空位，再回到这里。"
            else -> "放好后回到「一件」，这里会自动确认结果。"
        }, color = MutedInk, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

private const val homeFallback = "请用返回桌面的手势或主屏幕键前往桌面。"
private const val unknownResult = "暂时无法确认结果，请先到桌面看看，以免重复添加。"

@Composable
internal fun WidgetSuccessPage(
    state: WidgetState,
    fromSettings: Boolean,
    onDismiss: () -> Unit,
    homeFailed: Boolean,
    onHome: () -> Unit,
) {
    WidgetPage("桌面小组件", 3, onDismiss, actions = {
        PrimaryButton("去桌面看看", enabled = true, onClick = onHome)
        FormLink(if (fromSettings) "返回设置" else "返回首页", onDismiss)
    }) {
        Spacer(Modifier.height(16.dp))
        WidgetExample(state, framed = true)
        Text("已添加到桌面", color = Forest, style = MaterialTheme.typography.headlineMedium)
        Text(when (state) {
            WidgetState.Create -> "点一下小组件，设定你想坚持的一件事。"
            is WidgetState.Done -> "今天已经打卡。明天可以直接在桌面打卡。"
            is WidgetState.Ready -> "点「我完成了」就能打卡。\n点错了，当天可以在首页撤销。"
        }, color = MutedInk, textAlign = TextAlign.Center)
        if (homeFailed) Text(homeFallback, color = MutedInk)
    }
}

@Composable
internal fun WidgetHelpPage(
    onBack: () -> Unit,
    xiaomi: Boolean,
    visitedInfo: Boolean,
    infoFailed: Boolean,
    unknown: Boolean,
    homeFailed: Boolean,
    onInfo: () -> Unit,
    onRetry: () -> Unit,
    onManual: () -> Unit,
    onHome: () -> Unit,
) {
    val checkPermission = xiaomi && !unknown
    WidgetPage("还没看到小组件？", 2, onBack, actions = {
        when {
            unknown -> PrimaryButton("去桌面查看", true, onClick = onHome)
            checkPermission && !visitedInfo && !infoFailed -> {
                PrimaryButton("打开应用信息", true, onClick = onInfo)
                FormLink("已有权限？重新添加", onRetry)
            }
            else -> PrimaryButton("重新添加", true, onClick = onRetry)
        }
    }) {
        Text(when {
            unknown -> unknownResult
            checkPermission && visitedInfo -> "如果已允许「桌面快捷方式」，请点下方的「重新添加」，再按桌面提示确认。"
            checkPermission -> "小米桌面没弹出提示时，可以检查「桌面快捷方式」权限。"
            else -> "如果没看到添加窗口，请先确认桌面有 2 × 2 的空位，再试一次。"
        }, modifier = Modifier.fillMaxWidth(), color = Ink, style = MaterialTheme.typography.bodyLarge)
        if (checkPermission && visitedInfo) {
            SettingsCard("再次查看应用信息", subtitle = "检查「桌面快捷方式」权限", onClick = onInfo)
        } else if (checkPermission) {
            val shape = RoundedCornerShape(18.dp)
            Column(Modifier.fillMaxWidth().background(Color.White, shape).border(1.dp, Hairline, shape)
                .padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PermissionStep("1", "在「应用信息」中点「权限管理」")
                PermissionStep("2", "点「其他权限」里的「桌面快捷方式」")
                PermissionStep("3", "如需开启，选「始终允许」后返回")
                if (infoFailed) Text("无法直接打开。请长按「一件」图标，选择「应用信息」。", color = Forest)
            }
        }
        SettingsCard("手动添加小组件", subtitle = "查看桌面操作图解", onClick = onManual)
        if (homeFailed) Text(homeFallback, color = MutedInk)
    }
}

@Composable
private fun PermissionStep(number: String, label: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(BrandGreenSoft, CircleShape), contentAlignment = Alignment.Center) {
            Text(number, color = Forest, style = MaterialTheme.typography.bodyMedium)
        }
        Text(label, color = Ink, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
