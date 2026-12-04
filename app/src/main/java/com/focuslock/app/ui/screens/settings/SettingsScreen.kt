@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.focuslock.app.ui.screens.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.data.db.ThemeMode
import com.focuslock.app.data.prefs.UserPrefs
import com.focuslock.app.permissions.PermissionIntents
import com.focuslock.app.ui.components.FocusCard
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.PinDialog
import com.focuslock.app.ui.components.SectionHeader
import com.focuslock.app.ui.components.StatusPill
import com.focuslock.app.ui.components.listPadding
import com.focuslock.app.ui.theme.SuccessGreen

@Composable
fun SettingsScreen(
    onOpenPermissions: () -> Unit,
    onChangePin: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // A protected action waiting for PIN verification.
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun guarded(action: () -> Unit) {
        if (viewModel.needsPinForSecurity()) pending = action else action()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }

    FocusScaffold(title = "Settings", topLevel = true) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.listPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- Appearance
            item(key = "appearance_h") { SectionHeader("Appearance") }
            item(key = "appearance") {
                FocusCard {
                    RowLabel(Icons.Rounded.Palette, "Theme", "Dark mode, light mode or follow the system")
                    Spacer(Modifier.height(12.dp))
                    val current = ThemeMode.from(settings.theme)
                    val modes = ThemeMode.entries
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = current == mode,
                                onClick = { viewModel.setTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            ) {
                                Text(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // ---- Permissions
            item(key = "permissions_h") { SectionHeader("Permissions") }
            item(key = "permissions") {
                FocusCard(onClick = onOpenPermissions) {
                    PermissionLine("Usage access", permissions.usageAccess)
                    PermissionLine("Accessibility service", permissions.accessibility)
                    PermissionLine("Notifications", permissions.notifications)
                    PermissionLine("Battery unrestricted", permissions.batteryUnrestricted)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Manage permissions",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // ---- Security
            item(key = "security_h") { SectionHeader("Security") }
            item(key = "security") {
                FocusCard {
                    ClickableRow(Icons.Rounded.VpnKey, "Change PIN", "Requires your current PIN", onClick = onChangePin)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    SwitchRow(
                        icon = Icons.Rounded.Lock,
                        title = "Require PIN to change limits",
                        subtitle = "Always on while Focus Mode is active",
                        checked = prefs.requirePinForChanges,
                        onChange = { value -> guarded { viewModel.updatePrefs { it.copy(requirePinForChanges = value) } } },
                    )
                }
            }

            // ---- Overrides
            item(key = "override_h") { SectionHeader("Temporary unlock (PIN override)") }
            item(key = "override") {
                FocusCard {
                    SwitchRow(
                        icon = Icons.Rounded.VerifiedUser,
                        title = "Allow PIN overrides",
                        subtitle = "Unlock a blocked app for a short time with your PIN. Every override is logged.",
                        checked = prefs.overrideEnabled,
                        onChange = { value -> guarded { viewModel.updatePrefs { it.copy(overrideEnabled = value) } } },
                    )
                    if (prefs.overrideEnabled) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text("Unlock length", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UserPrefs.OVERRIDE_MINUTE_OPTIONS.forEach { minutes ->
                                FilterChip(
                                    selected = prefs.overrideMinutes == minutes,
                                    onClick = { guarded { viewModel.updatePrefs { it.copy(overrideMinutes = minutes) } } },
                                    label = { Text("$minutes min") },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Overrides allowed per day", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UserPrefs.MAX_OVERRIDE_OPTIONS.forEach { count ->
                                FilterChip(
                                    selected = prefs.maxOverridesPerDay == count,
                                    onClick = { guarded { viewModel.updatePrefs { it.copy(maxOverridesPerDay = count) } } },
                                    label = { Text(count.toString()) },
                                )
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        SwitchRow(
                            icon = Icons.Rounded.Security,
                            title = "Ask for confirmation first",
                            subtitle = "Show a \"Are you sure?\" step before the PIN pad",
                            checked = prefs.overrideRequireConfirm,
                            onChange = { value -> guarded { viewModel.updatePrefs { it.copy(overrideRequireConfirm = value) } } },
                        )
                    }
                }
            }

            // ---- Notifications
            item(key = "notif_h") { SectionHeader("Notifications") }
            item(key = "notif") {
                FocusCard {
                    SwitchRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Notifications",
                        subtitle = if (permissions.notifications) "All FocusLock notifications" else "Blocked by Android — tap to allow",
                        checked = settings.notificationEnabled,
                        onChange = { value ->
                            viewModel.setNotificationsEnabled(value)
                            if (value && !permissions.notifications) PermissionIntents.openNotificationSettings(context)
                        },
                    )
                    if (settings.notificationEnabled) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        PlainSwitch("5 and 1 minutes left", prefs.notifyWarnings) { v -> viewModel.updatePrefs { it.copy(notifyWarnings = v) } }
                        PlainSwitch("Daily limit reached", prefs.notifyLimitReached) { v -> viewModel.updatePrefs { it.copy(notifyLimitReached = v) } }
                        PlainSwitch("App locked / re-locked", prefs.notifyLocked) { v -> viewModel.updatePrefs { it.copy(notifyLocked = v) } }
                        PlainSwitch("Daily limits reset", prefs.notifyReset) { v -> viewModel.updatePrefs { it.copy(notifyReset = v) } }
                        PlainSwitch("Focus Mode started / ended", prefs.notifyFocus) { v -> viewModel.updatePrefs { it.copy(notifyFocus = v) } }
                    }
                }
            }

            // ---- About
            item(key = "about_h") { SectionHeader("Privacy & about") }
            item(key = "about") {
                FocusCard {
                    RowLabel(
                        Icons.Rounded.Security,
                        "Your data stays on this phone",
                        "FocusLock has no internet permission. Usage history, overrides and settings are stored only on this device and are excluded from cloud backups.",
                    )
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    RowLabel(
                        Icons.Rounded.Info,
                        "How blocking works",
                        "Android lets FocusLock watch which app is opened (Accessibility) and measure screen time (Usage access). It cannot stop you from disabling these in Settings or uninstalling the app — FocusLock is built to make breaking your own rules deliberate, not impossible.",
                    )
                    HorizontalDivider(Modifier.padding(vertical = 12.dp))
                    Text(
                        "FocusLock ${viewModel.versionName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    pending?.let { action ->
        PinDialog(
            title = "Enter PIN to change security settings",
            subtitle = null,
            onDismiss = { pending = null },
            onVerified = {
                pending = null
                action()
            },
        )
    }
}

@Composable
private fun RowLabel(icon: ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ClickableRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun PlainSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 36.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun PermissionLine(label: String, granted: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        StatusPill(
            text = if (granted) "On" else "Off",
            color = if (granted) SuccessGreen else MaterialTheme.colorScheme.error,
        )
    }
}
