package com.boxsmall.onething.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [GoalEntity::class, CompletionEntity::class, RestoreState::class],
    version = 4,
    exportSchema = true,
)
abstract class OneThingDatabase : RoomDatabase() {
    abstract fun goalDao(): GoalDao
    abstract fun completionDao(): CompletionDao
    abstract fun restoreStateDao(): RestoreStateDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE goals ADD COLUMN iconKey TEXT NOT NULL DEFAULT 'other'")
            }
        }
        // V1.1 and the isolated audit both used version 2, with different Room
        // identity hashes and SQL defaults. Their columns and constraints match.
        // Let Room validate those structures and write the v3 identity without
        // rebuilding tables or touching user records. The Kotlin default and
        // repository fallback supply "other" for all newly created goals.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE completions ADD COLUMN source TEXT NOT NULL DEFAULT 'APP'")
                db.execSQL("CREATE TABLE IF NOT EXISTS restore_state (id INTEGER NOT NULL PRIMARY KEY, snapshotSlot INTEGER NOT NULL, settingsPending INTEGER NOT NULL, onboardingCompleted INTEGER NOT NULL, reminderEnabled INTEGER NOT NULL, reminderHour INTEGER NOT NULL, reminderMinute INTEGER NOT NULL, hideWidgetName INTEGER NOT NULL, lastBackfillEpochDay INTEGER)")
                // Older builds could end a goal before its last record after a clock rollback.
                db.execSQL("UPDATE goals SET endEpochDay = MAX(endEpochDay, startEpochDay, COALESCE((SELECT MAX(dateEpochDay) FROM completions WHERE goalId = goals.id), startEpochDay)) WHERE endEpochDay IS NOT NULL")
            }
        }

        fun create(context: Context): OneThingDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OneThingDatabase::class.java,
                "onething.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
    }
}
