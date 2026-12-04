package com.focuslock.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.security.AuthSession
import com.focuslock.app.security.PinManager
import com.focuslock.app.security.PinVerifier
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Decides when the PIN is required to change restrictions:
 * always while Focus Mode is active, otherwise when "Require PIN to change limits" is on.
 */
@HiltViewModel
class SecurityGateViewModel @Inject constructor(
    pinManager: PinManager,
    val authSession: AuthSession,
    prefs: UserPreferencesRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    val verifier: PinVerifier = pinManager

    /** null while loading. */
    val gateRequired: StateFlow<Boolean?> = combine(prefs.prefs, settingsRepository.settings) { p, s ->
        s.pinHash != null && (p.requirePinForChanges || SettingsRepository.isFocusActive(s))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

/**
 * Shows [content] only after the PIN was entered (or a recent PIN entry is still valid).
 * [alwaysRequire] forces a fresh PIN entry (used for changing the PIN).
 */
@Composable
fun PinGate(
    title: String,
    subtitle: String,
    onCancel: () -> Unit,
    alwaysRequire: Boolean = false,
    content: @Composable () -> Unit,
) {
    val gate: SecurityGateViewModel = hiltViewModel()
    val required by gate.gateRequired.collectAsStateWithLifecycle()
    var unlocked by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(required, alwaysRequire) {
        if (unlocked == null) {
            if (alwaysRequire) {
                unlocked = false
            } else if (required != null) {
                unlocked = required == false || gate.authSession.isValid()
            }
        }
    }

    when (unlocked) {
        null -> CenteredLoading()
        true -> content()
        false -> Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            PinVerificationContent(
                verifier = gate.verifier,
                title = title,
                subtitle = subtitle,
                onVerified = {
                    gate.authSession.grant()
                    unlocked = true
                },
                onCancel = onCancel,
            )
        }
    }
}

/** One-off PIN prompt for a single protected action (e.g. ending Focus Mode early). */
@Composable
fun PinDialog(
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    val gate: SecurityGateViewModel = hiltViewModel()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 24.dp),
        ) {
            Box(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
            ) {
                PinVerificationContent(
                    verifier = gate.verifier,
                    title = title,
                    subtitle = subtitle,
                    onVerified = {
                        gate.authSession.grant()
                        onVerified()
                    },
                    onCancel = onDismiss,
                )
            }
        }
    }
}
