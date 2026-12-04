package com.focuslock.app.domain

import com.focuslock.app.data.db.AppDao
import com.focuslock.app.data.db.UnlockHistoryDao
import com.focuslock.app.data.db.UnlockHistoryEntity
import com.focuslock.app.data.db.UnlockType
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.data.repo.UsageRepository
import com.focuslock.app.system.SystemPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides whether an app may be used right now. Every decision is computed fresh from:
 * the app's limit, today's real foreground time, active PIN overrides and Focus Mode.
 * Nothing depends on a counter that a missed background job could leave stale, so reboots,
 * time-zone changes and delayed jobs can't cause wrong blocks.
 */
@Singleton
class RestrictionEngine @Inject constructor(
    private val appDao: AppDao,
    private val unlockDao: UnlockHistoryDao,
    private val settingsRepository: SettingsRepository,
    private val prefs: UserPreferencesRepository,
    private val usageRepository: UsageRepository,
    private val appRepository: AppRepository,
    private val systemPackages: SystemPackages,
) {

    suspend fun isTracked(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val app = appDao.get(packageName)
        app != null && app.isSelected && app.isInstalled
    }

    /**
     * @param usedMsOverride a pre-computed usage value (the accessibility service extrapolates between
     *        full recomputations); when null, usage is recomputed from the system log.
     */
    suspend fun evaluate(
        packageName: String,
        usedMsOverride: Long? = null,
        now: Long = System.currentTimeMillis(),
    ): Evaluation = withContext(Dispatchers.IO) {
        if (packageName in systemPackages.alwaysAllowed()) return@withContext Evaluation.allowed(packageName)

        val settings = settingsRepository.get()
        val userPrefs = prefs.current()
        val app = appDao.get(packageName)

        val focusActive = SettingsRepository.isFocusActive(settings, now)
        val focusBlocks = focusActive && app?.allowedInFocus != true && appRepository.isLaunchable(packageName)

        val limitMs: Long? = if (app != null && app.isSelected && app.isInstalled) {
            app.dailyLimitMinutes * TimeUtils.MINUTE_MS
        } else {
            null
        }
        val used = when {
            usedMsOverride != null -> usedMsOverride
            limitMs != null -> usageRepository.todayUsageFor(packageName, now)
            else -> 0L
        }
        val limitReached = limitMs != null && used >= limitMs

        val latestUnlock = unlockDao.latestFor(packageName)
        val overrideUntil = latestUnlock
            ?.let { it.unlockTimestamp + it.unlockDuration * TimeUtils.MINUTE_MS }
            ?.takeIf { it > now && userPrefs.overrideEnabled }
        val overrideActive = overrideUntil != null

        val reason = when {
            focusBlocks && !(overrideActive && settings.strictAllowOverride) -> BlockReason.FOCUS_MODE
            limitReached && !overrideActive -> BlockReason.DAILY_LIMIT
            else -> null
        }

        val candidates = ArrayList<Long>(4)
        if (overrideUntil != null) candidates.add(overrideUntil - now)
        if (limitMs != null && !limitReached) candidates.add(limitMs - used)
        if (focusActive) candidates.add(settings.strictModeEndsAt - now)
        candidates.add(TimeUtils.nextMidnightMillis(now) - now)

        Evaluation(
            packageName = packageName,
            reason = reason,
            usedMs = used,
            limitMs = limitMs,
            overrideUntil = overrideUntil,
            focusEndsAt = if (focusActive) settings.strictModeEndsAt else null,
            recheckInMs = candidates.filter { it > 0 }.minOrNull(),
        )
    }

    suspend fun overrideStatus(reason: BlockReason?): OverrideStatus = withContext(Dispatchers.IO) {
        val userPrefs = prefs.current()
        val settings = settingsRepository.get()
        val usedToday = unlockDao.countBetween(TimeUtils.startOfTodayMillis(), TimeUtils.nextMidnightMillis())
        OverrideStatus(
            enabled = userPrefs.overrideEnabled,
            usedToday = usedToday,
            maxPerDay = userPrefs.maxOverridesPerDay,
            minutes = userPrefs.overrideMinutes,
            requireConfirmation = userPrefs.overrideRequireConfirm,
            blockedByFocusPolicy = reason == BlockReason.FOCUS_MODE && !settings.strictAllowOverride,
        )
    }

    /** Records an authorised override. Callers must have verified the PIN first. */
    suspend fun grantOverride(packageName: String, reason: BlockReason): Boolean = withContext(Dispatchers.IO) {
        val status = overrideStatus(reason)
        if (!status.canOverride) return@withContext false
        unlockDao.insert(
            UnlockHistoryEntity(
                packageName = packageName,
                unlockTimestamp = System.currentTimeMillis(),
                unlockDuration = status.minutes.toLong(),
                unlockType = if (reason == BlockReason.FOCUS_MODE) UnlockType.FOCUS_OVERRIDE else UnlockType.LIMIT_OVERRIDE,
            ),
        )
        true
    }
}
