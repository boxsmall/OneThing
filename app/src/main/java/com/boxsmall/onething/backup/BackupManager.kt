package com.boxsmall.onething.backup

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import androidx.room.withTransaction
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.data.local.RestoreState
import com.boxsmall.onething.data.settings.SettingsStore
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class BackupManager(
    context: Context,
    private val database: OneThingDatabase,
    private val settingsStore: SettingsStore,
    private val dateProvider: DateProvider,
    private val beforeRestore: suspend () -> Unit = {},
    private val afterRestore: suspend () -> Unit = {},
    private val restoreMutex: Mutex = Mutex(),
) {
    private val resolver = context.contentResolver
    private val snapshots = listOf(
        AtomicFile(context.noBackupFilesDir.resolve("before-restore.json")),
        AtomicFile(context.noBackupFilesDir.resolve("before-restore-alt.json")),
    )
    private val restoreState = database.restoreStateDao()

    init {
        settingsStore.bindRestoreState(restoreState)
    }

    suspend fun recoverPendingRestore(): Boolean = settingsStore.recoverPendingRestore()

    private suspend fun activeSlot(): Int = restoreState.get()?.snapshotSlot ?: 0

    suspend fun exportJson(uri: Uri) = export(uri) { data, output ->
        BackupJson.write(output, data)
    }

    suspend fun exportCsv(uri: Uri) = export(uri) { data, output ->
        output.bufferedWriter(Charsets.UTF_8).use { data.writeCsv(it, dateProvider.today()) }
    }

    private suspend fun export(uri: Uri, write: (BackupData, OutputStream) -> Unit) = withContext(Dispatchers.IO) {
        val data = restoreMutex.withLock { currentData().portable() }
        try {
            val output = resolver.openOutputStream(uri, "wt") ?: throw IOException()
            output.use { write(data, it) }
        } catch (error: IOException) {
            throw IllegalArgumentException("导出失败，请检查可用空间或重新选择文件位置", error)
        } catch (error: SecurityException) {
            throw IllegalArgumentException("无法写入，请重新选择文件位置", error)
        }
    }

    suspend fun preview(uri: Uri): BackupPreview = withContext(Dispatchers.IO) {
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException()
            BackupPreview(input.use(BackupJson::read))
        } catch (error: IOException) {
            throw IllegalArgumentException("无法读取备份，请重新选择文件", error)
        } catch (error: SecurityException) {
            throw IllegalArgumentException("无法读取备份，请重新选择文件", error)
        }
    }

    suspend fun hasSnapshot(): Boolean = withContext(Dispatchers.IO) {
        restoreMutex.withLock {
            try {
                snapshots[activeSlot()].openRead().use { true }
            } catch (_: IOException) {
                false
            }
        }
    }

    suspend fun previewSnapshot(): BackupPreview = withContext(Dispatchers.IO) {
        restoreMutex.withLock {
            try {
                BackupPreview(snapshots[activeSlot()].openRead().use(BackupJson::read))
            } catch (error: IOException) {
                throw IllegalArgumentException("未找到可用的回退快照", error)
            }
        }
    }

    suspend fun restore(preview: BackupPreview) = withContext(Dispatchers.IO) {
        restoreMutex.withLock {
            val incoming = preview.data.portable()
            incoming.validate()
            val oldSlot = activeSlot()
            val nextSlot = 1 - oldSlot
            // Only the inactive file is replaced. The same SQLite commit that publishes
            // the new goals selects the new snapshot, even when restoring a snapshot itself.
            saveSnapshot(snapshots[nextSlot], currentData().portable())
            withContext(NonCancellable) {
                var committed = false
                try {
                    beforeRestore()
                    val applied = settingsStore.commitRestore { current ->
                        database.withTransaction {
                            database.goalDao().deleteAll()
                            database.goalDao().insertAll(incoming.goals)
                            database.completionDao().insertAll(incoming.completions)
                            restoreState.put(RestoreState.pending(nextSlot, incoming.settings, current))
                        }
                        committed = true
                    }
                    if (applied) snapshots[oldSlot].delete()
                    else throw IOException("设置尚未保存")
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    if (committed) {
                        throw IllegalStateException("目标与记录已恢复，设置将在下次启动时重试，请检查可用空间", error)
                    }
                    throw IllegalStateException("恢复失败，已保留原数据和上次快照，请检查可用空间", error)
                } finally {
                    // Callbacks can safely read settings again outside both the DB and settings locks.
                    afterRestore()
                }
            }
        }
    }

    private suspend fun currentData(): BackupData {
        val settings = settingsStore.settings.first()
        return database.withTransaction {
            BackupData(database.goalDao().getAll(), database.completionDao().getAll(), settings)
        }
    }

    private fun saveSnapshot(snapshot: AtomicFile, data: BackupData) {
        try {
            val output = snapshot.startWrite()
            try {
                BackupJson.write(output, data)
                output.fd.sync()
                snapshot.finishWrite(output)
            } catch (error: Throwable) {
                snapshot.failWrite(output)
                throw error
            }
            // Some file systems report failed renames only via logs. Verify before deleting any rows.
            check(snapshot.openRead().use(BackupJson::read) == data)
        } catch (error: Exception) {
            throw IllegalStateException("无法保存导入前快照，请检查可用空间。原数据未更改", error)
        }
    }
}
