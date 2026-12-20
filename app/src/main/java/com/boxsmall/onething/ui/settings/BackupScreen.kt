package com.boxsmall.onething.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boxsmall.onething.backup.BackupPreview
import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.ui.theme.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal sealed interface BackupResult {
    data class Restored(val goals: Int, val records: Int, val fromSnapshot: Boolean, val settings: AppSettings) : BackupResult
    data object Unreadable : BackupResult
}

@Composable
internal fun BackupScreen(
    viewModel: MainViewModel,
    busy: Boolean,
    today: LocalDate,
    onBack: () -> Unit,
    onHome: () -> Unit = onBack,
    returnLabel: String = "返回设置",
) {
    val preview by viewModel.backupPreview.collectAsStateWithLifecycle()
    val result by viewModel.backupResult.collectAsStateWithLifecycle()
    val exportJson = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.exportBackup(it, csv = false) }
    }
    val exportCsv = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportBackup(it, csv = true) }
    }
    val importJson = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.previewBackup(uri)
        }
    }
    var hasSnapshot by remember { mutableStateOf(false) }
    var pickerError by remember { mutableStateOf(false) }
    fun openPicker(action: () -> Unit) {
        pickerError = false
        try {
            action()
        } catch (_: ActivityNotFoundException) {
            pickerError = true
        } catch (_: SecurityException) {
            pickerError = true
        }
    }
    fun chooseBackup() {
        // Some file managers label JSON as plain text. Validate its bytes in BackupManager.
        openPicker { importJson.launch(arrayOf("*/*")) }
    }
    fun back() {
        if (busy) return
        pickerError = false
        when {
            preview != null -> viewModel.clearPreview()
            result != null -> viewModel.backupResult.value = null
            else -> onBack()
        }
    }
    val stamp = DateTimeFormatter.BASIC_ISO_DATE.format(today)
    LaunchedEffect(busy, preview, result) {
        if (!busy && preview == null && result == null) hasSnapshot = viewModel.hasSnapshot()
    }
    BackHandler { back() }
    val data = preview
    val outcome = result
    key(data, outcome) {
        FormPage {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                data != null -> {
                    RestorePreview(data.data, data.fromSnapshot, busy, ::back, viewModel::confirmRestore)
                }
                outcome is BackupResult.Restored -> {
                    ScreenHeader("备份与恢复", ::back)
                    Spacer(Modifier.weight(.55f))
                    BrandMark(success = true)
                    Spacer(Modifier.height(30.dp))
                    Text("恢复完成", color = Forest, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(20.dp))
                    Text("已恢复 ${outcome.goals} 个目标和 ${outcome.records} 条打卡记录。\n本机统计选择保持不变。",
                        color = MutedInk, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(24.dp))
                    Text(if (outcome.fromSnapshot) "已保留恢复前的快照。" else "已保留导入前的快照。",
                        color = MutedInk, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.height(28.dp))
                    PrimaryButton("返回首页", !busy) {
                        viewModel.backupResult.value = null
                        onHome()
                    }
                    DetailLink("查看备份与恢复", ::back, enabled = !busy)
                }
                outcome == BackupResult.Unreadable -> {
                    ScreenHeader("导入备份", ::back)
                    Spacer(Modifier.height(96.dp))
                    Text("无法读取这份备份", style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text("本机记录没有改变。", color = Forest, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(32.dp))
                    DetailCard {
                        Text("检查文件格式", fontWeight = FontWeight.Bold)
                        BackupNote("请选择从一件导出的 JSON 备份。CSV 表格仅供查看，不能用于恢复。")
                        BackupNote("如果文件损坏，请换一份完整的备份。")
                    }
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.height(28.dp))
                    PickerError(pickerError)
                    PrimaryButton("重新选择文件", !busy, onClick = ::chooseBackup)
                    DetailLink("取消", ::back, enabled = !busy)
                }
                else -> {
                    ScreenHeader("备份与恢复", ::back)
                    BackupHeading("保存到文件")
                    SettingsCard("导出备份", value = "JSON · 可恢复", enabled = !busy, onClick = {
                        openPicker { exportJson.launch("onething-backup-$stamp.json") }
                    })
                    Spacer(Modifier.height(10.dp))
                    SettingsCard("导出表格", value = "CSV · 仅查看", enabled = !busy, onClick = {
                        openPicker { exportCsv.launch("onething-records-$stamp.csv") }
                    })
                    Spacer(Modifier.height(12.dp))
                    BackupNote("导出文件未加密，包含目标名称和打卡记录，请妥善保管。")
                    BackupHeading("从备份恢复")
                    SettingsCard("导入备份", value = "JSON", enabled = !busy, onClick = ::chooseBackup)
                    if (hasSnapshot) {
                        Spacer(Modifier.height(10.dp))
                        SettingsCard("恢复到上次导入前", enabled = !busy, onClick = {
                            viewModel.previewBackup(null)
                        })
                    }
                    Spacer(Modifier.height(12.dp))
                    BackupNote("先预览，再确认替换。本机保留最近一次导入前的快照，统计选择不会改变。")
                    PickerError(pickerError)
                    Spacer(Modifier.weight(1f))
                    DetailLink("$returnLabel ›", ::back, Ink, !busy)
                }
            }
        }
    }
}

@Composable
private fun BackupHeading(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 10.dp),
        color = MutedInk, fontWeight = FontWeight.Bold, fontSize = 13.sp)
}

@Composable
private fun BackupNote(text: String, color: Color = MutedInk) {
    Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = color)
}

@Composable
private fun PickerError(visible: Boolean) {
    if (visible) BackupNote("系统文件选择器不可用，请启用系统文件应用后重试。", Danger)
}

@Composable
private fun ColumnScope.RestorePreview(
    data: BackupPreview,
    snapshot: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
) {
    ScreenHeader(if (snapshot) "恢复到上次导入前" else "导入预览", onBack)
    Spacer(Modifier.height(if (snapshot) 18.dp else 34.dp))
    if (!snapshot) {
        Text("用备份替换本机数据？", style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
    }
    DetailCard {
        if (snapshot) Text("上一次导入前的快照", fontWeight = FontWeight.Bold)
        DetailValue("目标", "${data.goalCount} 个")
        DetailValue("打卡记录", "${data.completionCount} 条")
        if (!snapshot) DetailValue("常规设置", "随备份恢复")
    }
    Spacer(Modifier.height(32.dp))
    if (snapshot) {
        Spacer(Modifier.weight(.6f))
        DetailCard {
            Text("确认恢复这份快照？", style = MaterialTheme.typography.titleLarge)
            BackupNote("当前目标、记录和常规设置将被替换。统计选择不变。")
            BackupNote("本次操作前的数据会成为新的回退快照，只保留一份。", Danger)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onBack, enabled = !busy) { Text("取消", color = MutedInk) }
                TextButton(onClick = onConfirm, enabled = !busy) { Text("确认恢复", color = Danger) }
            }
        }
        Spacer(Modifier.weight(1f))
    } else {
        BackupNote("本机现有目标、打卡记录和常规设置将被整体替换。统计选择不变。", Ink)
        Spacer(Modifier.height(16.dp))
        BackupNote("只保留本次导入前的快照，旧快照将被覆盖。", Danger)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(28.dp))
        PrimaryButton("确认替换", !busy, containerColor = Danger, contentColor = Color.White, onClick = onConfirm)
        DetailLink("取消", onBack, enabled = !busy)
    }
}
