package com.focuslock.app.block

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.domain.BlockReason
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.ui.components.AppIcon
import com.focuslock.app.ui.components.CenteredLoading
import com.focuslock.app.ui.components.PinVerificationContent
import com.focuslock.app.ui.theme.BrandIndigo
import com.focuslock.app.ui.theme.BrandNavy
import com.focuslock.app.ui.theme.DangerRed
import kotlinx.coroutines.delay

private enum class BlockStage { INFO, PIN }

/** Always rendered on a dark, branded background regardless of theme so it reads as a "wall". */
@Composable
fun BlockScreen(
    viewModel: BlockViewModel,
    onClose: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var stage by remember { mutableStateOf(BlockStage.INFO) }
    var confirmVisible by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    LaunchedEffect(state.releasedPackage) {
        state.releasedPackage?.let(onOpenApp)
    }
    LaunchedEffect(state.packageName) { stage = BlockStage.INFO }

    val accent = if (state.reason == BlockReason.FOCUS_MODE) BrandIndigo else DangerRed
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BrandNavy, Color(0xFF161A33), accent.copy(alpha = 0.35f)))),
    ) {
        if (state.loading) {
            CenteredLoading()
        } else Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (stage) {
                BlockStage.INFO -> BlockInfo(
                    state = state,
                    now = now,
                    accent = accent,
                    onClose = onClose,
                    onUnlock = {
                        if (state.override?.requireConfirmation == true) {
                            confirmVisible = true
                        } else {
                            stage = BlockStage.PIN
                        }
                    },
                )
                BlockStage.PIN -> Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PinVerificationContent(
                        verifier = viewModel.verifier,
                        title = "Unlock ${state.appLabel}",
                        subtitle = "Enter your FocusLock PIN to allow ${state.override?.minutes ?: 0} more minutes. This override is saved in your history.",
                        onVerified = { viewModel.grantOverride() },
                        onCancel = { stage = BlockStage.INFO },
                    )
                }
            }
        }
    }

    if (confirmVisible) {
        val minutes = state.override?.minutes ?: 0
        AlertDialog(
            onDismissRequest = { confirmVisible = false },
            icon = { Icon(Icons.Rounded.LockOpen, contentDescription = null) },
            title = { Text("Unlock ${state.appLabel}?") },
            text = {
                Text(
                    "You'll get $minutes more minutes, then it locks again. " +
                        "This uses 1 of your ${state.override?.remaining ?: 0} remaining overrides today and is recorded in your history.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmVisible = false
                    stage = BlockStage.PIN
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { confirmVisible = false }) { Text("Stay focused") }
            },
        )
    }

    state.message?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::consumeMessage,
            title = { Text("Can't unlock") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = viewModel::consumeMessage) { Text("OK") } },
        )
        LaunchedEffect(message) { stage = BlockStage.INFO }
    }
}

@Composable
private fun BlockInfo(
    state: BlockUiState,
    now: Long,
    accent: Color,
    onClose: () -> Unit,
    onUnlock: () -> Unit,
) {
    val isFocus = state.reason == BlockReason.FOCUS_MODE
    val onDark = Color.White
    val muted = Color.White.copy(alpha = 0.72f)

    Spacer(Modifier.height(24.dp))
    Box(contentAlignment = Alignment.BottomEnd) {
        AppIcon(packageName = state.packageName, size = 84.dp)
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isFocus) Icons.Rounded.CenterFocusStrong else Icons.Rounded.HourglassEmpty,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    Spacer(Modifier.height(24.dp))
    Text(
        text = if (isFocus) "Focus Mode is on" else "Daily time limit reached!",
        style = MaterialTheme.typography.headlineMedium,
        color = onDark,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = if (isFocus) "${state.appLabel} isn't on your allowed list for this focus session."
        else "You have completed your allowed usage of ${state.appLabel} for today.",
        style = MaterialTheme.typography.bodyLarge,
        color = muted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(28.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.limitMs != null) {
            InfoRow("Daily limit", TimeUtils.formatDuration(state.limitMs), onDark, muted)
            InfoRow("Used today", TimeUtils.formatDuration(state.usedMs), onDark, muted)
        }
        val focusEnd = state.focusEndsAt
        if (isFocus && focusEnd != null) {
            InfoRow("Focus ends at", TimeUtils.formatClock(focusEnd), onDark, muted)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (isFocus && focusEnd != null) "Focus session ends in" else "Limits reset in",
                color = muted,
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(4.dp))
            val target = if (isFocus && focusEnd != null) focusEnd else state.resetAt
            Text(
                TimeUtils.formatCountdown(target - now),
                color = onDark,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }

    Spacer(Modifier.height(28.dp))
    Button(
        onClick = onClose,
        modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).height(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = BrandNavy),
    ) {
        Icon(Icons.Rounded.Home, contentDescription = null)
        Spacer(Modifier.size(8.dp))
        Text("Close app")
    }
    Spacer(Modifier.height(12.dp))

    val override = state.override
    when {
        override == null -> Unit
        !override.enabled -> Note("PIN overrides are turned off in FocusLock settings.", muted)
        override.blockedByFocusPolicy -> Note("Overrides are disabled for this focus session.", muted)
        override.remaining <= 0 -> Note("You've used all ${override.maxPerDay} overrides for today.", muted)
        else -> {
            OutlinedButton(
                onClick = onUnlock,
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).height(52.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = onDark),
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Unlock with PIN")
            }
            Spacer(Modifier.height(8.dp))
            Note(
                "${override.remaining} of ${override.maxPerDay} overrides left today · ${override.minutes} min each · logged in history",
                muted,
            )
        }
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun InfoRow(label: String, value: String, valueColor: Color, labelColor: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = labelColor, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Note(text: String, color: Color) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 420.dp),
    )
}
