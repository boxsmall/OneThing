package com.boxsmall.onething.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.domain.GoalNamePolicy
import com.boxsmall.onething.ui.theme.*
import java.util.Locale

@Composable
internal fun WelcomeScreen(busy: Boolean, onContinue: () -> Unit) {
    var policy by rememberSaveable { mutableStateOf(false) }
    FormPage { compact ->
        Spacer(Modifier.height(if (compact) 20.dp else 120.dp))
        BrandMark()
        Spacer(Modifier.height(24.dp))
        Text("一件", color = Ink, fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 54.sp)
        Spacer(Modifier.height(16.dp))
        Text("一次，只坚持一件事。", color = MutedInk, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(if (compact) 30.dp else 84.dp))
        Text("选一件每天想做的事", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Text("做完点一下，就能记下这一天。", color = MutedInk, style = MaterialTheme.typography.bodyMedium)
        FormGap()
        PrimaryButton("开始使用", !busy, Modifier.testTag("welcome-submit"), onClick = onContinue)
        FormLink("隐私政策 ›") { policy = true }
    }
    if (policy) PrivacyPolicyDialog { policy = false }
}

// Owned above the route switch only until a goal exists. It is never saved to the goal database.
@Stable
internal class GoalDraft(enabled: Boolean, hour: Int, minute: Int) {
    var name by mutableStateOf("")
    var icon by mutableStateOf("other")
    var reminderEnabled by mutableStateOf(enabled)
    var reminderHour by mutableIntStateOf(hour)
    var reminderMinute by mutableIntStateOf(minute)

    fun changeReminder(enabled: Boolean, hour: Int, minute: Int) {
        reminderEnabled = enabled
        reminderHour = hour
        reminderMinute = minute
    }

    companion object {
        val Saver = listSaver<GoalDraft, Any>(
            save = { listOf(it.name, it.icon, it.reminderEnabled, it.reminderHour, it.reminderMinute) },
            restore = { saved ->
                GoalDraft(saved[2] as Boolean, saved[3] as Int, saved[4] as Int).apply {
                    name = saved[0] as String
                    icon = saved[1] as String
                }
            },
        )
    }
}

@Composable
internal fun GoalNameField(
    name: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val count = GoalNamePolicy.visibleLength(name.trim())
    val limit = GoalNamePolicy.MAX_VISIBLE_CHARACTERS
    var pasteRejected by rememberSaveable { mutableStateOf(false) }
    val error = when {
        pasteRejected -> "粘贴内容过长或含有无效字符，请缩短后重试。"
        name.isNotEmpty() && count == 0 -> "目标名称不能只包含空格。"
        count > limit -> "最多 ${limit} 个字，请删去 ${count - limit} 个字。"
        else -> null
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("目标名称", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text("$count / $limit", color = if (error == null) MutedInk else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(
        value = name,
        onValueChange = { raw ->
            pasteRejected = raw.length > GoalNamePolicy.MAX_INPUT_UNITS || '\u0000' in raw
            if (!pasteRejected) onChange(raw.replace("\n", "").replace("\r", ""))
        },
        modifier = modifier.fillMaxWidth().heightIn(min = 60.dp)
            .semantics { contentDescription = "目标名称，最多 20 个字符" },
        enabled = enabled,
        maxLines = 3,
        placeholder = { Text("例如，散步 20 分钟", color = MutedInk) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        shape = RoundedCornerShape(16.dp),
        isError = error != null,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            errorContainerColor = Color.White,
            unfocusedBorderColor = Hairline,
            focusedBorderColor = BrandGreen,
        ),
    )
    if (error != null) {
        Spacer(Modifier.height(6.dp))
        Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun CreateGoalScreen(
    busy: Boolean,
    hasHistory: Boolean,
    initialReminderEnabled: Boolean,
    initialReminderHour: Int,
    initialReminderMinute: Int,
    onCreate: (String, Boolean, Int, Int, String) -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit = {},
    onRestore: () -> Unit = onSettings,
    draft: GoalDraft = rememberSaveable(saver = GoalDraft.Saver) {
        GoalDraft(initialReminderEnabled, initialReminderHour, initialReminderMinute)
    },
) {
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    val normalized = draft.name.trim()
    val focusManager = LocalFocusManager.current
    val canSubmit = !busy && GoalNamePolicy.isValidInput(draft.name)

    FormPage(Modifier.testTag("create-screen")) { compact ->
        TextButton(
            onClick = { focusManager.clearFocus(); onSettings() },
            modifier = Modifier.align(Alignment.End),
            enabled = !busy,
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) { Text("设置与备份 ›", color = MutedInk, style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.height(if (compact) 10.dp else 34.dp))
        Text("你想坚持什么？", textAlign = TextAlign.Center,
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
        if (!compact) {
            Spacer(Modifier.height(12.dp))
            Text("一次选一件，每天记录一次。", color = MutedInk, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(if (compact) 22.dp else 40.dp))
        GoalNameField(draft.name, { draft.name = it }, !busy, Modifier.testTag("create-name"))
        Spacer(Modifier.height(16.dp))
        GoalIconField(draft.icon, !busy, creating = true) { draft.icon = it }
        Spacer(Modifier.height(if (compact) 14.dp else 24.dp))
        ToggleCard(
            title = "每日提醒",
            checked = draft.reminderEnabled,
            enabled = !busy,
            subtitle = if (compact) null else if (draft.reminderEnabled) "当天还没打卡时提醒我" else "不发送通知",
            modifier = Modifier.testTag("create-reminder-toggle"),
        ) { draft.reminderEnabled = it }
        if (draft.reminderEnabled) {
            Spacer(Modifier.height(10.dp))
            SettingsCard("提醒时间",
                value = String.format(Locale.ROOT, "每天 %02d:%02d", draft.reminderHour, draft.reminderMinute),
                enabled = !busy,
                modifier = Modifier.semantics {
                    contentDescription = String.format(Locale.ROOT, "提醒时间，%02d点%02d分", draft.reminderHour, draft.reminderMinute)
                },
                onClick = { focusManager.clearFocus(); showTimePicker = true },
            )
        }
        FormGap()
        PrimaryButton("开始坚持", canSubmit, Modifier.testTag("create-submit")) {
            focusManager.clearFocus()
            onCreate(normalized, draft.reminderEnabled, draft.reminderHour, draft.reminderMinute, draft.icon)
        }
        if (hasHistory) {
            FormLink("查看我的历史 ›", onHistory)
        } else {
            FormLink("已有备份？从文件恢复 ›", onRestore)
        }
    }
    if (showTimePicker) {
        ReminderTimeDialog(draft.reminderHour, draft.reminderMinute, busy,
            onConfirm = { hour, minute ->
                draft.changeReminder(true, hour, minute)
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}
