package com.focuslock.app.ui.screens.pin

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.security.AuthSession
import com.focuslock.app.security.PinHasher
import com.focuslock.app.security.PinManager
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.InfoBanner
import com.focuslock.app.ui.components.PinEntry
import com.focuslock.app.ui.theme.BrandBlue
import com.focuslock.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CreatePinViewModel @Inject constructor(
    private val pinManager: PinManager,
    private val prefs: UserPreferencesRepository,
    private val authSession: AuthSession,
    private val appRepository: AppRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    fun save(pin: String, setup: Boolean) {
        if (_saving.value) return
        viewModelScope.launch {
            _saving.value = true
            pinManager.setPin(pin)
            authSession.grant()
            if (setup) {
                prefs.update { it.copy(onboardingDone = true) }
                WorkScheduler.ensureScheduled(context)
                runCatching { appRepository.syncInstalledApps() }
            }
            _saving.value = false
            _done.value = true
        }
    }
}

@Composable
fun CreatePinScreen(
    setup: Boolean,
    onDone: () -> Unit,
    onBack: (() -> Unit)?,
    viewModel: CreatePinViewModel = hiltViewModel(),
) {
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }
    var firstPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var clearSignal by remember { mutableIntStateOf(0) }

    LaunchedEffect(done) { if (done) onDone() }

    FocusScaffold(
        title = if (setup) "Create your PIN" else "Choose a new PIN",
        topLevel = false,
        onBack = onBack,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (setup) {
                Text(
                    "Step 3 of 3",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(12.dp))
            }
            PinEntry(
                title = if (!confirming) "Choose a 4–6 digit PIN" else "Confirm your PIN",
                subtitle = if (!confirming) "You'll need it to unlock blocked apps and to change your limits."
                else "Enter the same PIN again.",
                errorText = error,
                enabled = !saving,
                busy = saving,
                clearSignal = clearSignal,
                onSubmit = { pin ->
                    if (!confirming) {
                        when {
                            !PinHasher.isValidPin(pin) -> error = "Use 4 to 6 digits."
                            PinHasher.isWeak(pin) -> error = "Too easy to guess — avoid repeated or sequential digits."
                            else -> {
                                firstPin = pin
                                confirming = true
                                error = null
                            }
                        }
                        clearSignal++
                    } else if (pin == firstPin) {
                        error = null
                        viewModel.save(pin, setup)
                    } else {
                        error = "PINs didn't match. Start again."
                        confirming = false
                        firstPin = ""
                        clearSignal++
                    }
                },
            )
            Spacer(Modifier.height(24.dp))
            InfoBanner(
                icon = Icons.Rounded.Shield,
                title = "How your PIN is protected",
                body = "FocusLock never stores your PIN. It keeps a salted PBKDF2 hash, encrypted with a key that lives in the Android Keystore. " +
                    "After 5 wrong attempts you must wait before trying again. If you forget it, the only reset is clearing FocusLock's data, which also removes your limits.",
                color = BrandBlue,
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            )
        }
    }
}
