package com.focuslock.app.domain

/** A platform-independent copy of a UsageEvents.Event, so the calculation can be unit-tested on the JVM. */
data class RawEvent(
    val packageName: String,
    val className: String?,
    val type: Int,
    val timestamp: Long,
)

/**
 * Turns the raw UsageEvents stream into real foreground time per app.
 *
 * Why not UsageStatsManager.queryUsageStats(INTERVAL_DAILY)? Its daily buckets are aligned to UTC-ish
 * system boundaries, are merged lazily and can include partial days, so they drift from the user's
 * local midnight. Replaying resume/pause events gives exact per-day numbers in the local time zone.
 *
 * Rules:
 * - Only one app is "in front" at a time. A resume of another app closes the current session even if
 *   the pause event was lost.
 * - Within one app, sessions stay open until every resumed activity has paused (activity-to-activity
 *   transitions don't create gaps).
 * - Screen off, keyguard shown, shutdown and startup close any open session, so time with the screen
 *   off is never counted.
 * - Sessions are clipped to [windowStart, windowEnd], which handles apps that were open across midnight.
 */
object UsageCalculator {
    // Values of android.app.usage.UsageEvents.Event constants (stable public API values).
    const val ACTIVITY_RESUMED = 1      // MOVE_TO_FOREGROUND on API < 29
    const val ACTIVITY_PAUSED = 2       // MOVE_TO_BACKGROUND on API < 29
    const val SCREEN_NON_INTERACTIVE = 16
    const val KEYGUARD_SHOWN = 17
    const val DEVICE_SHUTDOWN = 26
    const val DEVICE_STARTUP = 27

    fun foregroundTime(events: List<RawEvent>, windowStart: Long, windowEnd: Long): Map<String, Long> {
        val totals = HashMap<String, Long>()
        if (windowEnd <= windowStart) return totals

        var currentPackage: String? = null
        var sessionStart = 0L
        val resumedClasses = HashSet<String>()

        fun close(at: Long) {
            val pkg = currentPackage ?: return
            val start = maxOf(sessionStart, windowStart)
            val end = minOf(at, windowEnd)
            if (end > start) totals[pkg] = (totals[pkg] ?: 0L) + (end - start)
            currentPackage = null
            resumedClasses.clear()
        }

        for (event in events) {
            if (event.timestamp > windowEnd) break
            val cls = event.className ?: ""
            when (event.type) {
                ACTIVITY_RESUMED -> {
                    if (currentPackage != event.packageName) {
                        close(event.timestamp)
                        currentPackage = event.packageName
                        sessionStart = event.timestamp
                    }
                    resumedClasses.add(cls)
                }
                ACTIVITY_PAUSED -> {
                    if (currentPackage == event.packageName) {
                        resumedClasses.remove(cls)
                        if (resumedClasses.isEmpty()) close(event.timestamp)
                    }
                }
                SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, DEVICE_SHUTDOWN, DEVICE_STARTUP -> close(event.timestamp)
            }
        }
        // Whatever is still in front was in use until the end of the window (now, or midnight for past days).
        close(windowEnd)
        return totals
    }
}
