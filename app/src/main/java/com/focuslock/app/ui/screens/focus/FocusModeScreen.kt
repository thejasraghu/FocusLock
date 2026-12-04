@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.focuslock.app.ui.screens.focus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.data.db.SettingsEntity
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.ui.components.AppIcon
import com.focuslock.app.ui.components.CenteredLoading
import com.focuslock.app.ui.components.FocusCard
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.GradientCard
import com.focuslock.app.ui.components.InfoBanner
import com.focuslock.app.ui.components.PinDialog
import com.focuslock.app.ui.components.RingProgress
import com.focuslock.app.ui.components.listPadding
import com.focuslock.app.ui.theme.BrandBlue
import com.focuslock.app.ui.theme.SuccessGreen
import com.focuslock.app.ui.theme.WarningAmber
import kotlinx.coroutines.delay

private val DURATIONS = listOf(25, 45, 60, 120, 180, 240, 480)

@Composable
fun FocusModeScreen(viewModel: FocusModeViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirming by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val current = settings
    FocusScaffold(title = "Focus Mode", topLevel = true) { padding ->
        when {
            current == null -> CenteredLoading(Modifier.padding(padding))
            SettingsRepository.isFocusActive(current, now) -> ActiveFocus(
                settings = current,
                now = now,
                allowed = apps.filter { it.packageName in draft.allowed },
                padding = padding,
                onEndEarly = viewModel::endEarly,
            )
            confirming -> ConfirmFocus(
                draft = draft,
                now = now,
                accessibilityOn = viewModel.accessibilityEnabled(),
                padding = padding,
                onBack = { confirming = false },
                onActivate = {
                    viewModel.activate()
                    confirming = false
                },
            )
            else -> ConfigureFocus(
                draft = draft,
                apps = apps,
                padding = padding,
                onDuration = viewModel::setDuration,
                onQuery = viewModel::setQuery,
                onToggleApp = viewModel::toggleAllowed,
                onAllowOverride = viewModel::setAllowOverride,
                onContinue = { confirming = true },
            )
        }
    }
}

@Composable
private fun ConfigureFocus(
    draft: FocusDraft,
    apps: List<AppEntity>,
    padding: androidx.compose.foundation.layout.PaddingValues,
    onDuration: (Int) -> Unit,
    onQuery: (String) -> Unit,
    onToggleApp: (String) -> Unit,
    onAllowOverride: (Boolean) -> Unit,
    onContinue: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding.listPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "intro") {
            GradientCard(Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(12.dp))
                Text("Deep focus, on your terms", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "For the session, every app is blocked except the ones you keep below. Your limits can't be changed without your PIN until it ends.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }
        item(key = "duration") {
            FocusCard {
                Text("Session length", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    TimeUtils.formatMinutes(draft.durationMinutes),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DURATIONS.forEach { minutes ->
                        FilterChip(
                            selected = draft.durationMinutes == minutes,
                            onClick = { onDuration(minutes) },
                            label = { Text(TimeUtils.formatMinutes(minutes)) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Fine-tune", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    FilledTonalIconButton(onClick = { onDuration(draft.durationMinutes - 5) }, enabled = draft.durationMinutes > 5) {
                        Icon(Icons.Rounded.Remove, contentDescription = "5 minutes less")
                    }
                    Spacer(Modifier.width(12.dp))
                    FilledTonalIconButton(onClick = { onDuration(draft.durationMinutes + 5) }, enabled = draft.durationMinutes < 24 * 60) {
                        Icon(Icons.Rounded.Add, contentDescription = "5 minutes more")
                    }
                }
            }
        }
        item(key = "always") {
            InfoBanner(
                icon = Icons.Rounded.Call,
                title = "Always available",
                body = "Phone calls and emergency services, messages (SMS), contacts, your keyboard, the home screen, Settings and Android system screens are never blocked.",
                color = SuccessGreen,
            )
        }
        item(key = "override") {
            FocusCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Allow PIN overrides", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "If off, blocked apps stay blocked for the whole session — even with your PIN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = draft.allowOverride, onCheckedChange = onAllowOverride)
                }
            }
        }
        item(key = "apps_header") {
            Column {
                Text("Keep these apps available (${draft.allowed.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.query,
                    onValueChange = onQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
            }
        }
        items(apps, key = { it.packageName }) { app ->
            val checked = app.packageName in draft.allowed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onToggleApp(app.packageName) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app.packageName, size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Text(app.appName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Checkbox(checked = checked, onCheckedChange = { onToggleApp(app.packageName) })
            }
        }
        item(key = "continue") {
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp)) {
                Text("Review and start")
            }
        }
    }
}

