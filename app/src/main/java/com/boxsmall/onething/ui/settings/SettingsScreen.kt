package com.boxsmall.onething.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.BuildConfig
import com.boxsmall.onething.domain.GoalNamePolicy
import com.boxsmall.onething.ui.theme.*
import java.util.Locale

@Composable
internal fun SettingsScreen(
    currentGoalName: String,
    reminderEnabled: Boolean,
    reminderHour: Int,
    reminderMinute: Int,
    busy: Boolean,
    onRenameGoal: (String) -> Unit,
    onReminderChange: (Boolean, Int, Int) -> Unit,
    onHistory: () -> Unit,
    onAbout: () -> Unit,
    onEndGoal: () -> Unit,
    onBack: () -> Unit,
    showReminderReliabilityGuidance: Boolean = false,
    onOpenSystemSettings: () -> Unit = {},
    currentIconKey: String = "other",
    onIconChange: (String) -> Unit = {},
    onBackup: () -> Unit = {},
    onPrivacy: () -> Unit = {},
    hideWidgetName: Boolean = false,
    onHideWidgetName: (Boolean) -> Unit = {},
    onAddWidget: () -> Unit = {},
) {
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var showTimeDialog by rememberSaveable { mutableStateOf(false) }
    var showReminderReliabilityDialog by rememberSaveable { mutableStateOf(false) }

    val hasGoal = currentGoalName.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val margin = if (maxWidth < 360.dp) 16.dp else 24.dp
        LazyColumn(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().testTag("settings-list"),
            contentPadding = PaddingValues(horizontal = margin, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { ScreenHeader("设置", onBack) }
            if (hasGoal) {
                item { SettingsHeading("当前目标") }
                item {
                    SettingsCard("修改目标名称", subtitle = currentGoalName, enabled = !busy,
                        onClick = { showRenameDialog = true })
                }
                item { GoalIconField(currentIconKey, !busy, onSelect = onIconChange) }
            }
            item { SettingsHeading("每日提醒") }
            item {
                ToggleCard("提醒通知", reminderEnabled, !busy, subtitle = when {
                    !hasGoal -> "创建目标后生效"
                    reminderEnabled -> "当天未打卡时提醒"
                    else -> "已关闭"
                }) { onReminderChange(it, reminderHour, reminderMinute) }
            }
            if (reminderEnabled) {
                item {
                    SettingsCard("提醒时间", value = String.format(Locale.ROOT, "每天 %02d:%02d", reminderHour, reminderMinute),
                        enabled = !busy, onClick = { showTimeDialog = true })
                }
                if (showReminderReliabilityGuidance) {
                    item {
                        SettingsCard("检查系统提醒设置", enabled = !busy,
                            onClick = { showReminderReliabilityDialog = true })
                    }
                }
            }
            item { SettingsHeading("桌面组件") }
            item {
                SettingsCard("添加桌面小组件", subtitle = "预览样式，按提示添加到桌面",
                    enabled = !busy, onClick = onAddWidget)
            }
            item {
                ToggleCard("隐藏桌面目标名称", hideWidgetName, !busy,
                    subtitle = "隐藏后仍会显示目标图标", onChange = onHideWidgetName)
            }
            item { SettingsHeading("记录与数据") }
            item { SettingsCard("我的历史", value = "已结束的目标", onClick = onHistory) }
            item { SettingsCard("备份与恢复", enabled = !busy, onClick = onBackup) }
            item { SettingsCard("隐私", enabled = !busy, onClick = onPrivacy) }
            item { SettingsCard("关于一件", value = BuildConfig.VERSION_NAME, onClick = onAbout) }
            if (hasGoal) {
                item {
                    Spacer(Modifier.height(16.dp))
                    SettingsCard("结束这件事", titleColor = Danger, enabled = !busy, onClick = onEndGoal)
                }
            }
            item {
                TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (hasGoal) "返回首页" else "返回创建目标", color = Ink, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showRenameDialog && hasGoal) {
        RenameGoalDialog(currentGoalName, currentIconKey, busy, onConfirm = { name ->
            onRenameGoal(name)
            showRenameDialog = false
        }, onDismiss = { showRenameDialog = false })
    }
    if (showTimeDialog) {
        ReminderTimeDialog(reminderHour, reminderMinute, busy,
            onConfirm = { hour, minute ->
                onReminderChange(true, hour, minute)
                showTimeDialog = false
            },
            onDismiss = { showTimeDialog = false },
        )
    }
    if (showReminderReliabilityDialog) {
        ReminderHelpDialog(onDismiss = { showReminderReliabilityDialog = false }, onOpen = {
            showReminderReliabilityDialog = false
            onOpenSystemSettings()
        })
    }
}

@Composable
private fun SettingsHeading(title: String) {
    Text(title, Modifier.padding(start = 3.dp, top = 12.dp), color = MutedInk, fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
}

@Composable
private fun ReminderHelpDialog(onDismiss: () -> Unit, onOpen: () -> Unit) {
    FormDialog(onDismiss) {
        ScreenHeader("检查系统提醒设置", onDismiss)
        Spacer(Modifier.height(30.dp))
        Text("如果小米手机收不到提醒，或经常延迟，可以在应用信息里检查这两项。", color = MutedInk,
            style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(28.dp))
        SettingsNote("01　允许自启动", "在应用信息中找到「自启动」，允许一件在后台启动。")
        Spacer(Modifier.height(16.dp))
        SettingsNote("02　检查省电策略", "如果提醒经常延迟，可将一件的省电策略设为「无限制」。")
        Spacer(Modifier.height(26.dp))
        Text("不同系统版本的设置名称可能略有差异。开启后，提醒时间仍可能受系统影响。",
            color = MutedInk, fontSize = 13.sp, lineHeight = 19.sp)
        FormGap()
        PrimaryButton("打开系统设置", true, onClick = onOpen)
        FormLink("稍后", onDismiss)
    }
}

@Composable
private fun SettingsNote(title: String, detail: String) {
    DetailCard {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Text(detail, color = MutedInk, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    val handler = LocalUriHandler.current
    var policy by rememberSaveable { mutableStateOf(false) }
    var failedLink by rememberSaveable { mutableStateOf<String?>(null) }
    fun openProject(path: String) {
        failedLink = null
        runCatching { handler.openUri("https://github.com/boxsmall/OneThing$path") }
            .onFailure { failedLink = path }
    }
    FormPage(columnModifier = Modifier.testTag("about-list")) {
        ScreenHeader("关于一件", onBack)
        Spacer(Modifier.height(22.dp))
        BrandMark()
        Spacer(Modifier.height(10.dp))
        Text("一件 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("一次，只坚持一件事。", color = MutedInk, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(32.dp))
        SettingsNote("卸载前请先导出备份", "记录保存在本机。卸载会删除本机数据。换机后，请重新检查通知权限和每日提醒。")
        Spacer(Modifier.height(20.dp))
        SettingsCard("隐私说明", onClick = { policy = true })
        Spacer(Modifier.height(8.dp))
        SettingsCard("开源许可", value = "Apache 2.0", onClick = { openProject("/blob/HEAD/LICENSE") })
        Spacer(Modifier.height(8.dp))
        SettingsCard("GitHub 项目", subtitle = "github.com/boxsmall/OneThing",
            modifier = Modifier.semantics { contentDescription = "在浏览器中打开 GitHub 项目" }, onClick = { openProject("") })
        failedLink?.let { path ->
            TextButton(onClick = { openProject(path) }) { Text("未能打开链接，点此重试", color = Forest) }
        }
        FormGap()
        FormLink("返回设置", onBack)
    }
    if (policy) PrivacyPolicyDialog { policy = false }
}

@Composable
private fun RenameGoalDialog(
    currentName: String,
    currentIcon: String,
    busy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(currentName) { mutableStateOf(currentName) }
    val normalized = name.trim()
    val canSave = GoalNamePolicy.isValidInput(name) && normalized != currentName && !busy
    FormDialog(onDismiss) {
        ScreenHeader("修改目标名称", onDismiss)
        Spacer(Modifier.height(38.dp))
        GoalNameField(name, { name = it }, !busy)
        Spacer(Modifier.height(22.dp))
        Text("改名会保留已有记录。想换一件事，请先结束当前目标。", color = MutedInk,
            style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(32.dp))
        DetailCard {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GoalIconImage(currentIcon, 52.dp)
                Spacer(Modifier.height(12.dp))
                Text(normalized.ifEmpty { currentName }, style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        FormGap()
        PrimaryButton("保存", canSave) { onConfirm(normalized) }
        FormLink("取消", onDismiss)
    }
}
