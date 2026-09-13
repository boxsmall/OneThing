package com.boxsmall.onething.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [GoalEntity::class, CompletionEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class OneThingDatabase : RoomDatabase() {
    abstract fun goalDao(): GoalDao
    abstract fun completionDao(): CompletionDao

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
        fun create(context: Context): OneThingDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OneThingDatabase::class.java,
                "onething.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
