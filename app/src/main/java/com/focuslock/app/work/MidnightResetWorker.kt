package com.focuslock.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.UsageRepository
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.notifications.NotificationHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Runs shortly after local midnight. Usage is always computed per local calendar day, so limits reset
 * by themselves even if this job is delayed by Doze; this job finalises yesterday's stored totals,
 * clears the "blocked" flags and tells the user.
 */
@HiltWorker
class MidnightResetWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val usageRepository: UsageRepository,
    private val appRepository: AppRepository,
    private val prefs: UserPreferencesRepository,
    private val notifications: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        try {
            val todayKey = TimeUtils.todayKey()
            val last = prefs.lastResetDate()
            if (last != todayKey) {
                runCatching { usageRepository.snapshotDay(TimeUtils.today().minusDays(1)) }
                appRepository.clearBlocked()
                prefs.setLastResetDate(todayKey)
                val hasLimits = appRepository.getSelected().isNotEmpty()
                if (last != null && hasLimits) notifications.dailyReset()
            }
        } finally {
            WorkScheduler.scheduleNextMidnightFromWorker(applicationContext)
        }
        return Result.success()
    }
}
