package com.boxsmall.onething.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.boxsmall.onething.data.settings.AppSettings

/**
 * Committed with the imported goals. The slot selects the private rollback file, and
 * pending settings can be replayed after process death without importing device consent.
 */
@Entity(tableName = "restore_state")
data class RestoreState(
    @PrimaryKey val id: Int = 1,
    val snapshotSlot: Int,
    val settingsPending: Boolean = true,
    val onboardingCompleted: Boolean,
    val reminderEnabled: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
    val hideWidgetName: Boolean,
    val lastBackfillEpochDay: Long?,
) {
    fun settings() = AppSettings(
        onboardingCompleted = onboardingCompleted,
        reminderEnabled = reminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        hideWidgetName = hideWidgetName,
        lastBackfillEpochDay = lastBackfillEpochDay,
    )

    companion object {
        fun pending(slot: Int, incoming: AppSettings, previous: AppSettings) = RestoreState(
            snapshotSlot = slot,
            onboardingCompleted = incoming.onboardingCompleted,
            reminderEnabled = incoming.reminderEnabled,
            reminderHour = incoming.reminderHour,
            reminderMinute = incoming.reminderMinute,
            hideWidgetName = previous.hideWidgetName || incoming.hideWidgetName,
            lastBackfillEpochDay = incoming.lastBackfillEpochDay,
        )
    }
}

@Dao
interface RestoreStateDao {
    @Query("SELECT * FROM restore_state WHERE id = 1")
    suspend fun get(): RestoreState?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(state: RestoreState)

    @Query("UPDATE restore_state SET settingsPending = 0 WHERE id = 1")
    suspend fun markApplied()
}
