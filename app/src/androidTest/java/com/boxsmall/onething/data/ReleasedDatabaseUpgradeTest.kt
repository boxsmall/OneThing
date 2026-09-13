package com.boxsmall.onething.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.boxsmall.onething.data.local.OneThingDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReleasedDatabaseUpgradeTest {
    @Test fun v11FreshInstallUpgradesWithoutLosingRecords() = checkUpgrade(false, "27246e6ade2e3fc70d7475bff1fdfaed")
    @Test fun v11MigratedFromV1UpgradesWithoutLosingRecords() = checkUpgrade(true, "27246e6ade2e3fc70d7475bff1fdfaed")
    @Test fun previousAuditUpgradesWithoutLosingRecords() = checkUpgrade(true, "6e2e87f9f934e641887fc77e9b093a4a")

    private fun checkUpgrade(hasSqlDefault: Boolean, identity: String) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "released-upgrade-${System.nanoTime()}.db"
        val path = context.getDatabasePath(name)
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            val default = if (hasSqlDefault) "DEFAULT 'other'" else ""
            db.execSQL("CREATE TABLE goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, iconKey TEXT NOT NULL $default, startEpochDay INTEGER NOT NULL, endEpochDay INTEGER, activeSlot INTEGER)")
            db.execSQL("CREATE UNIQUE INDEX index_goals_activeSlot ON goals(activeSlot)")
            db.execSQL("CREATE TABLE completions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, goalId INTEGER NOT NULL, dateEpochDay INTEGER NOT NULL, completedAtMillis INTEGER NOT NULL, FOREIGN KEY(goalId) REFERENCES goals(id) ON DELETE CASCADE)")
            db.execSQL("CREATE INDEX index_completions_goalId ON completions(goalId)")
            db.execSQL("CREATE UNIQUE INDEX index_completions_goalId_dateEpochDay ON completions(goalId,dateEpochDay)")
            db.execSQL("INSERT INTO goals VALUES (8,'当前目标','read',20000,NULL,1),(3,'已结束目标','walk',19000,19003,NULL)")
            db.execSQL("INSERT INTO completions VALUES (12,8,20001,1234),(13,8,20002,5678),(4,3,19001,999)")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES (42,?)", arrayOf(identity))
            db.version = 2
        }
        val db = Room.databaseBuilder(context, OneThingDatabase::class.java, name)
            .addMigrations(OneThingDatabase.MIGRATION_1_2, OneThingDatabase.MIGRATION_2_3).build()
        try {
            assertEquals("read", db.goalDao().getActive()!!.iconKey)
            assertEquals(8L, db.goalDao().getActive()!!.id)
            assertEquals("walk", db.goalDao().getById(3)!!.iconKey)
            assertEquals(19003L, db.goalDao().getById(3)!!.endEpochDay)
            assertEquals(listOf(20001L,20002L), db.completionDao().getDates(8))
            assertEquals(listOf(19001L), db.completionDao().getDates(3))
            db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { assertEquals(0,it.count) }
            assertEquals(3, db.openHelper.writableDatabase.version)
            db.goalDao().updateActiveIcon("sleep")
            assertEquals("sleep", db.goalDao().getActive()!!.iconKey)
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
