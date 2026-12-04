package com.focuslock.app

import com.focuslock.app.domain.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class TimeUtilsTest {

    @Test
    fun dstSpringForwardDayIs23Hours() {
        val ny = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 3, 8)
        val length = TimeUtils.startOfDayMillis(day.plusDays(1), ny) - TimeUtils.startOfDayMillis(day, ny)
        assertEquals(23 * TimeUtils.HOUR_MS, length)
    }

    @Test
    fun dstFallBackDayIs25Hours() {
        val ny = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 11, 1)
        val length = TimeUtils.startOfDayMillis(day.plusDays(1), ny) - TimeUtils.startOfDayMillis(day, ny)
        assertEquals(25 * TimeUtils.HOUR_MS, length)
    }

    @Test
    fun nextMidnightIsLocal() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 12, 3, 23, 59, 0, 0, kolkata).toInstant().toEpochMilli()
        val expected = ZonedDateTime.of(2026, 12, 4, 0, 0, 0, 0, kolkata).toInstant().toEpochMilli()
        assertEquals(expected, TimeUtils.nextMidnightMillis(now, kolkata))
        assertEquals(LocalDate.of(2026, 12, 3), TimeUtils.today(now, kolkata))
    }

    @Test
    fun formatting() {
        assertEquals("0m", TimeUtils.formatDuration(0))
        assertEquals("<1m", TimeUtils.formatDuration(30_000))
        assertEquals("25m", TimeUtils.formatDuration(25 * TimeUtils.MINUTE_MS))
        assertEquals("1h", TimeUtils.formatDuration(60 * TimeUtils.MINUTE_MS))
        assertEquals("1h 30m", TimeUtils.formatDuration(90 * TimeUtils.MINUTE_MS))
        assertEquals("01:02:03", TimeUtils.formatCountdown((3600 + 120 + 3) * 1000L))
        assertEquals(2, TimeUtils.ceilMinutes(61_000))
        assertEquals(1, TimeUtils.ceilMinutes(1_000))
    }
}
