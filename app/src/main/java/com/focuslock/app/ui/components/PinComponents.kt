@file:OptIn(ExperimentalMaterial3Api::class)

package com.focuslock.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.security.PinResult
import com.focuslock.app.security.PinVerifier
import com.focuslock.app.ui.theme.DangerRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_PIN = 6
private const val MIN_PIN = 4

/** Row of dots showing how many digits are entered. The PIN itself is never displayed. */
@Composable
fun PinDots(length: Int, isError: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics { contentDescription = "$length digits entered" },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(MAX_PIN) { index ->
            val filled = index < length
            val target = when {
                isError -> DangerRed
                filled -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val color by animateColorAsState(target, label = "pinDot")
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (filled || isError) color else MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, color.copy(alpha = 0.6f), CircleShape),
            )
        }
    }
}

@Composable
fun PinKeypad(
    enabled: Boolean,
    canSubmit: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
    Column(
        modifier = modifier.widthIn(max = 320.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { digit ->
                    DigitKey(digit, enabled, Modifier.weight(1f)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDigit(digit)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f).aspectRatio(1.6f), contentAlignment = Alignment.Center) {
                IconButton(onClick = onBackspace, enabled = enabled, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Delete digit")
                }
            }
            DigitKey('0', enabled, Modifier.weight(1f)) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDigit('0')
            }
            Box(Modifier.weight(1f).aspectRatio(1.6f), contentAlignment = Alignment.Center) {
                FilledIconButton(
                    onClick = onSubmit,
                    enabled = enabled && canSubmit,
                    modifier = Modifier.size(56.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Confirm PIN")
                }
            }
        }
    }
}

@Composable
private fun DigitKey(digit: Char, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.aspectRatio(1.6f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(digit.toString(), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/**
 * Title + dots + keypad. Holds the typed digits internally; changing [clearSignal] wipes them
 * (used after a wrong PIN or a stage change).
 */
@Composable
fun PinEntry(
    title: String,
    subtitle: String?,
    errorText: String?,
    enabled: Boolean,
    busy: Boolean,
    clearSignal: Int,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(clearSignal) { pin = "" }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        PinDots(length = pin.length, isError = errorText != null && pin.isEmpty())
        Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                errorText != null -> Text(
                    errorText,
                    color = DangerRed,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        PinKeypad(
            enabled = enabled && !busy,
            canSubmit = pin.length >= MIN_PIN,
            onDigit = { d -> if (pin.length < MAX_PIN) pin += d },
            onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
            onSubmit = { if (pin.length >= MIN_PIN) onSubmit(pin) },
        )
    }
}

/**
 * Verifies the existing PIN, showing retry delays after repeated wrong attempts.
 */
@Composable
fun PinVerificationContent(
    verifier: PinVerifier,
    title: String,
    subtitle: String?,
    onVerified: () -> Unit,
    onCancel: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clearSignal by remember { mutableIntStateOf(0) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) { lockedUntil = verifier.lockoutUntil() }
    LaunchedEffect(lockedUntil) {
        while (lockedUntil > System.currentTimeMillis()) {
            now = System.currentTimeMillis()
            delay(500)
        }
        now = System.currentTimeMillis()
    }
    val locked = lockedUntil > now

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        PinEntry(
            title = title,
            subtitle = if (locked) "Too many wrong attempts. Try again in ${TimeUtils.formatCountdown(lockedUntil - now)}." else subtitle,
            errorText = error,
            enabled = !locked,
            busy = busy,
            clearSignal = clearSignal,
            onSubmit = { pin ->
                busy = true
                scope.launch {
                    when (val result = verifier.verify(pin)) {
                        PinResult.Success -> {
                            error = null
                            busy = false
                            onVerified()
                        }
                        is PinResult.Wrong -> {
                            error = "Wrong PIN. ${result.attemptsBeforeDelay} more " +
                                (if (result.attemptsBeforeDelay == 1) "try" else "tries") + " before a delay."
                            clearSignal++
                            busy = false
                        }
                        is PinResult.LockedOut -> {
                            error = null
                            lockedUntil = result.until
                            clearSignal++
                            busy = false
                        }
                        PinResult.NoPin -> {
                            error = "No PIN has been set up yet."
                            busy = false
                        }
                    }
                }
            },
        )
        if (onCancel != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}
