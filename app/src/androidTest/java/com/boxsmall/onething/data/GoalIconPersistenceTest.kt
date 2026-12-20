package com.boxsmall.onething.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.data.local.OneThingDatabase
import com.boxsmall.onething.domain.GoalIcon
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GoalIconPersistenceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 9, 13)
    private fun repository(db: OneThingDatabase) = GoalRepository(db, db.goalDao(), db.completionDao(),
        object : DateProvider { override fun today() = today })

    @Test fun migrationPreservesExistingGoalsAndCompletions() = runBlocking {
        val name = "icon-migration-${System.nanoTime()}.db"
        val path = context.getDatabasePath(name)
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, startEpochDay INTEGER NOT NULL, endEpochDay INTEGER, activeSlot INTEGER)")
            db.execSQL("CREATE UNIQUE INDEX index_goals_activeSlot ON goals(activeSlot)")
            db.execSQL("CREATE TABLE completions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, goalId INTEGER NOT NULL, dateEpochDay INTEGER NOT NULL, completedAtMillis INTEGER NOT NULL, FOREIGN KEY(goalId) REFERENCES goals(id) ON DELETE CASCADE)")
            db.execSQL("CREATE INDEX index_completions_goalId ON completions(goalId)")
            db.execSQL("CREATE UNIQUE INDEX index_completions_goalId_dateEpochDay ON completions(goalId,dateEpochDay)")
            db.execSQL("INSERT INTO goals VALUES (1,'已有目标',20000,NULL,1)")
            db.execSQL("INSERT INTO goals VALUES (2,'历史目标',19000,19010,NULL)")
            db.execSQL("INSERT INTO completions VALUES (1,1,20001,1234)")
            db.version = 1
        }
        val db = Room.databaseBuilder(context, OneThingDatabase::class.java, name)
            .addMigrations(OneThingDatabase.MIGRATION_1_2, OneThingDatabase.MIGRATION_2_3, OneThingDatabase.MIGRATION_3_4).build()
        try {
            assertEquals("已有目标", db.goalDao().getActive()!!.name)
            assertEquals("other", db.goalDao().getActive()!!.iconKey)
            assertEquals("历史目标", db.goalDao().getById(2)!!.name)
            assertEquals(listOf(20001L), db.completionDao().getDates(1))
            assertTrue(repository(db).updateActiveIcon("read"))
            assertEquals(listOf(20001L), db.completionDao().getDates(1))
        } finally { db.close(); context.deleteDatabase(name) }
    }

    @Test fun everyIconSurvivesReopenAndEndedGoalsKeepTheirOwnIcon() = runBlocking {
        val name = "icon-persistence-${System.nanoTime()}.db"
        var db = Room.databaseBuilder(context, OneThingDatabase::class.java, name).build()
        try {
            for (icon in GoalIcon.entries) {
                val repo = repository(db)
                repo.createGoal(icon.label, icon.key)
                assertEquals(icon.key, repo.observeActiveGoal().first()!!.iconKey)
                repo.endActiveGoal()
            }
            repository(db).createGoal("可更换", "walk")
            repository(db).completeToday()
            repository(db).updateActiveIcon("water")
            db.close()
            db = Room.databaseBuilder(context, OneThingDatabase::class.java, name).build()
            assertEquals("water", repository(db).observeActiveGoal().first()!!.iconKey)
            assertEquals(setOf(today), repository(db).observeActiveGoal().first()!!.completionDates)
            assertEquals(GoalIcon.entries.map { it.key }.toSet(), repository(db).observeHistory().first().map { it.iconKey }.toSet())
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
