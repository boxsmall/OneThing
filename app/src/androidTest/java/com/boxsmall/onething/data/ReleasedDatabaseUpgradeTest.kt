package com.boxsmall.onething.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.boxsmall.onething.data.local.OneThingDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleasedDatabaseUpgradeTest {
    @Test fun originalInstallUpgradesToV4() =
        checkUpgrade(1, "cb9f80f5894d1ee2a899c2106e50b11f")

    @Test fun v11FreshInstallUpgradesToV4() =
        checkUpgrade(2, "27246e6ade2e3fc70d7475bff1fdfaed")

    @Test fun v11MigratedFromV1UpgradesToV4() =
        checkUpgrade(2, "27246e6ade2e3fc70d7475bff1fdfaed", hasSqlDefault = true)

    @Test fun previousAuditUpgradesToV4() =
        checkUpgrade(2, "6e2e87f9f934e641887fc77e9b093a4a", hasSqlDefault = true)

    @Test fun v12FreshInstallUpgradesToV4() =
        checkUpgrade(3, "27246e6ade2e3fc70d7475bff1fdfaed")

    @Test fun v12PreviouslyMigratedUpgradesToV4() =
        checkUpgrade(3, "27246e6ade2e3fc70d7475bff1fdfaed", hasSqlDefault = true)

    private fun checkUpgrade(version: Int, identity: String, hasSqlDefault: Boolean = false) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "released-upgrade-${System.nanoTime()}.db"
        val path = context.getDatabasePath(name)
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            // Create an on-disk database using the columns and hashes of the shipped versions.
            val default = if (hasSqlDefault) "DEFAULT 'other'" else ""
            val icon = if (version == 1) "" else ", iconKey TEXT NOT NULL $default"
            db.execSQL("CREATE TABLE goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, startEpochDay INTEGER NOT NULL, endEpochDay INTEGER, activeSlot INTEGER$icon)")
            db.execSQL("CREATE UNIQUE INDEX index_goals_activeSlot ON goals(activeSlot)")
            db.execSQL("CREATE TABLE completions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, goalId INTEGER NOT NULL, dateEpochDay INTEGER NOT NULL, completedAtMillis INTEGER NOT NULL, FOREIGN KEY(goalId) REFERENCES goals(id) ON DELETE CASCADE)")
            db.execSQL("CREATE INDEX index_completions_goalId ON completions(goalId)")
            db.execSQL("CREATE UNIQUE INDEX index_completions_goalId_dateEpochDay ON completions(goalId,dateEpochDay)")
            if (version == 1) {
                db.execSQL("INSERT INTO goals VALUES (8,'当前目标',20000,NULL,1),(3,'已结束目标',19000,19003,NULL)")
            } else {
                db.execSQL("INSERT INTO goals VALUES (8,'当前目标',20000,NULL,1,'read'),(3,'已结束目标',19000,19003,NULL,'walk')")
            }
            db.execSQL("INSERT INTO completions VALUES (12,8,20001,1234),(13,8,20002,5678),(4,3,19001,999)")
            // Clock rollback could predate both the goal start and its latest completion.
            db.execSQL("UPDATE goals SET endEpochDay = 18999 WHERE id = 3")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES (42,?)", arrayOf(identity))
            db.version = version
        }
        val db = Room.databaseBuilder(context, OneThingDatabase::class.java, name)
            .addMigrations(
                OneThingDatabase.MIGRATION_1_2,
                OneThingDatabase.MIGRATION_2_3,
                OneThingDatabase.MIGRATION_3_4,
            ).build()
        try {
            assertEquals(if (version == 1) "other" else "read", db.goalDao().getActive()!!.iconKey)
            assertEquals(8L, db.goalDao().getActive()!!.id)
            assertEquals(if (version == 1) "other" else "walk", db.goalDao().getById(3)!!.iconKey)
            assertEquals(19001L, db.goalDao().getById(3)!!.endEpochDay)
            assertNull(db.restoreStateDao().get())
            val records = db.completionDao().getAll()
            assertEquals(listOf(4L, 12L, 13L), records.map { it.id })
            assertEquals(listOf(999L, 1234L, 5678L), records.map { it.completedAtMillis })
            assertEquals(listOf("APP", "APP", "APP"), records.map { it.source })
            assertEquals(listOf(20001L, 20002L), db.completionDao().getDates(8))
            assertEquals(listOf(19001L), db.completionDao().getDates(3))
            val sql = db.openHelper.writableDatabase
            sql.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
            assertEquals(4, sql.version)
            sql.execSQL("INSERT INTO completions(goalId,dateEpochDay,completedAtMillis) VALUES(8,20003,7777)")
            assertEquals("APP", db.completionDao().getSource(8, 20003))
            db.goalDao().updateActiveIcon("sleep")
            assertEquals("sleep", db.goalDao().getActive()!!.iconKey)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
