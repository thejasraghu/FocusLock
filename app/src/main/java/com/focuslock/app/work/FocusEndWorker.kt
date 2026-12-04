package com.focuslock.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.notifications.NotificationHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Clears Focus Mode when its session ends (enforcement already stops at the end time on its own). */
@HiltWorker
class FocusEndWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val settingsRepository: SettingsRepository,
    private val notifications: NotificationHelper,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = settingsRepository.get()
        val now = System.currentTimeMillis()
        if (settings.strictModeEnabled && settings.strictModeEndsAt <= now + 2_000L) {
            settingsRepository.update { it.copy(strictModeEnabled = false) }
            notifications.focusEnded(early = false)
        }
        return Result.success()
    }
}
