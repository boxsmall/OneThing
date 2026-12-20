package com.boxsmall.onething.ui

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class Version130Test {
    @Test fun homeRefreshesAtNoonAndMidnight() {
        assertEquals(1L, untilNextHomeRefresh(ZonedDateTime.parse("2026-12-19T11:59:59.999+08:00")))
        assertEquals(43_200_000L, untilNextHomeRefresh(ZonedDateTime.parse("2026-12-19T12:00+08:00")))
        assertEquals(1L, untilNextHomeRefresh(ZonedDateTime.parse("2026-12-19T23:59:59.999+08:00")))
    }

    @Test fun daylightSavingDoesNotShiftNoonCutoff() {
        assertEquals(39_600_000L, untilNextHomeRefresh(ZonedDateTime.parse(
            "2026-03-08T00:00:00-05:00[America/New_York]",
        )))
    }

    @Test fun endGoalReportsBandsOnly() {
        assertEquals(
            listOf("0", "1", "2-6", "2-6", "7-29", "7-29", "30+", "30+"),
            listOf(0L, 1L, 2L, 6L, 7L, 29L, 30L, 12_000L).map(::countBand),
        )
    }
}
