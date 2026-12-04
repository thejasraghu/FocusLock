package com.focuslock.app.ui.screens.limit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.data.db.UnlockHistoryDao
import com.focuslock.app.data.db.UnlockHistoryEntity
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.UsageRepository
import com.focuslock.app.domain.DayTotal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AppLimitState(
    val loading: Boolean = true,
    val packageName: String = "",
    val appName: String = "",
    val enabled: Boolean = true,
    val hours: Int = 0,
    val minutes: Int = AppEntity.DEFAULT_LIMIT_MINUTES,
    val allowedInFocus: Boolean = false,
    val usedTodayMs: Long = 0L,
    val history: List<DayTotal> = emptyList(),
    val saved: Boolean = false,
) {
    val totalMinutes: Int get() = hours * 60 + minutes
    val isValid: Boolean get() = !enabled || totalMinutes in 1..(24 * 60)
}

@HiltViewModel
class AppLimitViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val appRepository: AppRepository,
    private val usageRepository: UsageRepository,
    unlockDao: UnlockHistoryDao,
) : ViewModel() {

    val packageName: String = checkNotNull(savedStateHandle.get<String>("pkg")) { "Missing package argument" }

    private val _state = MutableStateFlow(AppLimitState(packageName = packageName))
    val state: StateFlow<AppLimitState> = _state.asStateFlow()

    val overrides: StateFlow<List<UnlockHistoryEntity>> = unlockDao.observeForPackage(packageName, 20)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val app = appRepository.get(packageName)
        val label = app?.appName ?: withContext(Dispatchers.IO) { appRepository.labelFor(packageName) }
        val used = withContext(Dispatchers.IO) { usageRepository.todayUsageFor(packageName) }
        val history = usageRepository.history(packageName, days = 7)
        val limit = app?.dailyLimitMinutes ?: AppEntity.DEFAULT_LIMIT_MINUTES
        _state.value = AppLimitState(
            loading = false,
            packageName = packageName,
            appName = label,
            // Opening this screen means "set a limit": start enabled even if the app isn't limited yet.
            enabled = true,
            hours = limit / 60,
            minutes = limit % 60,
            allowedInFocus = app?.allowedInFocus ?: false,
            usedTodayMs = used,
            history = history,
        )
    }

    fun setEnabled(value: Boolean) = _state.update { it.copy(enabled = value) }
    fun setAllowedInFocus(value: Boolean) = _state.update { it.copy(allowedInFocus = value) }
    fun setHours(value: Int) = _state.update { it.copy(hours = value.coerceIn(0, 23)) }
    fun setMinutes(value: Int) = _state.update { it.copy(minutes = value.coerceIn(0, 59)) }
    fun setPreset(totalMinutes: Int) = _state.update { it.copy(hours = totalMinutes / 60, minutes = totalMinutes % 60, enabled = true) }

    fun save() {
        val s = _state.value
        if (!s.isValid) return
        viewModelScope.launch {
            appRepository.saveLimit(
                packageName = packageName,
                minutes = if (s.totalMinutes > 0) s.totalMinutes else AppEntity.DEFAULT_LIMIT_MINUTES,
                selected = s.enabled,
                allowedInFocus = s.allowedInFocus,
            )
            _state.update { it.copy(saved = true) }
        }
    }
}
