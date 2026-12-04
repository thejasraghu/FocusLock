@file:OptIn(ExperimentalMaterial3Api::class)

package com.focuslock.app.ui.screens.stats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.data.db.UnlockType
import com.focuslock.app.domain.DayTotal
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.ui.components.AppIcon
import com.focuslock.app.ui.components.BarChart
import com.focuslock.app.ui.components.CenteredLoading
import com.focuslock.app.ui.components.FocusCard
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.InfoBanner
import com.focuslock.app.ui.components.SectionHeader
import com.focuslock.app.ui.components.StatTile
import com.focuslock.app.ui.components.UsageBar
import com.focuslock.app.ui.components.listPadding
import com.focuslock.app.ui.theme.BrandBlue
import com.focuslock.app.ui.theme.BrandIndigo
import com.focuslock.app.ui.theme.DangerRed
import com.focuslock.app.ui.theme.SuccessGreen
import com.focuslock.app.ui.theme.WarningAmber
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StatisticsScreen(
    onOpenApp: (String) -> Unit,
    viewModel: StatisticsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val history by viewModel.appHistory.collectAsStateWithLifecycle()
    val overrides by viewModel.recentOverrides.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }

    FocusScaffold(title = "Statistics", topLevel = true) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.listPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "range") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    StatsRange.entries.forEachIndexed { index, range ->
                        SegmentedButton(
                            selected = state.range == range,
                            onClick = { viewModel.load(range) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = StatsRange.entries.size),
                        ) { Text(range.label) }
                    }
                }
            }
            if (!state.hasUsageAccess) {
                item(key = "no_access") {
                    InfoBanner(
                        icon = Icons.Rounded.Warning,
                        title = "Usage access is off",
                        body = "Statistics need Usage access. Turn it on in Settings > Permissions.",
                        color = WarningAmber,
                    )
                }
            }
            if (state.loading && state.days.isEmpty()) {
                item(key = "loading") { CenteredLoading(Modifier.height(240.dp)) }
            } else {
                item(key = "summary") { SummaryCard(state) }
                item(key = "chart") { ChartCard(state) }
                item(key = "insights") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile(
                            icon = Icons.Rounded.EmojiEvents,
                            label = "Est. time saved (7d · 30d: ${TimeUtils.formatDuration(state.timeSaved30d)})",
                            value = TimeUtils.formatDuration(state.timeSaved7d),
                            tint = SuccessGreen,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            icon = Icons.Rounded.Block,
                            label = "Blocked opens",
                            value = state.blockAttempts.toString(),
                            tint = DangerRed,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            icon = Icons.Rounded.LockOpen,
                            label = "PIN overrides",
                            value = state.overrides.toString(),
                            tint = WarningAmber,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                item(key = "top_header") { SectionHeader("Most used apps · ${state.range.label.lowercase()}") }
                if (state.topApps.isEmpty()) {
                    item(key = "top_empty") {
                        Text(
                            "No usage recorded for this period yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item(key = "top_card") {
                        FocusCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp, horizontal = 12.dp)) {
                            val max = state.topApps.maxOf { it.totalMs }.coerceAtLeast(1L)
                            state.topApps.forEach { app ->
                                val isOpen = expanded == app.packageName
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            expanded = if (isOpen) null else app.packageName
                                            if (!isOpen) viewModel.loadAppHistory(app.packageName)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AppIcon(app.packageName, size = 36.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row {
                                                Text(
                                                    app.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(TimeUtils.formatDuration(app.totalMs), style = MaterialTheme.typography.labelLarge)
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            UsageBar(
                                                fraction = app.totalMs.toFloat() / max.toFloat(),
                                                color = if (app.limitMinutes != null) BrandIndigo else BrandBlue.copy(alpha = 0.7f),
                                                height = 6.dp,
                                            )
                                            if (state.range == StatsRange.DAY) {
                                                val y = state.yesterdayByApp[app.packageName] ?: 0L
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    "Yesterday: ${TimeUtils.formatDuration(y)}" +
                                                        (app.limitMinutes?.let { " · limit ${TimeUtils.formatMinutes(it)}" } ?: ""),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            } else if (app.limitMinutes != null) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    "Limit ${TimeUtils.formatMinutes(app.limitMinutes)} / day",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Icon(
                                            if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (isOpen) "Hide history" else "Show history",
                                        )
                                    }
                                    AnimatedVisibility(visible = isOpen) {
                                        AppHistory(
                                            history = history[app.packageName],
                                            limitMinutes = app.limitMinutes,
                                            onConfigure = { onOpenApp(app.packageName) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "overrides_header") { SectionHeader("Override history") }
                item(key = "overrides") {
                    FocusCard {
                        if (overrides.isEmpty()) {
                            Text(
                                "No PIN overrides yet. Every override you make will appear here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            overrides.forEachIndexed { index, entry ->
                                if (index > 0) Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(entry.packageName, size = 32.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            state.labels[entry.packageName]
                                                ?: entry.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            TimeUtils.formatDateTime(entry.unlockTimestamp) +
                                                if (entry.unlockType == UnlockType.FOCUS_OVERRIDE) " · during Focus Mode" else " · daily limit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text("+${entry.unlockDuration} min", style = MaterialTheme.typography.labelLarge)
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
private fun SummaryCard(state: StatsState) {
    FocusCard {
        Text(
            when (state.range) {
                StatsRange.DAY -> "Screen time today"
                StatsRange.WEEK -> "Screen time · last 7 days"
                StatsRange.MONTH -> "Screen time · last 30 days"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(TimeUtils.formatDuration(state.totalMs), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.range != StatsRange.DAY) {
                Text(
                    "Avg ${TimeUtils.formatDuration(state.averageMs)} / day",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (state.previousTotalMs > 0L) {
                val change = ((state.totalMs - state.previousTotalMs).toDouble() / state.previousTotalMs * 100).roundToInt()
                val down = change <= 0
                val color = if (down) SuccessGreen else DangerRed
                Icon(
                    if (down) Icons.AutoMirrored.Rounded.TrendingDown else Icons.AutoMirrored.Rounded.TrendingUp,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "${abs(change)}% vs " + when (state.range) {
                        StatsRange.DAY -> "yesterday"
                        StatsRange.WEEK -> "previous week"
                        StatsRange.MONTH -> "previous 30 days"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                )
            }
        }
    }
}

@Composable
private fun ChartCard(state: StatsState) {
    if (state.range == StatsRange.DAY) return
    FocusCard {
        Text("Daily screen time", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        val labels = state.days.mapIndexed { index, day ->
            when (state.range) {
                StatsRange.WEEK -> TimeUtils.formatDayShort(day.date)
                else -> if (index % 5 == 0 || index == state.days.lastIndex) day.date.dayOfMonth.toString() else ""
            }
        }
        BarChart(
            values = state.days.map { it.totalMs },
            labels = labels,
            description = "Daily screen time for the selected period",
        )
    }
}

@Composable
private fun AppHistory(history: List<DayTotal>?, limitMinutes: Int?, onConfigure: () -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        if (history == null) {
            CenteredLoading(Modifier.height(120.dp))
        } else {
            BarChart(
                values = history.map { it.totalMs },
                labels = history.mapIndexed { i, d -> if (i % 2 == 1 || i == history.lastIndex) d.date.dayOfMonth.toString() else "" },
                chartHeight = 110.dp,
                referenceLine = limitMinutes?.let { it * TimeUtils.MINUTE_MS },
                description = "Last 14 days of usage",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Last 14 days" + if (limitMinutes != null) " · dashed line = limit" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onConfigure) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Limit settings")
                }
            }
        }
    }
}
