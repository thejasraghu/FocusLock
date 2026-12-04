package com.focuslock.app.ui.screens.permissions

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.permissions.PermissionChecker
import com.focuslock.app.permissions.PermissionIntents
import com.focuslock.app.permissions.PermissionState
import com.focuslock.app.ui.components.FocusCard
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.InfoBanner
import com.focuslock.app.ui.components.StatusPill
import com.focuslock.app.ui.components.listPadding
import com.focuslock.app.ui.theme.BrandBlue
import com.focuslock.app.ui.theme.SuccessGreen
import com.focuslock.app.ui.theme.WarningAmber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class PermissionsViewModel @Inject constructor(
    private val checker: PermissionChecker,
) : ViewModel() {
    private val _state = MutableStateFlow(checker.snapshot())
    val state: StateFlow<PermissionState> = _state.asStateFlow()

    fun refresh() {
        _state.value = checker.snapshot()
    }
}

@Composable
fun PermissionsScreen(
    setupMode: Boolean,
    onContinue: () -> Unit,
    onBack: (() -> Unit)?,
    viewModel: PermissionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    var showAccessibilityDisclosure by rememberSaveable { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        askedNotifications = true
        viewModel.refresh()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    FocusScaffold(
        title = if (setupMode) "Set up permissions" else "Permissions",
        topLevel = false,
        onBack = onBack,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                ) {
                    Button(
                        onClick = onContinue,
                        enabled = !setupMode || state.requiredGranted,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Text(if (setupMode) "Continue" else "Done")
                    }
                    if (setupMode && !state.requiredGranted) {
                        TextButton(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                            Text("Skip for now — blocking won't work yet")
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.listPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    if (setupMode) "Step 2 of 3 · FocusLock needs two Android permissions to measure and block apps. Each one opens the right settings screen — come back here when you're done."
                    else "Android lets you revoke these at any time. FocusLock checks them every time you open this screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                PermissionCard(
                    icon = Icons.Rounded.DataUsage,
                    title = "Usage access",
                    required = true,
                    granted = state.usageAccess,
                    why = "Measures how long each app is actually on screen today, so limits count real use — not time the phone is merely on. Read on-device only.",
                    actionLabel = "Open Usage access",
                    onAction = { PermissionIntents.openUsageAccess(context) },
                    steps = "Find FocusLock in the list → turn on \"Permit usage access\".",
                )
            }
            item {
                PermissionCard(
                    icon = Icons.Rounded.Accessibility,
                    title = "Accessibility service",
                    required = true,
                    granted = state.accessibility,
                    why = "Tells FocusLock which app you just opened so it can show the block screen at the right moment. It only reads the app's name — never screen content or what you type.",
                    actionLabel = "Open Accessibility settings",
                    // Google Play requires a prominent disclosure + explicit consent before this step.
                    onAction = { showAccessibilityDisclosure = true },
                    steps = "Tap \"Installed apps\" or \"Downloaded apps\" → FocusLock app blocker → turn it on → Allow.",
                )
            }
            if (PermissionIntents.needsRestrictedSettingsHint && !state.accessibility) {
                item {
                    InfoBanner(
                        icon = Icons.Rounded.Info,
                        title = "Switch greyed out? (\"Restricted setting\")",
                        body = "Android 13+ blocks accessibility for apps installed from an APK until you allow it:\n" +
                            "1. Open App info below\n2. Tap ⋮ (top-right) → \"Allow restricted settings\" and confirm\n" +
                            "3. Come back and turn on the FocusLock service.\n" +
                            "Some phones only show the ⋮ option after you have tried to enable the service once.",
                        color = BrandBlue,
                        actionLabel = "Open App info",
                        onAction = { PermissionIntents.openAppDetails(context) },
                    )
                }
            }
            item {
                PermissionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Notifications",
                    required = false,
                    granted = state.notifications,
                    why = "Warns you when 5 and 1 minutes are left, and tells you when an app is locked or limits reset.",
                    actionLabel = "Allow notifications",
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionIntents.openNotificationSettings(context)
                        }
                    },
                    steps = null,
                )
            }
            item {
                PermissionCard(
                    icon = Icons.Rounded.BatteryAlert,
                    title = "Battery: Unrestricted",
                    required = false,
                    granted = state.batteryUnrestricted,
                    why = "Xiaomi, Samsung, Oppo, Vivo, OnePlus and others may stop background services to save battery. Exempting FocusLock keeps blocking reliable.",
                    actionLabel = "Open battery settings",
                    onAction = { PermissionIntents.openBatteryOptimization(context) },
                    steps = "Choose \"All apps\" → FocusLock → \"Don't optimize\" / \"Unrestricted\". On Xiaomi also enable Autostart.",
                )
            }
            item {
                InfoBanner(
                    icon = Icons.Rounded.Info,
                    title = "What Android does not allow",
                    body = "No app can stop you from opening Settings, turning off its accessibility service, or uninstalling it — " +
                        "and FocusLock never blocks calls, emergency services, your keyboard or the home screen. " +
                        "FocusLock is a strong commitment device, not an unbreakable lock.",
                    color = WarningAmber,
                )
            }
        }
    }

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onAgree = {
                showAccessibilityDisclosure = false
                PermissionIntents.openAccessibility(context)
            },
            onDecline = { showAccessibilityDisclosure = false },
        )
    }
}

/**
 * Prominent disclosure required by Google Play's AccessibilityService API policy. It is shown inside the app,
 * before the user is sent to the system settings, and needs an explicit "Agree" tap.
 */
@Composable
private fun AccessibilityDisclosureDialog(onAgree: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        icon = { Icon(Icons.Rounded.Accessibility, contentDescription = null) },
        title = { Text("FocusLock uses the Accessibility Service API") },
        text = {
            Text(
                "FocusLock uses Android's AccessibilityService API to detect which app you open, so it can show the " +
                    "block screen when that app has used up the daily limit you set, or when it isn't allowed during Focus Mode.\n\n" +
                    "• What is accessed: only the package name of the app in the foreground (for example \"com.instagram.android\").\n" +
                    "• Not accessed: screen content, text you type, passwords, messages or anything inside other apps.\n" +
                    "• Nothing is collected, stored off the device, or shared. FocusLock has no internet access.\n\n" +
                    "You can turn the service off at any time in Settings > Accessibility. Tap Agree to open those settings.",
            )
        },
        confirmButton = { TextButton(onClick = onAgree) { Text("Agree") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("No thanks") } },
    )
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    required: Boolean,
    granted: Boolean,
    why: String,
    actionLabel: String,
    onAction: () -> Unit,
    steps: String?,
) {
    val statusColor: Color = when {
        granted -> SuccessGreen
        required -> MaterialTheme.colorScheme.error
        else -> WarningAmber
    }
    FocusCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (required) "Required" else "Recommended",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(text = if (granted) "Granted" else "Not granted", color = statusColor)
        }
        Spacer(Modifier.height(12.dp))
        Text(why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!granted && steps != null) {
            Spacer(Modifier.height(8.dp))
            Text(steps, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(14.dp))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("All set", style = MaterialTheme.typography.labelLarge, color = SuccessGreen, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onAction) { Text("Manage") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (required) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}
