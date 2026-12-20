package com.boxsmall.onething.data

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.boxsmall.onething.backup.BackupManager
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.data.local.GoalEntity
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.data.local.RestoreState
import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.data.settings.SettingsStore
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRestoreDeviceTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val directory = app.cacheDir.resolve("backup-test-" + UUID.randomUUID())
    private val context = object : ContextWrapper(app) {
        override fun getNoBackupFilesDir(): File = directory
    }
    private val file = directory.resolve("export.json")
    private val uri = Uri.fromFile(file)
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.IO)
    private fun store(name: String) = PreferenceDataStoreFactory.create(scope = scope) {
        directory.resolve("$name.preferences_pb")
    }

    private val ordinary = store("settings")
    private val device = store("device")
    private val settings = SettingsStore(ordinary, device)
    private var day = LocalDate.of(2026, 12, 19)
    private val dates = DateProvider { day }
    private val callbacks = mutableListOf<String>()
    private lateinit var db: OneThingDatabase
    private lateinit var manager: BackupManager
    private lateinit var repo: GoalRepository

    @Before fun setUp() {
        directory.mkdirs()
        db = Room.inMemoryDatabaseBuilder(app, OneThingDatabase::class.java).build()
        repo = GoalRepository(db, db.goalDao(), db.completionDao(), dates) { LocalTime.of(10, 0) }
        manager = BackupManager(
            context, db, settings, dates,
            beforeRestore = { callbacks.add("before") },
            afterRestore = { callbacks.add("after") },
        )
    }

    @After fun tearDown() {
        runBlocking { job.cancelAndJoin() }
        db.close()
        directory.deleteRecursively()
    }

    @Test fun previewUsesValidatedBytesAndRestoreCanBeReversedWithoutInheritingConsent() = runBlocking {
        repo.createGoal("晨跑", "walk")
        repo.completeToday()
        repo.endActiveGoal()
        val id = repo.createGoal("阅读", "read")
        repo.completeTodayWithFeedback("WIDGET")
        day = day.plusDays(2)
        repo.backfillYesterday(id, day)
        repo.completeTodayWithFeedback("NOTIFICATION")
        settings.setAnalyticsConsent(true)
        settings.setHideWidgetName(true)
        settings.updateReminder(true, 18, 17)
        settings.trySnooze(day.toEpochDay())
        val original = repo.observeActiveGoal().first()
        val history = repo.observeHistory().first()
        val records = db.completionDao().getAll()
        manager.exportJson(uri)
        val json = file.readText()
        assertFalse(json.contains("analyticsConsent"))
        assertFalse(json.contains("snooze"))
        val preview = manager.preview(uri)
        assertEquals(2, preview.goalCount)
        assertEquals(4, preview.completionCount)
        assertFalse(manager.hasSnapshot())
        file.writeText("changed after preview")
        settings.setAnalyticsConsent(false)
        settings.setHideWidgetName(false)
        settings.updateReminder(false, 12, 34)
        repo.replaceActiveGoal("拉伸")
        val beforeImport = repo.observeActiveGoal().first()
        val beforeRecords = db.completionDao().getAll()
        manager.restore(preview)
        assertTrue(manager.hasSnapshot())
        assertEquals(original, repo.observeActiveGoal().first())
        assertEquals(history, repo.observeHistory().first())
        assertEquals(records, db.completionDao().getAll())
        val imported = settings.settings.first()
        assertEquals(false, imported.analyticsConsent)
        assertTrue(imported.hideWidgetName)
        assertEquals(17, imported.reminderMinute)
        assertEquals(0, imported.snoozeCountToday)
        assertNull(imported.snoozeDate)
        settings.setAnalyticsConsent(true)
        manager.restore(manager.previewSnapshot())
        assertEquals(beforeImport, repo.observeActiveGoal().first())
        assertEquals(beforeRecords, db.completionDao().getAll())
        val restored = settings.settings.first()
        assertEquals(true, restored.analyticsConsent)
        // Restoring the original, less private settings must not reveal the goal name.
        assertTrue(restored.hideWidgetName)
        assertEquals(34, restored.reminderMinute)
        assertEquals(listOf("before", "after", "before", "after"), callbacks)
    }

    @Test fun invalidFormatVersionTypesAndDuplicatesNeverTouchLiveData() = runBlocking {
        repo.createGoal("睡觉")
        repo.completeToday()
        val original = repo.observeActiveGoal().first()
        manager.exportJson(uri)
        val valid = file.readText()
        val version = "\"schemaVersion\":1"
        assertTrue(valid.contains(version))
        for (invalid in listOf(
            valid.dropLast(1),
            valid + "{}",
            valid.replace(version, "\"schemaVersion\":2"),
            valid.replace(version, "\"schemaVersion\":\"1\""),
            valid.replace(version, "$version,$version"),
            valid.replace("\"source\":\"APP\"", "\"source\":\"UNKNOWN\""),
            valid.replace("\"reminderHour\":20", "\"reminderHour\":4294967316"),
            valid.replace("\"onboardingCompleted\":false", "\"analyticsConsent\":true"),
        )) {
            file.writeText(invalid)
            assertTrue(runCatching { manager.preview(uri) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals(original, repo.observeActiveGoal().first())
        assertFalse(manager.hasSnapshot())
        assertTrue(callbacks.isEmpty())
    }

    @Test fun failedFirstImportRollsBackDeletedRowsWithoutPublishingStagedSnapshot() = runBlocking {
        repo.createGoal("晨跑")
        repo.completeToday()
        manager.exportJson(uri)
        val preview = manager.preview(uri)
        repo.replaceActiveGoal("阅读", completeNewGoalToday = true)
        settings.setHideWidgetName(true)
        val previous = db.goalDao().getAll()
        val records = db.completionDao().getAll()
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER simulate_failure BEFORE INSERT ON completions BEGIN SELECT RAISE(ABORT, 'failed'); END",
        )
        assertTrue(runCatching { manager.restore(preview) }.isFailure)
        assertEquals(previous, db.goalDao().getAll())
        assertEquals(records, db.completionDao().getAll())
        assertTrue(settings.settings.first().hideWidgetName)
        assertFalse(manager.hasSnapshot())
        assertEquals(listOf("before", "after"), callbacks)
    }

    @Test fun failedRollbackRetainsOriginalSnapshotAcrossBeforeHookAndSqlFailure() = runBlocking {
        repo.createGoal("甲")
        repo.completeToday()
        val original = db.goalDao().getAll()
        val originalRecords = db.completionDao().getAll()
        repo.renameActiveGoal("乙")
        manager.exportJson(uri)
        repo.renameActiveGoal("甲")
        manager.restore(manager.preview(uri))
        assertEquals("乙", db.goalDao().getActive()?.name)
        val failBefore = BackupManager(context, db, settings, dates, beforeRestore = { error("故障") })
        assertTrue(runCatching { failBefore.restore(failBefore.previewSnapshot()) }.isFailure)
        assertEquals(original, manager.previewSnapshot().data.goals)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER interrupt_revert BEFORE INSERT ON restore_state BEGIN SELECT RAISE(ABORT, 'failed'); END",
        )
        assertTrue(runCatching { manager.restore(manager.previewSnapshot()) }.isFailure)
        assertEquals("乙", db.goalDao().getActive()?.name)
        assertEquals(original, manager.previewSnapshot().data.goals)
        assertEquals(originalRecords, manager.previewSnapshot().data.completions)
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER interrupt_revert")
        manager.restore(manager.previewSnapshot())
        assertEquals(original, db.goalDao().getAll())
        assertEquals("乙", manager.previewSnapshot().data.goals.single().name)
    }

    @Test fun processDeathAfterRoomCommitReplaysSettingsBeforeFirstWidgetRead() = runBlocking {
        val name = "restore-recovery-" + UUID.randomUUID() + ".db"
        var disk = Room.databaseBuilder(app, OneThingDatabase::class.java, name).build()
        try {
            settings.setAnalyticsConsent(false)
            settings.setHideWidgetName(true)
            settings.trySnooze(day.toEpochDay())
            val desired = AppSettings(reminderHour = 6, reminderMinute = 45, hideWidgetName = false)
            val pending = RestoreState.pending(1, desired, settings.settings.first())
            // The process stops between the durable Room commit and the preferences update.
            disk.withTransaction {
                disk.goalDao().insert(GoalEntity(name = "导入的目标", startEpochDay = day.toEpochDay()))
                disk.restoreStateDao().put(pending)
            }
            disk.close()
            disk = Room.databaseBuilder(app, OneThingDatabase::class.java, name).build()
            val restarted = SettingsStore(ordinary, device)
            val cold = BackupManager(context, disk, restarted, dates)
            val reads = List(4) { async { restarted.settings.first() } }.awaitAll()
            for (value in reads) {
                assertEquals(6, value.reminderHour)
                assertEquals(45, value.reminderMinute)
                assertTrue(value.hideWidgetName)
                assertEquals(false, value.analyticsConsent)
                assertEquals(0, value.snoozeCountToday)
            }
            assertEquals("导入的目标", disk.goalDao().getActive()?.name)
            assertEquals(false, disk.restoreStateDao().get()?.settingsPending)
            assertTrue(cold.recoverPendingRestore())
            // Simulate a second crash after DataStore success but before clearing the flag.
            disk.restoreStateDao().put(pending)
            val again = SettingsStore(ordinary, device)
            val newProcess = BackupManager(context, disk, again, dates)
            assertTrue(newProcess.recoverPendingRestore())
            assertEquals(reads.first(), again.settings.first())
            again.setHideWidgetName(false)
            assertTrue(newProcess.recoverPendingRestore())
            assertFalse(again.settings.first().hideWidgetName)
        } finally {
            disk.close()
            app.deleteDatabase(name)
        }
    }

    @Test fun consentStaysOnThisDeviceAndSnoozeLimitIsAtomic() = runBlocking {
        assertNull(settings.settings.first().analyticsConsent)
        settings.setAnalyticsConsent(true)
        settings.setHideWidgetName(true)
        val migrated = SettingsStore(ordinary, store("another-device")).settings.first()
        assertNull(migrated.analyticsConsent)
        assertTrue(migrated.hideWidgetName)
        val requests = List(8) { async { settings.trySnooze(day.toEpochDay()) } }.awaitAll()
        assertEquals(2, requests.count { it })
        assertEquals(2, settings.settings.first().snoozeCountToday)
        assertTrue(settings.trySnooze(day.plusDays(1).toEpochDay()))
        assertEquals(1, settings.settings.first().snoozeCountToday)
    }
}