@Composable
private fun ConfirmFocus(
    draft: FocusDraft,
    now: Long,
    accessibilityOn: Boolean,
    padding: androidx.compose.foundation.layout.PaddingValues,
    onBack: () -> Unit,
    onActivate: () -> Unit,
) {
    var understood by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding.listPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Start Focus Mode?", style = MaterialTheme.typography.headlineSmall)
        }
        item {
            FocusCard {
                SummaryRow("Length", TimeUtils.formatMinutes(draft.durationMinutes))
                SummaryRow("Ends at", TimeUtils.formatClock(now + draft.durationMinutes * 60_000L))
                SummaryRow("Apps kept available", draft.allowed.size.toString())
                SummaryRow("PIN overrides", if (draft.allowOverride) "Allowed (logged)" else "Not allowed")
            }
        }
        item {
            FocusCard {
                Text("During the session", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                listOf(
                    "Every other app shows the block screen when opened.",
                    "Changing limits, the allowed list or ending early requires your PIN.",
                    "Daily limits still apply to the apps you keep.",
                    "Calls, emergency services, SMS, contacts, keyboard, home screen and Settings stay available — Android requires this.",
                ).forEach { line ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (!accessibilityOn) {
            item {
                InfoBanner(
                    icon = Icons.Rounded.Warning,
                    title = "Accessibility service is off",
                    body = "Focus Mode can't block apps until you enable the FocusLock accessibility service in Settings > Permissions.",
                    color = WarningAmber,
                )
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { understood = !understood }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = understood, onCheckedChange = { understood = it })
                Text("I understand I'll need my PIN to end this early.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Column(Modifier.fillMaxWidth()) {
                Button(onClick = onActivate, enabled = understood, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Start Focus Mode")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Back")
                }
            }
        }
    }
}

@Composable
private fun ActiveFocus(
    settings: SettingsEntity,
    now: Long,
    allowed: List<AppEntity>,
    padding: androidx.compose.foundation.layout.PaddingValues,
    onEndEarly: () -> Unit,
) {
    var askConfirm by remember { mutableStateOf(false) }
    var askPin by remember { mutableStateOf(false) }
    val total = (settings.strictModeEndsAt - settings.strictModeStartedAt).coerceAtLeast(1L)
    val remaining = (settings.strictModeEndsAt - now).coerceAtLeast(0L)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding.listPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(8.dp))
                RingProgress(progress = remaining.toFloat() / total, diameter = 220.dp, strokeWidth = 16.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(TimeUtils.formatCountdown(remaining), style = MaterialTheme.typography.headlineLarge)
                        Text("remaining", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Focus Mode is on", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(
                    "Ends at ${TimeUtils.formatClock(settings.strictModeEndsAt)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            FocusCard(Modifier.fillMaxWidth()) {
                Text("Available now", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (allowed.isEmpty()) {
                    Text(
                        "Only essential apps (calls, SMS, contacts, keyboard, Settings).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        allowed.forEach { app ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                                AppIcon(app.packageName, size = 44.dp)
                                Text(app.appName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (settings.strictAllowOverride) "PIN overrides are allowed and logged." else "PIN overrides are off for this session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            OutlinedButton(onClick = { askConfirm = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("End early (PIN required)")
            }
        }
        item {
            InfoBanner(
                icon = Icons.Rounded.Call,
                title = "Emergency access stays on",
                body = "Calls, emergency services, SMS, contacts, your keyboard and Android system screens are never blocked.",
                color = BrandBlue,
            )
        }
    }

    if (askConfirm) {
        AlertDialog(
            onDismissRequest = { askConfirm = false },
            title = { Text("End focus early?") },
            text = { Text("You still have ${TimeUtils.formatDuration(remaining)} left. You'll need your PIN.") },
            confirmButton = {
                TextButton(onClick = {
                    askConfirm = false
                    askPin = true
                }) { Text("Enter PIN") }
            },
            dismissButton = { TextButton(onClick = { askConfirm = false }) { Text("Keep focusing") } },
        )
    }
    if (askPin) {
        PinDialog(
            title = "Enter PIN to end Focus Mode",
            subtitle = null,
            onDismiss = { askPin = false },
            onVerified = {
                askPin = false
                onEndEarly()
            },
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}
