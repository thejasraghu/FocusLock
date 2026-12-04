package com.focuslock.app.ui.screens.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.db.BlockEventDao
import com.focuslock.app.data.db.UnlockHistoryDao
import com.focuslock.app.data.db.UnlockHistoryEntity
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.UsageRepository
import com.focuslock.app.domain.DayTotal
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.permissions.PermissionChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

enum class StatsRange(val label: String, val days: Int) {
    DAY("Day", 1),
    WEEK("Week", 7),
    MONTH("Month", 30),
}

data class AppTotal(
    val packageName: String,
    val label: String,
    val totalMs: Long,
    val limitMinutes: Int?,
)

data class StatsState(
    val range: StatsRange = StatsRange.WEEK,
    val loading: Boolean = true,
    val hasUsageAccess: Boolean = true,
    val totalMs: Long = 0L,
    val previousTotalMs: Long = 0L,
    val averageMs: Long = 0L,
    val days: List<DayTotal> = emptyList(),
    val topApps: List<AppTotal> = emptyList(),
    val overrides: Int = 0,
    val blockAttempts: Int = 0,
    val timeSaved7d: Long = 0L,
    val timeSaved30d: Long = 0L,
    /** For the Day view: yesterday's top-app totals to compare against. */
    val yesterdayByApp: Map<String, Long> = emptyMap(),
    /** Package name → app label, for history rows. */
    val labels: Map<String, String> = emptyMap(),
)

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val usageRepository: UsageRepository,
    private val appRepository: AppRepository,
    private val unlockDao: UnlockHistoryDao,
    private val blockEventDao: BlockEventDao,
    private val permissionChecker: PermissionChecker,
) : ViewModel() {

    private val _state = MutableStateFlow(StatsState())
    val state: StateFlow<StatsState> = _state.asStateFlow()

    private val _appHistory = MutableStateFlow<Map<String, List<DayTotal>>>(emptyMap())
    val appHistory: StateFlow<Map<String, List<DayTotal>>> = _appHistory.asStateFlow()

    val recentOverrides: StateFlow<List<UnlockHistoryEntity>> = unlockDao.observeRecent(15)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var loadJob: Job? = null

    init {
        load(StatsRange.WEEK)
    }

    fun load(range: StatsRange = _state.value.range) {
        _state.update { it.copy(range = range, loading = true) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = compute(range)
        }
    }

    fun loadAppHistory(packageName: String) {
        if (_appHistory.value.containsKey(packageName)) return
        viewModelScope.launch {
            val history = usageRepository.history(packageName, days = 14)
            _appHistory.update { it + (packageName to history) }
        }
    }

    private suspend fun compute(range: StatsRange): StatsState = withContext(Dispatchers.IO) {
        val hasAccess = permissionChecker.hasUsageAccess()
        if (hasAccess) {
            runCatching {
                usageRepository.backfillIfNeeded()
                usageRepository.snapshotTodayAndYesterday()
            }
        }
        val today = TimeUtils.today()
        val from = today.minusDays((range.days - 1).toLong())
        val prevTo = from.minusDays(1)
        val prevFrom = prevTo.minusDays((range.days - 1).toLong())

        val rows = usageRepository.range(from, today)
        val prevRows = usageRepository.range(prevFrom, prevTo)
        val allApps = appRepository.getAll()
        val labels = allApps.associate { it.packageName to it.appName }
        val limits = allApps.filter { it.isSelected }.associate { it.packageName to it.dailyLimitMinutes }

        val byDay = rows.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { it.totalUsageSeconds } * TimeUtils.SECOND_MS }
        val days = (0 until range.days).map { i ->
            val date: LocalDate = from.plusDays(i.toLong())
            DayTotal(date, byDay[TimeUtils.key(date)] ?: 0L)
        }
        val total = days.sumOf { it.totalMs }
        val previousTotal = prevRows.sumOf { it.totalUsageSeconds } * TimeUtils.SECOND_MS
        val daysWithData = days.count { it.totalMs > 0L }.coerceAtLeast(1)

        val topApps = rows.groupBy { it.packageName }
            .map { (pkg, list) ->
                AppTotal(
                    packageName = pkg,
                    label = labels[pkg] ?: appRepository.labelFor(pkg),
                    totalMs = list.sumOf { it.totalUsageSeconds } * TimeUtils.SECOND_MS,
                    limitMinutes = limits[pkg],
                )
            }
            // Hidden system components have no visible label; they still count toward total screen time.
            .filter { it.label != it.packageName }
            .sortedByDescending { it.totalMs }
            .take(10)

        val yesterdayByApp = if (range == StatsRange.DAY) {
            prevRows.associate { it.packageName to it.totalUsageSeconds * TimeUtils.SECOND_MS }
        } else {
            emptyMap()
        }

        val fromMs = TimeUtils.startOfDayMillis(from)
        val toMs = TimeUtils.nextMidnightMillis()
        val selected = allApps.filter { it.isSelected }

        StatsState(
            range = range,
            loading = false,
            hasUsageAccess = hasAccess,
            totalMs = total,
            previousTotalMs = previousTotal,
            averageMs = total / daysWithData,
            days = days,
            topApps = topApps,
            overrides = unlockDao.countBetween(fromMs, toMs),
            blockAttempts = blockEventDao.countBetween(fromMs, toMs),
            timeSaved7d = usageRepository.estimatedTimeSaved(selected, 7),
            timeSaved30d = usageRepository.estimatedTimeSaved(selected, 30),
            yesterdayByApp = yesterdayByApp,
            labels = labels,
        )
    }
}
