package com.focuslock.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * All day boundaries are computed from the *local calendar day* in the device's current time zone,
 * using java.time so daylight-saving transitions (23h / 25h days) and time-zone changes are correct.
 */
object TimeUtils {
    const val SECOND_MS = 1_000L
    const val MINUTE_MS = 60 * SECOND_MS
    const val HOUR_MS = 60 * MINUTE_MS

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun dateOf(epochMs: Long, zone: ZoneId = zone()): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()

    fun today(now: Long = System.currentTimeMillis(), zone: ZoneId = zone()): LocalDate = dateOf(now, zone)

    fun startOfDayMillis(date: LocalDate, zone: ZoneId = zone()): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfTodayMillis(now: Long = System.currentTimeMillis(), zone: ZoneId = zone()): Long =
        startOfDayMillis(dateOf(now, zone), zone)

    fun nextMidnightMillis(now: Long = System.currentTimeMillis(), zone: ZoneId = zone()): Long =
        startOfDayMillis(dateOf(now, zone).plusDays(1), zone)

    /** ISO yyyy-MM-dd, which also sorts correctly as text in SQLite. */
    fun key(date: LocalDate): String = date.toString()

    fun todayKey(now: Long = System.currentTimeMillis()): String = key(today(now))

    /** "1h 05m"-style compact duration. */
    fun formatDuration(ms: Long): String {
        val safe = if (ms < 0) 0L else ms
        if (safe in 1L until MINUTE_MS) return "<1m"
        val totalMinutes = safe / MINUTE_MS
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatMinutes(minutes: Int): String = formatDuration(minutes * MINUTE_MS)

    /** HH:MM:SS countdown. */
    fun formatCountdown(ms: Long): String {
        val totalSeconds = (if (ms < 0) 0L else ms) / SECOND_MS
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatClock(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(zone()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

    fun formatDateTime(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(zone()).format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault()))

    fun formatDayShort(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))

    fun formatDayLong(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))

    /** Rounds up so "61 seconds left" reads as "2 minutes". */
    fun ceilMinutes(ms: Long): Int = ((ms + MINUTE_MS - 1) / MINUTE_MS).toInt().coerceAtLeast(1)
}
