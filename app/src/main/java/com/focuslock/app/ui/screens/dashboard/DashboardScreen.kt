package com.focuslock.app.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.domain.AppUsageRow
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.ui.components.AppIcon
import com.focuslock.app.ui.components.EmptyState
import com.focuslock.app.ui.components.FocusCard
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.GradientCard
import com.focuslock.app.ui.components.InfoBanner
import com.focuslock.app.ui.components.RingProgress
import com.focuslock.app.ui.components.SectionHeader
import com.focuslock.app.ui.components.StatTile
import com.focuslock.app.ui.components.StatusPill
import com.focuslock.app.ui.components.UsageBar
import com.focuslock.app.ui.components.listPadding
import com.focuslock.app.ui.theme.BrandIndigo
import com.focuslock.app.ui.theme.DangerRed
import com.focuslock.app.ui.theme.SuccessGreen
import com.focuslock.app.ui.theme.WarningAmber
import com.focuslock.app.ui.theme.usageColor
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    onOpenApps: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenApp: (String) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    FocusScaffold(title = "FocusLock", topLevel = true) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.listPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "date") {
                Text(
                    TimeUtils.formatDayLong(state.today),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!state.loading && !state.permissions.requiredGranted) {
                item(key = "permissions") {
                    InfoBanner(
                        icon = Icons.Rounded.Warning,
                        title = "Blocking is paused",
                        body = buildString {
                            append("FocusLock is missing: ")
                            val missing = buildList {
                                if (!state.permissions.usageAccess) add("Usage access")
                                if (!state.permissions.accessibility) add("Accessibility service")
                            }
                            append(missing.joinToString(" and "))
                            append(". Android may turn these off after updates or battery optimisation.")
                        },
                        color = DangerRed,
                        actionLabel = "Fix permissions",
                        onAction = onOpenPermissions,
                    )
                }
            }
            item(key = "hero") { HeroCard(state) }
            item(key = "tiles") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(
                        icon = Icons.Rounded.HourglassEmpty,
                        label = "Left in limited apps",
                        value = TimeUtils.formatDuration(state.remainingMs),
                        tint = SuccessGreen,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        icon = Icons.Rounded.Block,
                        label = "Apps blocked now",
                        value = state.blockedCount.toString(),
                        tint = DangerRed,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        icon = Icons.Rounded.LockOpen,
                        label = "Overrides today",
                        value = state.overridesToday.toString(),
                        tint = WarningAmber,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item(key = "focus") { FocusStatusCard(state, onOpenFocus) }
            item(key = "limits_header") {
                SectionHeader("Today's limits", actionLabel = "Manage", onAction = onOpenApps)
            }
            if (state.controlled.isEmpty() && !state.loading) {
                item(key = "empty") {
                    FocusCard {
                        EmptyState(
                            icon = Icons.Rounded.Apps,
                            title = "No limits yet",
                            body = "Choose apps like Instagram or YouTube and give each a daily time budget.",
                            actionLabel = "Choose apps",
                            onAction = onOpenApps,
                        )
                    }
                }
            } else {
                items(state.controlled, key = { "limit_" + it.packageName }) { row ->
                    ControlledAppRow(row, onClick = { onOpenApp(row.packageName) })
                }
            }
            if (state.topApps.isNotEmpty()) {
                item(key = "top_header") {
                    SectionHeader("Most used today", actionLabel = "Statistics", onAction = onOpenStats)
                }
                item(key = "top_card") {
                    FocusCard {
                        val max = state.topApps.maxOf { it.usedMs }.coerceAtLeast(1L)
                        state.topApps.forEachIndexed { index, row ->
                            if (index > 0) Spacer(Modifier.height(14.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(row.packageName, size = 32.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row {
                                        Text(
                                            row.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(TimeUtils.formatDuration(row.usedMs), style = MaterialTheme.typography.labelLarge)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    UsageBar(
                                        fraction = row.usedMs.toFloat() / max.toFloat(),
                                        color = BrandIndigo.copy(alpha = 0.85f),
                                        height = 6.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(state: DashboardState) {
    GradientCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Screen time today", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.loading) "—" else TimeUtils.formatDuration(state.screenTimeMs),
                    color = Color.White,
                    style = MaterialTheme.typography.displaySmall,
                )
                Spacer(Modifier.height(8.dp))
                val yesterday = state.yesterdayScreenTimeMs
                if (!state.loading && yesterday > 0L) {
                    val change = ((state.screenTimeMs - yesterday).toDouble() / yesterday * 100).roundToInt()
                    val down = change <= 0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.15f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            if (down) Icons.AutoMirrored.Rounded.TrendingDown else Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "${abs(change)}% ${if (down) "less" else "more"} than all of yesterday",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            val fraction = if (state.controlledLimitMs > 0) state.controlledUsedMs.toFloat() / state.controlledLimitMs else 0f
            RingProgress(
                progress = fraction,
                diameter = 104.dp,
                strokeWidth = 10.dp,
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.2f),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(fraction * 100).roundToInt().coerceAtMost(999)}%", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text("of limits", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (state.controlledLimitMs > 0) {
            Spacer(Modifier.height(16.dp))
            Text(
                "${TimeUtils.formatDuration(state.controlledUsedMs)} used of ${TimeUtils.formatDuration(state.controlledLimitMs)} across your limited apps",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun FocusStatusCard(state: DashboardState, onOpenFocus: () -> Unit) {
    FocusCard(onClick = onOpenFocus) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Focus Mode", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.focusActive) "On until ${TimeUtils.formatClock(state.focusEndsAt)} — only allowed apps open"
                    else "Off · block everything except the apps you choose",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                text = if (state.focusActive) "Active" else "Off",
                color = if (state.focusActive) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ControlledAppRow(row: AppUsageRow, onClick: () -> Unit) {
    val color = usageColor(row.fraction)
    FocusCard(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(row.packageName, size = 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        row.label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (row.isOverLimit) StatusPill("Blocked", DangerRed)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "${TimeUtils.formatDuration(row.usedMs)} / ${TimeUtils.formatDuration(row.limitMs ?: 0L)}" +
                        if (row.isOverLimit) "" else " · ${TimeUtils.formatDuration(row.remainingMs)} left",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                UsageBar(fraction = row.fraction, color = color)
            }
        }
    }
}
