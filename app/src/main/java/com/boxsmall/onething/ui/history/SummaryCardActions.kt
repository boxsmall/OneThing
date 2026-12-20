package com.boxsmall.onething.ui

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.ui.theme.Forest
import com.boxsmall.onething.ui.theme.Hairline
import com.boxsmall.onething.ui.theme.Ink
import com.boxsmall.onething.ui.theme.MutedInk
import com.boxsmall.onething.ui.theme.Paper
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SummaryCardActions(goal: GoalSnapshot, onShared: () -> Unit) {
    var showPreview by rememberSaveable(goal.id) { mutableStateOf(false) }
    if (goal.completionDates.isEmpty()) {
        DetailLink("查看总结分享卡 ›", { showPreview = true }, Forest)
    } else {
        DetailCard(Modifier.clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button) { showPreview = true }) {
            Text("查看总结分享卡 ›", Modifier.fillMaxWidth(), color = Forest, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center)
            Text("想留张图片，可以现在保存。", Modifier.fillMaxWidth(), color = MutedInk, fontSize = 14.sp,
                textAlign = TextAlign.Center)
        }
    }
    if (!showPreview) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failedSave by rememberSaveable(goal.id) { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    var renderFailed by remember { mutableStateOf(false) }
    val image by produceState<Bitmap?>(null, goal, generation) {
        renderFailed = false
        try {
            value = withContext(Dispatchers.Default) { renderSummaryCard(context, goal) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            renderFailed = true
        }
    }
    fun close() {
        if (!busy) {
            if (failedSave) failedSave = false else showPreview = false
        }
    }
    fun deliver(saving: Boolean, action: suspend (Bitmap) -> String?) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                val bitmap = image ?: withContext(Dispatchers.Default) { renderSummaryCard(context, goal) }
                message = action(bitmap)
                failedSave = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (saving) failedSave = true else message = "暂时无法分享图片，请稍后重试。"
            } finally {
                busy = false
            }
        }
    }
    val chooseFile = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        if (uri != null) deliver(true) { bitmap ->
            withContext(Dispatchers.IO) { writeImage(context, uri, bitmap) }
            "图片已保存"
        }
    }
    fun save() {
        val name = "OneThing-${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= 29) {
            deliver(true) { card ->
                withContext(Dispatchers.IO) { saveToAlbum(context, name, card) }
                "已保存到相册"
            }
        } else {
            runCatching { chooseFile.launch(name) }.onFailure { failedSave = true }
        }
    }
    Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper, contentColor = Ink) {
            key(failedSave) {
                FormPage {
                    ScreenHeader("总结分享卡", ::close)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (failedSave) {
                        Spacer(Modifier.height(112.dp))
                        GoalIconImage(goal.iconKey)
                        Spacer(Modifier.height(30.dp))
                        Text("图片未保存", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(12.dp))
                        Text("目标和打卡记录都还在。", color = MutedInk)
                        Spacer(Modifier.height(38.dp))
                        DetailCard {
                            Text("可以这样试试", fontWeight = FontWeight.Bold)
                            Text("检查手机的可用空间，再试一次。也可以返回分享卡，直接分享图片。",
                                style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                        }
                        Spacer(Modifier.weight(1f))
                        Spacer(Modifier.height(32.dp))
                        PrimaryButton("重新保存", !busy, onClick = ::save)
                        DetailLink("返回分享卡 ›", ::close, enabled = !busy)
                    } else {
                        Spacer(Modifier.height(18.dp))
                        val bitmap = image
                        when {
                            renderFailed -> {
                                Text("分享卡生成失败，目标和打卡记录都还在。")
                                DetailLink("重新生成", { generation++ }, Forest)
                            }
                            bitmap == null -> CircularProgressIndicator()
                            else -> Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "「${goal.name}」从 ${goal.startDate} 到 ${goal.endDate} 的完成记录与统计",
                                modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()
                                    .aspectRatio(1080f / 1536f).clip(RoundedCornerShape(20.dp))
                                    .border(1.dp, Hairline, RoundedCornerShape(20.dp)),
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("图片包含目标名称和每日记录。", color = MutedInk,
                            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.weight(1f))
                        Spacer(Modifier.height(16.dp))
                        message?.let { Text(it, color = Ink, modifier = Modifier.padding(bottom = 12.dp)) }
                        PrimaryButton(if (Build.VERSION.SDK_INT >= 29) "保存到相册" else "选择位置保存图片",
                            !busy && bitmap != null, onClick = ::save)
                        DetailLink("分享图片 ›", {
                            deliver(false) { card ->
                                val intent = withContext(Dispatchers.IO) { shareImage(context, card) }
                                context.startActivity(Intent.createChooser(intent, "分享总结卡"))
                                onShared()
                                null
                            }
                        }, Forest, !busy && bitmap != null)
                    }
                }
            }
        }
    }
}

private fun encode(bitmap: Bitmap, output: OutputStream) {
    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw IOException("保存失败")
}

private fun writeImage(context: Context, uri: Uri, bitmap: Bitmap) {
    val stream = context.contentResolver.openOutputStream(uri, "w") ?: throw IOException("无法写入图片")
    stream.use { encode(bitmap, it) }
}

@RequiresApi(29)
private fun saveToAlbum(context: Context, name: String, bitmap: Bitmap) {
    val resolver = context.contentResolver
    val uri = resolver.insert(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OneThing")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        },
    ) ?: throw IOException("无法创建图片")
    try {
        writeImage(context, uri, bitmap)
        val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        if (resolver.update(uri, ready, null, null) != 1) throw IOException("无法完成保存")
    } catch (error: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw error
    }
}

private fun shareImage(context: Context, card: Bitmap): Intent {
    val folder = File(context.cacheDir, "summary").apply { mkdirs() }
    val expiry = System.currentTimeMillis() - 86_400_000L
    folder.listFiles()?.filter { it.name.startsWith("card-") && it.lastModified() < expiry }
        ?.forEach { it.delete() }
    val file = File.createTempFile("card-", ".png", folder)
    file.outputStream().use { encode(card, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    return Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("总结卡", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
