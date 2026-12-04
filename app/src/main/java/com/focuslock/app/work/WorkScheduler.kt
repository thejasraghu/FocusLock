package com.focuslock.app.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.focuslock.app.domain.TimeUtils
import java.util.concurrent.TimeUnit

/**
 * WorkManager jobs. None of them are needed for correct blocking (the engine computes everything
 * on demand); they keep stored history fresh and deliver the "limits reset" / "focus ended" notices.
 */
object WorkScheduler {
    private const val SYNC = "focuslock_usage_sync"
    private const val MIDNIGHT = "focuslock_midnight_reset"
    private const val FOCUS_END = "focuslock_focus_end"

    /** Safe to call often (app start, boot): keeps existing schedules. */
    fun ensureScheduled(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            SYNC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UsageSyncWorker>(15, TimeUnit.MINUTES).build(),
        )
        scheduleMidnight(context, ExistingWorkPolicy.KEEP)
    }

    /** Re-computes the delay to the next local midnight (use REPLACE after time/time-zone changes). */
    fun scheduleMidnight(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val now = System.currentTimeMillis()
        val delay = TimeUtils.nextMidnightMillis(now) - now + 5_000L
        val request = OneTimeWorkRequestBuilder<MidnightResetWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(MIDNIGHT, policy, request)
    }

    fun scheduleFocusEnd(context: Context, endsAt: Long) {
        val delay = (endsAt - System.currentTimeMillis()).coerceAtLeast(0L) + 1_000L
        val request = OneTimeWorkRequestBuilder<FocusEndWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(FOCUS_END, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelFocusEnd(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(FOCUS_END)
    }

    internal fun scheduleNextMidnightFromWorker(context: Context) {
        // APPEND_OR_REPLACE chains after the running job instead of cancelling it.
        scheduleMidnight(context, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }
}
