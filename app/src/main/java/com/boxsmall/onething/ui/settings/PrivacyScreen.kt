package com.boxsmall.onething.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.boxsmall.onething.BuildConfig
import com.boxsmall.onething.ui.theme.*
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val policy by produceState<String?>(null, context) {
        value = withContext(Dispatchers.IO) {
            try {
                context.assets.open("privacy.txt").bufferedReader().use { it.readText() }
            } catch (_: IOException) {
                "暂时无法读取隐私政策，请返回后重试。"
            }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper, contentColor = Ink) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp)) {
                ScreenHeader("隐私政策", onDismiss)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                    // Preserve the entire bundled policy, including the contact and service links.
                    (policy ?: "正在读取隐私政策…").lineSequence().forEachIndexed { index, line ->
                        when {
                            line.isBlank() -> Spacer(Modifier.height(22.dp))
                            index == 0 -> Text(line, style = MaterialTheme.typography.titleLarge)
                            index == 1 -> Text(line, Modifier.padding(top = 6.dp), fontSize = 13.sp, color = MutedInk)
                            line.length <= 12 -> Text(line, Modifier.padding(bottom = 8.dp),
                                fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            else -> Text(line, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                DetailLink("返回", onDismiss)
            }
        }
    }
}

@Composable
internal fun AnalyticsChoiceDialog(
    busy: Boolean,
    onChoice: (Boolean) -> Unit,
    errorMessage: String? = null,
) {
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    Dialog(onDismissRequest = {}, properties = DialogProperties(
        dismissOnClickOutside = false, dismissOnBackPress = false, usePlatformDefaultWidth = false,
    )) {
        Surface(Modifier.fillMaxSize(), color = Paper, contentColor = Ink) {
            FormPage {
                Spacer(Modifier.height(30.dp))
                BrandMark()
                Spacer(Modifier.height(18.dp))
                Text("允许使用统计吗？", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text("不同意也可以正常使用一件。", color = Forest,
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(32.dp))
                DetailCard {
                    Text("你的目标和记录保存在本机", fontWeight = FontWeight.Bold)
                    if (BuildConfig.ANALYTICS_AVAILABLE) {
                        PolicyNote("经你同意，友盟 U-App 会处理设备标识、网络信息、应用使用情况和打卡入口，用于改进体验。")
                        PolicyNote("统计不包括目标名称和打卡日期明细。你可以随时在「设置 → 隐私」中关闭。")
                    } else {
                        PolicyNote("当前版本不采集统计数据，只在本机保存你的选择。")
                        PolicyNote("同意后，若改用带统计服务的版本，友盟 U-App 会处理设备标识、网络信息、应用使用情况和打卡入口，用于改进体验。统计不包括目标名称和打卡日期明细。可在「设置 → 隐私」中关闭。")
                    }
                    TextButton(onClick = { showPolicy = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("阅读隐私政策", color = Forest, fontWeight = FontWeight.Bold)
                        Text(" ›", color = Forest)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (errorMessage != null) Text(errorMessage, color = Danger)
                Spacer(Modifier.height(22.dp))
                listOf(true, false).forEach { allow ->
                    OutlinedButton(
                        onClick = { onChoice(allow) }, enabled = !busy, shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Ink),
                        border = BorderStroke(1.dp, Color(0xFFBCB8B0)),
                    ) {
                        Text(if (allow) "同意统计" else "不同意统计，继续使用",
                            style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                    if (allow) Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
    if (showPolicy) PrivacyPolicyDialog { showPolicy = false }
}

@Composable
private fun PolicyNote(text: String, color: Color = MutedInk) {
    Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = color)
}

@Composable
internal fun PrivacyScreen(
    consent: Boolean,
    busy: Boolean,
    onConsent: (Boolean) -> Unit,
    onBack: () -> Unit,
    requiresExit: Boolean = BuildConfig.ANALYTICS_AVAILABLE,
) {
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    if (showPolicy) PrivacyPolicyDialog { showPolicy = false }
    if (confirmExit && consent && requiresExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("关闭使用统计？", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("目标和打卡记录都会保留。", color = Ink, fontWeight = FontWeight.Bold)
                    PolicyNote("为停止统计服务，一件会保存你的选择并退出。重新打开后，统计保持关闭。")
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    confirmExit = false
                    onConsent(false)
                }) { Text("关闭并退出", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) { Text("取消", color = MutedInk) }
            },
            containerColor = Color.White,
        )
    }
    FormPage {
        ScreenHeader("隐私", onBack)
        Spacer(Modifier.height(20.dp))
        if (requiresExit) {
            Text("使用统计", Modifier.fillMaxWidth().padding(bottom = 10.dp),
                color = MutedInk, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        } else {
            Column(Modifier.fillMaxWidth().background(BrandGreenSoft, RoundedCornerShape(18.dp)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("当前版本不采集统计数据", color = Forest, fontWeight = FontWeight.Bold)
                PolicyNote("本版本只在本机保存你的选择，不会启动统计服务。", Forest)
            }
            Spacer(Modifier.height(26.dp))
        }
        SettingsCard(
            title = "允许使用统计",
            value = if (consent) "已开启" else "已关闭",
            trailing = {
                Switch(
                    modifier = Modifier.semantics { contentDescription = "可选使用统计" },
                    checked = consent, enabled = !busy,
                    onCheckedChange = { enabled ->
                        if (requiresExit && !enabled) confirmExit = true else onConsent(enabled)
                    },
                )
            },
        )
        Spacer(Modifier.height(16.dp))
        if (requiresExit) {
            PolicyNote("开启后，友盟 U-App 会处理设备标识、网络信息、应用使用情况和打卡入口，帮助我们改进体验。")
            Spacer(Modifier.height(12.dp))
            PolicyNote("不包含目标名称、打卡日期明细和备份文件。")
            Spacer(Modifier.height(24.dp))
            DetailCard {
                Text("关闭后会发生什么？", fontWeight = FontWeight.Bold)
                PolicyNote("一件会保存选择并退出。重新打开后，统计保持关闭，目标和打卡记录都会保留。")
            }
        } else {
            PolicyNote("此开关仅保存选择。")
        }
        Spacer(Modifier.height(24.dp))
        SettingsCard("隐私政策", onClick = { showPolicy = true })
        Spacer(Modifier.weight(1f))
        DetailLink("返回设置 ›", onBack, Ink)
    }
}
