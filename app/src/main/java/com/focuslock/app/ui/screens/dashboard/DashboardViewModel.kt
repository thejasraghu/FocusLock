package com.focuslock.app.ui.screens.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.data.db.BlockEventDao
import com.focuslock.app.data.db.SettingsEntity
import com.focuslock.app.data.db.UnlockHistoryDao
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.data.repo.UsageRepository
import com.focuslock.app.domain.AppUsageRow
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.permissions.PermissionChecker
import com.focuslock.app.permissions.PermissionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class DashboardState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val screenTimeMs: Long = 0L,
    val yesterdayScreenTimeMs: Long = 0L,
    val controlledUsedMs: Long = 0L,
    val controlledLimitMs: Long = 0L,
    val remainingMs: Long = 0L,
    val blockedCount: Int = 0,
    val controlled: List<AppUsageRow> = emptyList(),
    val topApps: List<AppUsageRow> = emptyList(),
    val focusActive: Boolean = false,
    val focusEndsAt: Long = 0L,
    val overridesToday: Int = 0,
    val blockAttemptsToday: Int = 0,
    val permissions: PermissionState = PermissionState(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val usageRepository: UsageRepository,
    private val permissionChecker: PermissionChecker,
    private val unlockDao: UnlockHistoryDao,
    private val blockEventDao: BlockEventDao,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val refreshTrigger = MutableStateFlow(0)

    private val ticker: Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(REFRESH_MS)
        }
    }

    val state: StateFlow<DashboardState> = combine(
        appRepository.selectedApps,
        settingsRepository.settings,
        ticker,
        refreshTrigger,
    ) { apps, settings, _, _ -> apps to settings }
        .mapLatest { (apps, settings) -> build(apps, settings) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())

    fun refresh() {
        refreshTrigger.value = refreshTrigger.value + 1
    }

    private suspend fun build(apps: List<AppEntity>, settings: SettingsEntity): DashboardState {
        val now = System.currentTimeMillis()
        val permissions = permissionChecker.snapshot()
        val usage = usageRepository.todayUsage(now)
        val visibleUsage = usageRepository.withoutIgnored(usage)
        val today = TimeUtils.today(now)

        val controlled = apps.map { app ->
            AppUsageRow(
                packageName = app.packageName,
                label = app.appName,
                usedMs = usage[app.packageName] ?: 0L,
                limitMs = app.dailyLimitMinutes * TimeUtils.MINUTE_MS,
            )
        }.sortedByDescending { it.fraction }

        val limits = apps.associate { it.packageName to it.dailyLimitMinutes * TimeUtils.MINUTE_MS }
        val names = apps.associate { it.packageName to it.appName }
        val topApps = visibleUsage.entries
            .sortedByDescending { it.value }
            .asSequence()
            .map { (pkg, ms) -> AppUsageRow(pkg, names[pkg] ?: appRepository.labelFor(pkg), ms, limits[pkg]) }
            // Hidden system components have no visible label; they still count toward total screen time.
            .filter { it.label != it.packageName }
            .take(5)
            .toList()

        val yesterdayTotal = usageRepository.range(today.minusDays(1), today.minusDays(1))
            .sumOf { it.totalUsageSeconds } * TimeUtils.SECOND_MS

        if (usage.isNotEmpty()) appRepository.refreshBlockedFlags(usage)

        val startOfDay = TimeUtils.startOfTodayMillis(now)
        val endOfDay = TimeUtils.nextMidnightMillis(now)
        return DashboardState(
            loading = false,
            today = today,
            screenTimeMs = visibleUsage.values.sum(),
            yesterdayScreenTimeMs = yesterdayTotal,
            controlledUsedMs = controlled.sumOf { it.usedMs },
            controlledLimitMs = controlled.sumOf { it.limitMs ?: 0L },
            remainingMs = controlled.sumOf { it.remainingMs },
            blockedCount = controlled.count { it.isOverLimit },
            controlled = controlled,
            topApps = topApps,
            focusActive = SettingsRepository.isFocusActive(settings, now),
            focusEndsAt = settings.strictModeEndsAt,
            overridesToday = unlockDao.countBetween(startOfDay, endOfDay),
            blockAttemptsToday = blockEventDao.countBetween(startOfDay, endOfDay),
            permissions = permissions,
        )
    }

    private companion object {
        const val REFRESH_MS = 30_000L
    }
}
