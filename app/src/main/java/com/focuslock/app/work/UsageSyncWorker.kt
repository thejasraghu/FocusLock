package com.focuslock.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.focuslock.app.data.db.BlockEventDao
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.UsageRepository
import com.focuslock.app.permissions.PermissionChecker
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Every ~15 minutes: mirror app list, persist today's/yesterday's totals, refresh blocked flags. */
@HiltWorker
class UsageSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val usageRepository: UsageRepository,
    private val appRepository: AppRepository,
    private val permissionChecker: PermissionChecker,
    private val blockEventDao: BlockEventDao,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        runCatching { appRepository.syncInstalledApps() }
        if (!permissionChecker.hasUsageAccess()) return Result.success()
        return try {
            usageRepository.backfillIfNeeded()
            usageRepository.snapshotTodayAndYesterday()
            appRepository.refreshBlockedFlags(usageRepository.todayUsage())
            usageRepository.prune()
            blockEventDao.deleteBefore(System.currentTimeMillis() - KEEP_BLOCK_EVENTS_MS)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private companion object {
        const val KEEP_BLOCK_EVENTS_MS = 400L * 24 * 60 * 60 * 1000
    }
}
