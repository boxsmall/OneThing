package com.boxsmall.onething.data

import com.boxsmall.onething.backup.BackupData
import com.boxsmall.onething.data.local.CompletionEntity
import com.boxsmall.onething.data.local.GoalEntity
import com.boxsmall.onething.data.local.RestoreState
import com.boxsmall.onething.data.settings.AppSettings
import java.io.StringWriter
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupDataTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val day = today.toEpochDay()
    private val goal = GoalEntity(1, "读书", day - 10, iconKey = "read")
    private val record = CompletionEntity(2, 1, day - 1, 12345, "BACKFILL")
    private val valid = BackupData(listOf(goal), listOf(record), AppSettings())

    @Test fun validHistoryAndSameDayReplacementAreSupported() {
        val ended = goal.copy(id = 3, activeSlot = null, endEpochDay = day - 1)
        valid.copy(
            goals = listOf(ended, goal.copy(startEpochDay = day - 1)),
            completions = listOf(record, record.copy(id = 4, goalId = 3, source = "WIDGET")),
        ).validate()
        valid.copy(goals = emptyList(), completions = emptyList()).validate()
    }

    @Test fun rejectsInvalidIdsDuplicateActiveSlotsOrDaysOrOrphans() {
        fun invalid(data: BackupData) = assertThrows(IllegalArgumentException::class.java) { data.validate() }
        invalid(valid.copy(goals = listOf(goal, goal.copy(id = 2))))
        invalid(valid.copy(goals = listOf(goal, goal.copy(activeSlot = null, endEpochDay = day))))
        invalid(valid.copy(goals = listOf(goal.copy(activeSlot = null))))
        invalid(valid.copy(goals = listOf(goal.copy(iconKey = "bad-key"))))
        invalid(valid.copy(goals = listOf(goal.copy(startEpochDay = Long.MIN_VALUE))))
        invalid(valid.copy(completions = listOf(record, record.copy(id = 3))))
        invalid(valid.copy(completions = listOf(record, record.copy(dateEpochDay = day - 8))))
        invalid(valid.copy(completions = listOf(record.copy(id = 0))))
        invalid(valid.copy(completions = listOf(record.copy(goalId = 2))))
        invalid(valid.copy(completions = listOf(record.copy(source = "UNKNOWN"))))
        invalid(valid.copy(completions = listOf(record.copy(dateEpochDay = day - 11))))
        invalid(valid.copy(completions = listOf(record, record.copy(id = 3, dateEpochDay = day - 7))))
        invalid(valid.copy(settings = AppSettings(reminderHour = 24)))
        invalid(valid.copy(settings = AppSettings(reminderMinute = -1)))
    }

    @Test fun backupContainsRegularSettingsOnlyAndQuotaIsDerivedFromRecords() {
        val data = valid.copy(settings = AppSettings(
            analyticsConsent = true,
            snoozeDate = day,
            snoozeCountToday = 2,
            reminderMinute = 17,
            hideWidgetName = true,
        )).portable()
        assertNull(data.settings.analyticsConsent)
        assertNull(data.settings.snoozeDate)
        assertEquals(0, data.settings.snoozeCountToday)
        assertEquals(day, data.settings.lastBackfillEpochDay)
        assertEquals(17, data.settings.reminderMinute)
        assertTrue(data.settings.hideWidgetName)
        assertEquals(valid.goals, data.goals)
        assertEquals(valid.completions, data.completions)
    }

    @Test fun pendingSettingsCannotLowerPrivacyAndExcludeDeviceState() {
        for (localHidden in listOf(false, true)) {
            for (incomingHidden in listOf(false, true)) {
                val local = AppSettings(hideWidgetName = localHidden)
                val incoming = AppSettings(
                    reminderHour = 7, hideWidgetName = incomingHidden,
                    analyticsConsent = true, snoozeDate = day, snoozeCountToday = 2,
                )
                val state = RestoreState.pending(1, incoming, local)
                assertTrue(state.settingsPending)
                assertEquals(1, state.snapshotSlot)
                assertEquals(
                    AppSettings(reminderHour = 7, hideWidgetName = localHidden || incomingHidden),
                    state.settings(),
                )
            }
        }
    }

    @Test fun csvIncludesMissedDatesEscapesQuotesAndNeutralizesSpreadsheetFormulas() {
        val data = valid.copy(goals = listOf(goal.copy(startEpochDay = day - 1, name = "=1,\"a\"")))
        val output = StringWriter()
        data.writeCsv(output, today)
        assertEquals(
            "\uFEFF日期,目标,是否完成\r\n" +
                "2026-12-18,\"'=1,\"\"a\"\"\",是\r\n" +
                "2026-12-19,\"'=1,\"\"a\"\"\",否\r\n",
            output.toString(),
        )
    }
}
