package com.boxsmall.onething.data.settings

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.boxsmall.onething.data.local.RestoreStateDao
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.dataStore by preferencesDataStore(name = "app_settings")

class SettingsStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val deviceStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.dataStore, devicePreferences(context.applicationContext))

    private val settingsGate = Mutex()
    private var restoreDao: RestoreStateDao? = null
    private var checked = false
    private val pending = MutableStateFlow<AppSettings?>(null)

    private val stored = combine(dataStore.data, deviceStore.data) { preferences, device ->
        AppSettings(
            onboardingCompleted = preferences[Keys.ONBOARDING_COMPLETED] ?: false,
            reminderEnabled = preferences[Keys.REMINDER_ENABLED] ?: true,
            reminderHour = preferences[Keys.REMINDER_HOUR] ?: 20,
            reminderMinute = preferences[Keys.REMINDER_MINUTE] ?: 0,
            hideWidgetName = preferences[Keys.HIDE_WIDGET_NAME] ?: false,
            lastBackfillEpochDay = preferences[Keys.LAST_BACKFILL_EPOCH_DAY],
            snoozeDate = preferences[Keys.SNOOZE_DATE],
            snoozeCountToday = preferences[Keys.SNOOZE_COUNT_TODAY] ?: 0,
            analyticsConsent = device[Keys.ANALYTICS_CONSENT],
        )
    }

    // This lock is independent of the app's action mutex. Consumers such as a cold-start
    // widget wait for recovery before reading any prior preferences.
    val settings: Flow<AppSettings> = combine(stored, pending) { current, staged ->
        staged?.copy(
            analyticsConsent = current.analyticsConsent,
            hideWidgetName = staged.hideWidgetName || current.hideWidgetName,
        ) ?: current
    }.onStart { recoverPendingRestore() }

    internal fun bindRestoreState(dao: RestoreStateDao) {
        restoreDao = dao
        checked = false
    }

    internal suspend fun recoverPendingRestore(): Boolean = settingsGate.withLock { recoverLocked() }

    // Caller starts and ends the Room transaction inside this block. No settings flow is
    // collected while holding that transaction, and replay happens only after DB commit.
    internal suspend fun commitRestore(block: suspend (AppSettings) -> Unit): Boolean = settingsGate.withLock {
        check(recoverLocked()) { "上次恢复的设置尚未保存，请检查可用空间" }
        val current = stored.first()
        checked = false
        block(current)
        recoverLocked()
    }

    private suspend fun recoverLocked(): Boolean {
        if (checked) return true
        val dao = restoreDao ?: return true
        val state = dao.get()
        if (state?.settingsPending == true) {
            val target = state.settings()
            pending.value = target
            try {
                restoreSettings(target)
                dao.markApplied()
            } catch (_: IOException) {
                return false
            } catch (_: SQLiteException) {
                return false
            }
        }
        pending.value = null
        checked = true
        return true
    }

    private suspend fun change(block: suspend () -> Unit) = settingsGate.withLock {
        if (!recoverLocked()) throw IOException("恢复的设置暂未保存，请检查可用空间")
        block()
    }

    suspend fun completeOnboarding() = change {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    suspend fun disableReminder() = change {
        dataStore.edit { it[Keys.REMINDER_ENABLED] = false }
    }

    suspend fun updateReminder(enabled: Boolean, hour: Int, minute: Int) = change {
        require(hour in 0..23)
        require(minute in 0..59)
        dataStore.edit {
            it[Keys.REMINDER_ENABLED] = enabled
            it[Keys.REMINDER_HOUR] = hour
            it[Keys.REMINDER_MINUTE] = minute
        }
    }

    internal suspend fun readAnalyticsConsent(): Boolean =
        deviceStore.data.first()[Keys.ANALYTICS_CONSENT] == true

    suspend fun setAnalyticsConsent(value: Boolean) {
        deviceStore.edit { it[Keys.ANALYTICS_CONSENT] = value }
    }

    suspend fun setHideWidgetName(value: Boolean) = change {
        dataStore.edit { it[Keys.HIDE_WIDGET_NAME] = value }
    }

    suspend fun setLastBackfillEpochDay(day: Long) = change {
        dataStore.edit { it[Keys.LAST_BACKFILL_EPOCH_DAY] = day }
    }

    suspend fun trySnooze(day: Long): Boolean {
        var accepted = false
        change {
            dataStore.edit {
                val count = if (it[Keys.SNOOZE_DATE] == day) it[Keys.SNOOZE_COUNT_TODAY] ?: 0 else 0
                if (count < 2) {
                    it[Keys.SNOOZE_DATE] = day
                    it[Keys.SNOOZE_COUNT_TODAY] = count + 1
                    accepted = true
                }
            }
        }
        return accepted
    }

    internal suspend fun restoreSettings(value: AppSettings) {
        dataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = value.onboardingCompleted
            it[Keys.REMINDER_ENABLED] = value.reminderEnabled
            it[Keys.REMINDER_HOUR] = value.reminderHour
            it[Keys.REMINDER_MINUTE] = value.reminderMinute
            it[Keys.HIDE_WIDGET_NAME] = value.hideWidgetName || it[Keys.HIDE_WIDGET_NAME] == true
            if (value.lastBackfillEpochDay == null) it.remove(Keys.LAST_BACKFILL_EPOCH_DAY)
            else it[Keys.LAST_BACKFILL_EPOCH_DAY] = value.lastBackfillEpochDay
            if (value.snoozeDate == null) it.remove(Keys.SNOOZE_DATE)
            else it[Keys.SNOOZE_DATE] = value.snoozeDate
            it[Keys.SNOOZE_COUNT_TODAY] = value.snoozeCountToday
        }
    }

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val HIDE_WIDGET_NAME = booleanPreferencesKey("hide_widget_name")
        val LAST_BACKFILL_EPOCH_DAY = longPreferencesKey("last_backfill_epoch_day")
        val SNOOZE_DATE = longPreferencesKey("snooze_date")
        val SNOOZE_COUNT_TODAY = intPreferencesKey("snooze_count_today")
        val ANALYTICS_CONSENT = booleanPreferencesKey("analytics_consent")
    }

    private companion object {
        // The ordinary DataStore directory is included in Android device transfers.
        // Consent must start undecided on a new installation, even after migration.
        private var deviceDataStore: DataStore<Preferences>? = null

        @Synchronized
        fun devicePreferences(context: Context): DataStore<Preferences> =
            deviceDataStore ?: PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { context.noBackupFilesDir.resolve("device_settings.preferences_pb") },
            ).also { deviceDataStore = it }
    }
}
