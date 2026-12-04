package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.focuslock.app.block.BlockActivity
import com.focuslock.app.data.db.BlockEventDao
import com.focuslock.app.data.db.BlockEventEntity
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.UsageRepository
import com.focuslock.app.domain.BlockReason
import com.focuslock.app.domain.Evaluation
import com.focuslock.app.domain.RestrictionEngine
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.notifications.NotificationHelper
import com.focuslock.app.system.SystemPackages
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

/**
 * The enforcement engine.
 *
 * 1. Listens only for TYPE_WINDOW_STATE_CHANGED to learn which app is in front (no screen content).
 * 2. While a limited app is in front, it re-checks usage on a smart schedule: exactly when the limit
 *    will run out, at the 5- and 1-minute warnings, when an override expires, and at least every
 *    60 seconds (between full recomputations from UsageStatsManager it extrapolates elapsed time).
 * 3. When an app is restricted it shows the full-screen [BlockActivity] on top of it.
 *
 * An enabled AccessibilityService is kept alive and bound by the system, so no foreground service
 * or wake locks are needed; nothing runs while no limited app is open.
 */
@AndroidEntryPoint
class FocusAccessibilityService : AccessibilityService() {

    @Inject lateinit var engine: RestrictionEngine
    @Inject lateinit var usageRepository: UsageRepository
    @Inject lateinit var appRepository: AppRepository
    @Inject lateinit var systemPackages: SystemPackages
    @Inject lateinit var notifications: NotificationHelper
    @Inject lateinit var prefs: UserPreferencesRepository
    @Inject lateinit var blockEventDao: BlockEventDao

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var foregroundPackage: String? = null
    private var lastBlockPackage: String? = null
    private var lastBlockAt = 0L
    private val activityCache = HashMap<String, Boolean>()
    private var receiverRegistered = false

    private val powerManager: PowerManager by lazy { getSystemService(PowerManager::class.java) }

    /** Screen on / unlock / clock or time-zone changes: re-evaluate the app in front immediately. */
    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pkg = foregroundPackage ?: return
            if (pkg != packageName) restartMonitor(pkg)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected.value = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(this, systemReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        if (pkg == packageName) {
            // FocusLock itself (dashboard or block screen) is in front: nothing to enforce.
            foregroundPackage = pkg
            monitorJob?.cancel()
            return
        }
        if (systemPackages.isWindowNoise(pkg)) return // keyboard, status bar, system dialogs
        val cls = event.className?.toString()
        if (cls != null && !isActivity(pkg, cls)) return // a popup/toast, not a real app switch
        if (pkg == foregroundPackage && monitorJob?.isActive == true) return

        foregroundPackage = pkg
        restartMonitor(pkg)
    }

    override fun onInterrupt() {
        monitorJob?.cancel()
    }

