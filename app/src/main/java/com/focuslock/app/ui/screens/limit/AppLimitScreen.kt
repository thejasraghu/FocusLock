@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.focuslock.app.ui.screens.limit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.data.db.UnlockType
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.ui.components.AppIcon
import com.focuslock.app.ui.components.BarChart
import com.focuslock.app.ui.components.CenteredLoading
import com.focuslock.app.ui.components.FocusCard
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.UsageBar
import com.focuslock.app.ui.components.listPadding
import com.focuslock.app.ui.theme.usageColor

private val PRESETS = listOf(15, 30, 45, 60, 90, 120)

@Composable
fun AppLimitScreen(
    onBack: () -> Unit,
    viewModel: AppLimitViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val overrides by viewModel.overrides.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) { if (state.saved) onBack() }

    FocusScaffold(
        title = if (state.appName.isBlank()) "Daily limit" else state.appName,
        topLevel = false,
        onBack = onBack,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = viewModel::save,
                    enabled = !state.loading && state.isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .height(56.dp),
                ) {
                    Text(if (state.enabled) "Save limit" else "Save (no limit)")
                }
            }
        },
    ) { padding ->
        if (state.loading) {
            CenteredLoading(Modifier.padding(padding))
        } else LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.listPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header") {
                FocusCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(state.packageName, size = 56.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(state.appName, style = MaterialTheme.typography.titleLarge)
                            Text(
                                state.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    val limitMs = state.totalMinutes * TimeUtils.MINUTE_MS
                    val fraction = if (limitMs > 0) state.usedTodayMs.toFloat() / limitMs else 0f
                    Row {
                        Text("Used today", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            TimeUtils.formatDuration(state.usedTodayMs) +
                                if (state.enabled && limitMs > 0) " / ${TimeUtils.formatDuration(limitMs)}" else "",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    if (state.enabled && limitMs > 0) {
                        Spacer(Modifier.height(8.dp))
                        UsageBar(fraction = fraction, color = usageColor(fraction))
                    }
                }
            }
            item(key = "toggle") {
                FocusCard {
                    ToggleRow(
                        title = "Limit this app",
                        subtitle = "Block ${state.appName} after its daily time is used up.",
                        checked = state.enabled,
                        onChange = viewModel::setEnabled,
                    )
                }
            }
            if (state.enabled) {
                item(key = "time") {
                    FocusCard {
                        Text("Daily limit", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (state.totalMinutes > 0) TimeUtils.formatMinutes(state.totalMinutes) else "0m",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (!state.isValid) {
                            Text(
                                "A limit must be at least 1 minute.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Hours", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            FilledTonalIconButton(onClick = { viewModel.setHours(state.hours - 1) }, enabled = state.hours > 0) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Fewer hours")
                            }
                            Text(
                                state.hours.toString(),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            FilledTonalIconButton(onClick = { viewModel.setHours(state.hours + 1) }, enabled = state.hours < 23) {
                                Icon(Icons.Rounded.Add, contentDescription = "More hours")
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Minutes", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text("${state.minutes} min", style = MaterialTheme.typography.titleMedium)
                        }
                        Slider(
                            value = state.minutes.toFloat(),
                            onValueChange = { viewModel.setMinutes(it.toInt()) },
                            valueRange = 0f..59f,
                            steps = 58,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Quick picks", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = state.totalMinutes == preset,
                                    onClick = { viewModel.setPreset(preset) },
                                    label = { Text(TimeUtils.formatMinutes(preset)) },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "focus") {
                FocusCard {
                    ToggleRow(
                        title = "Allowed during Focus Mode",
                        subtitle = "Keep ${state.appName} available while a focus session blocks other apps.",
                        checked = state.allowedInFocus,
                        onChange = viewModel::setAllowedInFocus,
                    )
                }
            }
            item(key = "history") {
                FocusCard {
                    Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    BarChart(
                        values = state.history.map { it.totalMs },
                        labels = state.history.map { TimeUtils.formatDayShort(it.date) },
                        referenceLine = if (state.enabled) state.totalMinutes * TimeUtils.MINUTE_MS else null,
                        description = "Daily usage of ${state.appName} for the last 7 days",
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Average ${TimeUtils.formatDuration(if (state.history.isEmpty()) 0L else state.history.sumOf { it.totalMs } / state.history.size)} per day" +
                            if (state.enabled) " · dashed line = your limit" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "overrides") {
                FocusCard {
                    Text("Override history", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (overrides.isEmpty()) {
                        Text(
                            "No PIN overrides for this app. Nice.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        overrides.forEach { entry ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text(TimeUtils.formatDateTime(entry.unlockTimestamp), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    "+${entry.unlockDuration} min" + if (entry.unlockType == UnlockType.FOCUS_OVERRIDE) " (focus)" else "",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
