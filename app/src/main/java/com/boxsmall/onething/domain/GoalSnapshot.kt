package com.boxsmall.onething.domain

import java.time.LocalDate
import java.time.LocalTime

data class GoalSnapshot(
    val id: Long,
    val name: String,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val completionDates: Set<LocalDate>,
    val iconKey: String = "other",
    val backfillDates: Set<LocalDate> = emptySet(),
) {
    val isActive: Boolean get() = endDate == null

    fun canBackfillYesterday(today: LocalDate, time: LocalTime): Boolean {
        if (!isActive || !time.isBefore(LocalTime.NOON)) return false
        val yesterday = today.minusDays(1)
        return !yesterday.isBefore(startDate) &&
            yesterday !in completionDates &&
            backfillDates.none { it.isAfter(yesterday.minusDays(7)) }
    }
}
