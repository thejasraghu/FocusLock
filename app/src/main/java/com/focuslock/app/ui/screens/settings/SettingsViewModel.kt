package com.focuslock.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.BuildConfig
import com.focuslock.app.data.db.SettingsEntity
import com.focuslock.app.data.db.ThemeMode
import com.focuslock.app.data.prefs.UserPrefs
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.permissions.PermissionChecker
import com.focuslock.app.permissions.PermissionState
import com.focuslock.app.security.AuthSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val permissionChecker: PermissionChecker,
    private val authSession: AuthSession,
) : ViewModel() {

    val settings: StateFlow<SettingsEntity> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsEntity())

    val prefs: StateFlow<UserPrefs> = prefsRepository.prefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPrefs())

    private val _permissions = MutableStateFlow(permissionChecker.snapshot())
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    val versionName: String = BuildConfig.VERSION_NAME

    fun refreshPermissions() {
        _permissions.value = permissionChecker.snapshot()
    }

    /** Security-related settings always require a (recent) PIN entry. */
    fun needsPinForSecurity(): Boolean = settings.value.pinHash != null && !authSession.isValid()

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.update { it.copy(theme = mode.name) } }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(notificationEnabled = enabled) } }
    }

    fun updatePrefs(transform: (UserPrefs) -> UserPrefs) {
        viewModelScope.launch { prefsRepository.update(transform) }
    }
}
