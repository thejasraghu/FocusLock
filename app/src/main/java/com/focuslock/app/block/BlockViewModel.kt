package com.focuslock.app.block

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.db.ThemeMode
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.domain.BlockReason
import com.focuslock.app.domain.OverrideStatus
import com.focuslock.app.domain.RestrictionEngine
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.security.PinManager
import com.focuslock.app.security.PinVerifier
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class BlockUiState(
    val loading: Boolean = true,
    val packageName: String = "",
    val appLabel: String = "",
    val reason: BlockReason = BlockReason.DAILY_LIMIT,
    val usedMs: Long = 0L,
    val limitMs: Long? = null,
    val resetAt: Long = 0L,
    val focusEndsAt: Long? = null,
    val override: OverrideStatus? = null,
    /** Set when the app is no longer restricted (e.g. override granted) — the screen should open it. */
    val releasedPackage: String? = null,
    val message: String? = null,
)

@HiltViewModel
class BlockViewModel @Inject constructor(
    private val engine: RestrictionEngine,
    private val appRepository: AppRepository,
    pinManager: PinManager,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val verifier: PinVerifier = pinManager

    private val _state = MutableStateFlow(BlockUiState())
    val state: StateFlow<BlockUiState> = _state.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { ThemeMode.from(it.theme) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun load(packageName: String, fallbackReason: BlockReason) {
        viewModelScope.launch {
            val eval = engine.evaluate(packageName)
            val label = withContext(Dispatchers.IO) { appRepository.labelFor(packageName) }
            if (!eval.isBlocked) {
                // Stale request (e.g. an override is active or the day rolled over): let the user in.
                _state.value = BlockUiState(loading = false, packageName = packageName, appLabel = label, releasedPackage = packageName)
                return@launch
            }
            val reason = eval.reason ?: fallbackReason
            _state.value = BlockUiState(
                loading = false,
                packageName = packageName,
                appLabel = label,
                reason = reason,
                usedMs = eval.usedMs,
                limitMs = eval.limitMs,
                resetAt = TimeUtils.nextMidnightMillis(),
                focusEndsAt = eval.focusEndsAt,
                override = engine.overrideStatus(reason),
            )
        }
    }

    /** Called after the PIN was verified successfully. */
    fun grantOverride() {
        val current = _state.value
        viewModelScope.launch {
            val granted = engine.grantOverride(current.packageName, current.reason)
            if (granted) {
                _state.update { it.copy(releasedPackage = current.packageName) }
            } else {
                _state.update {
                    it.copy(
                        message = "Override not available any more.",
                        override = engine.overrideStatus(current.reason),
                    )
                }
            }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }
}
