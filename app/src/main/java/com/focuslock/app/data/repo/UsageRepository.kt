package com.focuslock.app.data.repo

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.data.db.UsageDao
import com.focuslock.app.data.db.UsageEntity
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.domain.DayTotal
import com.focuslock.app.domain.RawEvent
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.domain.UsageCalculator
import com.focuslock.app.permissions.PermissionChecker
import com.focuslock.app.system.SystemPackages
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Source of truth for "how long was each app in the foreground today".
 *
 * Live numbers are always recomputed from the system's UsageEvents log, which survives reboots and
 * is independent of whether FocusLock was running. Room keeps a per-day copy so weekly and monthly
 * reports still work after Android purges old events (typically after ~7–10 days).
 */
@Singleton
class UsageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val usageDao: UsageDao,
    private val systemPackages: SystemPackages,
    private val permissionChecker: PermissionChecker,
    private val prefs: UserPreferencesRepository,
) {
    private val usageStatsManager: UsageStatsManager by lazy {
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    }

    fun readEvents(start: Long, end: Long): List<RawEvent> {
        if (end <= start || !permissionChecker.hasUsageAccess()) return emptyList()
        val result = ArrayList<RawEvent>(4096)
        val events: UsageEvents = try {
            usageStatsManager.queryEvents(start, end)
        } catch (e: SecurityException) {
            null
        } ?: return result
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            if (!events.getNextEvent(event)) break
            val pkg = event.packageName ?: continue
            result.add(RawEvent(pkg, event.className, event.eventType, event.timeStamp))
        }
        result.sortBy { it.timestamp }
        return result
    }

    /** Foreground milliseconds per package for one local calendar day (up to [now] for today). */
    fun usageForDay(date: LocalDate, now: Long = System.currentTimeMillis()): Map<String, Long> {
        val zone = TimeUtils.zone()
        val start = TimeUtils.startOfDayMillis(date, zone)
        val end = minOf(TimeUtils.startOfDayMillis(date.plusDays(1), zone), now)
        if (end <= start) return emptyMap()
        val events = readEvents(start - LOOKBACK_MS, end)
        return UsageCalculator.foregroundTime(events, start, end)
    }

    fun todayUsage(now: Long = System.currentTimeMillis()): Map<String, Long> =
        usageForDay(TimeUtils.today(now), now)

    fun todayUsageFor(packageName: String, now: Long = System.currentTimeMillis()): Long =
        todayUsage(now)[packageName] ?: 0L

    /** Screen time across all apps, excluding the launcher, system UI, keyboards and FocusLock. */
    fun screenTotal(usage: Map<String, Long>): Long {
        val ignored = systemPackages.ignoredForTotals()
        return usage.entries.sumOf { (pkg, ms) -> if (pkg in ignored) 0L else ms }
    }

    fun withoutIgnored(usage: Map<String, Long>): Map<String, Long> {
        val ignored = systemPackages.ignoredForTotals()
        return usage.filterKeys { it !in ignored }
    }

    /**
     * Stores the day's per-app totals in Room. Never overwrites stored data with an empty result
     * (which would happen if Android has already purged that day's events).
     */
    suspend fun snapshotDay(date: LocalDate) = withContext(Dispatchers.IO) {
        val key = TimeUtils.key(date)
        val rows = withoutIgnored(usageForDay(date))
            .filterValues { it >= TimeUtils.SECOND_MS }
            .map { (pkg, ms) -> UsageEntity(packageName = pkg, date = key, totalUsageSeconds = ms / TimeUtils.SECOND_MS) }
        if (rows.isNotEmpty()) usageDao.replaceDate(key, rows)
    }

    suspend fun snapshotTodayAndYesterday() {
        val today = TimeUtils.today()
        snapshotDay(today.minusDays(1))
        snapshotDay(today)
    }

    /** First run: import the last days the system still remembers, so reports aren't empty on day one. */
    suspend fun backfillIfNeeded() = withContext(Dispatchers.IO) {
        if (prefs.isBackfillDone() || !permissionChecker.hasUsageAccess()) return@withContext
        val today = TimeUtils.today()
        for (i in 1..BACKFILL_DAYS) {
            val day = today.minusDays(i.toLong())
            if (usageDao.countForDate(TimeUtils.key(day)) == 0) snapshotDay(day)
        }
        prefs.setBackfillDone()
    }

    suspend fun range(from: LocalDate, to: LocalDate): List<UsageEntity> = withContext(Dispatchers.IO) {
        usageDao.between(TimeUtils.key(from), TimeUtils.key(to))
    }

    /** Daily totals of one app for the last [days] days, today computed live. */
    suspend fun history(packageName: String, days: Int): List<DayTotal> = withContext(Dispatchers.IO) {
        val today = TimeUtils.today()
        val from = today.minusDays((days - 1).toLong())
        val stored = usageDao.forPackageBetween(packageName, TimeUtils.key(from), TimeUtils.key(today.minusDays(1)))
            .associate { it.date to it.totalUsageSeconds * TimeUtils.SECOND_MS }
        val todayMs = todayUsageFor(packageName)
        (0 until days).map { i ->
            val d = from.plusDays(i.toLong())
            DayTotal(d, if (d == today) todayMs else stored[TimeUtils.key(d)] ?: 0L)
        }
    }

    /**
     * Estimated time saved = for every completed day since an app got its limit, how far below its
     * pre-limit daily average (the 7 days before the limit was set) the user stayed. Days for which
     * FocusLock has no data at all are skipped rather than counted as zero use.
     */
    suspend fun estimatedTimeSaved(apps: List<AppEntity>, days: Int): Long = withContext(Dispatchers.IO) {
        val today = TimeUtils.today()
        val lastFullDay = today.minusDays(1)
        val windowStart = today.minusDays(days.toLong())
        var saved = 0L
        for (app in apps) {
            val since = app.limitSinceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: continue
            val baseFrom = TimeUtils.key(since.minusDays(7))
            val baseTo = TimeUtils.key(since.minusDays(1))
            val baseDays = usageDao.datesWithData(baseFrom, baseTo).size
            if (baseDays == 0) continue
            val baseTotal = usageDao.forPackageBetween(app.packageName, baseFrom, baseTo)
                .sumOf { it.totalUsageSeconds } * TimeUtils.SECOND_MS
            val baseline = baseTotal / baseDays
            if (baseline <= 0L) continue

            val start: LocalDate = if (since.isAfter(windowStart)) since else windowStart
            if (start.isAfter(lastFullDay)) continue
            val from = TimeUtils.key(start)
            val to = TimeUtils.key(lastFullDay)
            val used = usageDao.forPackageBetween(app.packageName, from, to)
                .associate { it.date to it.totalUsageSeconds * TimeUtils.SECOND_MS }
            for (date in usageDao.datesWithData(from, to)) {
                saved += (baseline - (used[date] ?: 0L)).coerceAtLeast(0L)
            }
        }
        saved
    }

    suspend fun prune(keepDays: Long = 400) = withContext(Dispatchers.IO) {
        usageDao.deleteBefore(TimeUtils.key(TimeUtils.today().minusDays(keepDays)))
    }

    companion object {
        /** Look this far before midnight to catch apps that were already open when the day began. */
        const val LOOKBACK_MS = 3 * 60 * 60 * 1000L
        const val BACKFILL_DAYS = 9
    }
}
