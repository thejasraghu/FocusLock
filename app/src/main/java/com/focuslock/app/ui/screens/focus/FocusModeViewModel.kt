package com.focuslock.app.ui.screens.focus

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.data.db.SettingsEntity
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.notifications.NotificationHelper
import com.focuslock.app.permissions.PermissionChecker
import com.focuslock.app.system.SystemPackages
import com.focuslock.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FocusDraft(
    val durationMinutes: Int = 60,
    val allowed: Set<String> = emptySet(),
    val allowOverride: Boolean = false,
    val query: String = "",
)

@HiltViewModel
class FocusModeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val appRepository: AppRepository,
    private val notifications: NotificationHelper,
    private val permissionChecker: PermissionChecker,
    systemPackages: SystemPackages,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val settings: StateFlow<SettingsEntity?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _draft = MutableStateFlow(FocusDraft())
    val draft: StateFlow<FocusDraft> = _draft.asStateFlow()

    /** Apps the user can choose to keep available (essential apps are always available anyway). */
    val apps: StateFlow<List<AppEntity>> = combine(appRepository.installedApps, _draft) { list, d ->
        val essentials = systemPackages.alwaysAllowed()
        val q = d.query.trim()
        list.filter { it.packageName !in essentials }
            .filter { q.isEmpty() || it.appName.contains(q, ignoreCase = true) }
            .sortedWith(compareByDescending<AppEntity> { it.packageName in d.allowed }.thenBy { it.appName.lowercase() })
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            runCatching { appRepository.syncInstalledApps() }
            val allowed = appRepository.getAll().filter { it.allowedInFocus }.map { it.packageName }.toSet()
            val current = settingsRepository.get()
            _draft.update { it.copy(allowed = allowed, allowOverride = current.strictAllowOverride) }
        }
    }

    fun accessibilityEnabled(): Boolean = permissionChecker.isAccessibilityEnabled()

    fun setDuration(minutes: Int) = _draft.update { it.copy(durationMinutes = minutes.coerceIn(5, 24 * 60)) }
    fun setQuery(q: String) = _draft.update { it.copy(query = q) }
    fun setAllowOverride(value: Boolean) = _draft.update { it.copy(allowOverride = value) }
    fun toggleAllowed(pkg: String) = _draft.update {
        it.copy(allowed = if (pkg in it.allowed) it.allowed - pkg else it.allowed + pkg)
    }

    fun activate() {
        val d = _draft.value
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val endsAt = now + d.durationMinutes * 60_000L
            appRepository.setFocusAllowed(d.allowed)
            settingsRepository.update {
                it.copy(
                    strictModeEnabled = true,
                    strictModeStartedAt = now,
                    strictModeEndsAt = endsAt,
                    strictAllowOverride = d.allowOverride,
                )
            }
            WorkScheduler.scheduleFocusEnd(context, endsAt)
            notifications.focusActivated(endsAt)
        }
    }

    /** Only reachable after PIN verification in the UI. */
    fun endEarly() {
        viewModelScope.launch {
            settingsRepository.update { it.copy(strictModeEnabled = false, strictModeEndsAt = 0L) }
            WorkScheduler.cancelFocusEnd(context)
            notifications.focusEnded(early = true)
        }
    }
}