    override fun onDestroy() {
        connected.value = false
        if (receiverRegistered) {
            runCatching { unregisterReceiver(systemReceiver) }
            receiverRegistered = false
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun restartMonitor(pkg: String) {
        monitorJob?.cancel()
        monitorJob = scope.launch { monitor(pkg) }
    }

    private suspend fun monitor(pkg: String) {
        val alwaysAllowed = withContext(Dispatchers.IO) { systemPackages.alwaysAllowed() }
        if (pkg in alwaysAllowed) return

        var baseUsed = 0L
        var baseAt = 0L
        var baseDay: LocalDate? = null
        var wasOverridden = false

        while (currentCoroutineContext().isActive && foregroundPackage == pkg) {
            val now = System.currentTimeMillis()
            if (!powerManager.isInteractive) {
                // Screen off: no usage accrues. SCREEN_ON broadcast restarts the loop immediately.
                delay(IDLE_TICK_MS)
                continue
            }

            val tracked = engine.isTracked(pkg)
            val today = TimeUtils.today(now)
            var usedFresh = false
            val used: Long = if (tracked) {
                if (baseDay != today || now - baseAt >= RESYNC_MS) {
                    baseUsed = withContext(Dispatchers.IO) { usageRepository.todayUsageFor(pkg, now) }
                    baseAt = now
                    baseDay = today
                    usedFresh = true
                }
                baseUsed + (now - baseAt)
            } else {
                0L
            }

            var eval = engine.evaluate(pkg, usedMsOverride = used, now = now)
            if (eval.reason == BlockReason.DAILY_LIMIT && !usedFresh) {
                // Never block on an extrapolated number: confirm with the system's usage log first.
                baseUsed = withContext(Dispatchers.IO) { usageRepository.todayUsageFor(pkg, now) }
                baseAt = now
                baseDay = today
                eval = engine.evaluate(pkg, usedMsOverride = baseUsed, now = now)
            }

            if (eval.isBlocked) {
                block(eval, relock = wasOverridden)
                return
            }
            wasOverridden = eval.overrideUntil != null
            if (tracked) maybeWarn(eval)
            delay(nextDelay(eval, tracked))
        }
    }

    private fun nextDelay(eval: Evaluation, tracked: Boolean): Long {
        val candidates = ArrayList<Long>(5)
        candidates.add(if (tracked) RESYNC_MS else UNTRACKED_TICK_MS)
        eval.recheckInMs?.let { candidates.add(it + 500) }
        val remaining = eval.remainingMs
        if (remaining != null && eval.overrideUntil == null) {
            (remaining - 5 * TimeUtils.MINUTE_MS).takeIf { it > 0 }?.let { candidates.add(it + 250) }
            (remaining - TimeUtils.MINUTE_MS).takeIf { it > 0 }?.let { candidates.add(it + 250) }
        }
        return candidates.min().coerceIn(MIN_TICK_MS, UNTRACKED_TICK_MS)
    }

    private suspend fun maybeWarn(eval: Evaluation) {
        if (eval.overrideUntil != null) return
        val limit = eval.limitMs ?: return
        val remaining = eval.remainingMs ?: return
        if (remaining <= 0L) return
        val pkg = eval.packageName
        val day = TimeUtils.todayKey()
        val marker = when {
            remaining <= TimeUtils.MINUTE_MS && limit > TimeUtils.MINUTE_MS -> "$pkg|warn1"
            remaining <= 5 * TimeUtils.MINUTE_MS && limit > 5 * TimeUtils.MINUTE_MS -> "$pkg|warn5"
            else -> return
        }
        if (prefs.markOnce(day, marker)) {
            val label = withContext(Dispatchers.IO) { appRepository.labelFor(pkg) }
            notifications.timeRemaining(pkg, label, TimeUtils.ceilMinutes(remaining))
        }
    }

    private suspend fun block(eval: Evaluation, relock: Boolean) {
        val reason = eval.reason ?: return
        val pkg = eval.packageName
        val now = System.currentTimeMillis()

        // Always enforce, even if we just did: the user may have re-opened the app immediately.
        // The block screen opens directly on top of the app (its own task). We deliberately do NOT send a
        // GLOBAL_ACTION_HOME first: that triggers Android's ~5 s "app switch" protection and delays the block.
        BlockActivity.launch(this, pkg, reason)

        // Side effects (history, notifications) are de-duplicated for rapid re-opens.
        val duplicate = pkg == lastBlockPackage && now - lastBlockAt < DUPLICATE_WINDOW_MS
        lastBlockPackage = pkg
        lastBlockAt = now
        if (duplicate) return

        val label = withContext(Dispatchers.IO) {
            blockEventDao.insert(BlockEventEntity(packageName = pkg, timestamp = now, reason = reason.name))
            if (reason == BlockReason.DAILY_LIMIT) appRepository.setBlocked(pkg, true)
            appRepository.labelFor(pkg)
        }
        val day = TimeUtils.todayKey(now)
        if (reason == BlockReason.DAILY_LIMIT && prefs.markOnce(day, "$pkg|limit")) {
            notifications.limitReached(pkg, label, ((eval.limitMs ?: 0L) / TimeUtils.MINUTE_MS).toInt())
        }
        if (relock) {
            notifications.appLocked(pkg, label, relock = true)
        } else if (reason == BlockReason.DAILY_LIMIT && prefs.markOnce(day, "$pkg|locked")) {
            notifications.appLocked(pkg, label, relock = false)
        }
    }

    @Suppress("DEPRECATION")
    private fun isActivity(pkg: String, cls: String): Boolean = activityCache.getOrPut("$pkg/$cls") {
        try {
            val component = ComponentName(pkg, cls)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0L))
            } else {
                packageManager.getActivityInfo(component, 0)
            }
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    companion object {
        private const val RESYNC_MS = 60_000L
        private const val UNTRACKED_TICK_MS = 60_000L
        private const val IDLE_TICK_MS = 30_000L
        private const val MIN_TICK_MS = 1_000L
        private const val DUPLICATE_WINDOW_MS = 10_000L

        private val connected = MutableStateFlow(false)

        /** True while Android has the service bound (for in-app status display). */
        val isConnected: StateFlow<Boolean> = connected.asStateFlow()
    }
}
