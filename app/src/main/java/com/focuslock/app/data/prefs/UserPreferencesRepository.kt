package com.focuslock.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

val Context.focusDataStore: DataStore<Preferences> by preferencesDataStore(name = "focuslock_prefs")

/** User-facing preferences (non-secret). Security state lives in Room's settings table. */
data class UserPrefs(
    /** True once first-run setup (permissions + PIN) has been completed. */
    val onboardingDone: Boolean = false,
    val overrideEnabled: Boolean = true,
    val overrideMinutes: Int = 10,
    val overrideRequireConfirm: Boolean = true,
    val maxOverridesPerDay: Int = 3,
    val requirePinForChanges: Boolean = true,
    val notifyWarnings: Boolean = true,
    val notifyLimitReached: Boolean = true,
    val notifyLocked: Boolean = true,
    val notifyReset: Boolean = true,
    val notifyFocus: Boolean = true,
) {
    companion object {
        val OVERRIDE_MINUTE_OPTIONS = listOf(5, 10, 15, 30)
        val MAX_OVERRIDE_OPTIONS = listOf(1, 2, 3, 5, 10)
    }
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val OVERRIDE_ENABLED = booleanPreferencesKey("override_enabled")
        val OVERRIDE_MINUTES = intPreferencesKey("override_minutes")
        val OVERRIDE_CONFIRM = booleanPreferencesKey("override_confirm")
        val MAX_OVERRIDES = intPreferencesKey("max_overrides_per_day")
        val REQUIRE_PIN_CHANGES = booleanPreferencesKey("require_pin_for_changes")
        val NOTIFY_WARNINGS = booleanPreferencesKey("notify_warnings")
        val NOTIFY_LIMIT = booleanPreferencesKey("notify_limit")
        val NOTIFY_LOCKED = booleanPreferencesKey("notify_locked")
        val NOTIFY_RESET = booleanPreferencesKey("notify_reset")
        val NOTIFY_FOCUS = booleanPreferencesKey("notify_focus")
        val FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until")
        val ONCE_MARKERS = stringSetPreferencesKey("once_markers")
        val LAST_RESET_DATE = stringPreferencesKey("last_reset_date")
        val BACKFILL_DONE = booleanPreferencesKey("usage_backfill_done")
    }

    private val data: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val prefs: Flow<UserPrefs> = data.map { it.toUserPrefs() }.distinctUntilChanged()

    suspend fun current(): UserPrefs = prefs.first()

    suspend fun update(transform: (UserPrefs) -> UserPrefs) {
        dataStore.edit { p ->
            val n = transform(p.toUserPrefs())
            p[Keys.ONBOARDING_DONE] = n.onboardingDone
            p[Keys.OVERRIDE_ENABLED] = n.overrideEnabled
            p[Keys.OVERRIDE_MINUTES] = n.overrideMinutes
            p[Keys.OVERRIDE_CONFIRM] = n.overrideRequireConfirm
            p[Keys.MAX_OVERRIDES] = n.maxOverridesPerDay
            p[Keys.REQUIRE_PIN_CHANGES] = n.requirePinForChanges
            p[Keys.NOTIFY_WARNINGS] = n.notifyWarnings
            p[Keys.NOTIFY_LIMIT] = n.notifyLimitReached
            p[Keys.NOTIFY_LOCKED] = n.notifyLocked
            p[Keys.NOTIFY_RESET] = n.notifyReset
            p[Keys.NOTIFY_FOCUS] = n.notifyFocus
        }
    }

    private fun Preferences.toUserPrefs(): UserPrefs {
        val d = UserPrefs()
        return UserPrefs(
            onboardingDone = this[Keys.ONBOARDING_DONE] ?: d.onboardingDone,
            overrideEnabled = this[Keys.OVERRIDE_ENABLED] ?: d.overrideEnabled,
            overrideMinutes = this[Keys.OVERRIDE_MINUTES] ?: d.overrideMinutes,
            overrideRequireConfirm = this[Keys.OVERRIDE_CONFIRM] ?: d.overrideRequireConfirm,
            maxOverridesPerDay = this[Keys.MAX_OVERRIDES] ?: d.maxOverridesPerDay,
            requirePinForChanges = this[Keys.REQUIRE_PIN_CHANGES] ?: d.requirePinForChanges,
            notifyWarnings = this[Keys.NOTIFY_WARNINGS] ?: d.notifyWarnings,
            notifyLimitReached = this[Keys.NOTIFY_LIMIT] ?: d.notifyLimitReached,
            notifyLocked = this[Keys.NOTIFY_LOCKED] ?: d.notifyLocked,
            notifyReset = this[Keys.NOTIFY_RESET] ?: d.notifyReset,
            notifyFocus = this[Keys.NOTIFY_FOCUS] ?: d.notifyFocus,
        )
    }

    // ---- PIN brute-force protection -------------------------------------------------------------

    suspend fun lockoutUntil(): Long = data.first()[Keys.LOCKOUT_UNTIL] ?: 0L

    /** Increments and returns the consecutive failed-attempt counter. */
    suspend fun registerFailure(): Int {
        var count = 0
        dataStore.edit { p ->
            count = (p[Keys.FAILED_ATTEMPTS] ?: 0) + 1
            p[Keys.FAILED_ATTEMPTS] = count
        }
        return count
    }

    suspend fun setLockoutUntil(until: Long) {
        dataStore.edit { it[Keys.LOCKOUT_UNTIL] = until }
    }

    suspend fun resetFailures() {
        dataStore.edit {
            it[Keys.FAILED_ATTEMPTS] = 0
            it[Keys.LOCKOUT_UNTIL] = 0L
        }
    }

    // ---- "only once per day" markers (warnings, lock notifications) -------------------------------

    /**
     * Records [marker] for [dayKey] and returns true only the first time. Markers from previous days
     * are pruned automatically, so this resets itself at midnight.
     */
    suspend fun markOnce(dayKey: String, marker: String): Boolean {
        val full = "$dayKey|$marker"
        var added = false
        dataStore.edit { p ->
            val kept = (p[Keys.ONCE_MARKERS] ?: emptySet()).filter { it.startsWith("$dayKey|") }.toMutableSet()
            added = kept.add(full)
            p[Keys.ONCE_MARKERS] = kept
        }
        return added
    }

    suspend fun clearOnceMarkers() {
        dataStore.edit { it[Keys.ONCE_MARKERS] = emptySet() }
    }

    // ---- daily reset bookkeeping -----------------------------------------------------------------

    suspend fun lastResetDate(): String? = data.first()[Keys.LAST_RESET_DATE]

    suspend fun setLastResetDate(dayKey: String) {
        dataStore.edit { it[Keys.LAST_RESET_DATE] = dayKey }
    }

    suspend fun isBackfillDone(): Boolean = data.first()[Keys.BACKFILL_DONE] ?: false

    suspend fun setBackfillDone() {
        dataStore.edit { it[Keys.BACKFILL_DONE] = true }
    }
}
