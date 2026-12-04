@file:OptIn(ExperimentalMaterial3Api::class)

package com.focuslock.app.ui.screens.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.ui.components.AppIcon
import com.focuslock.app.ui.components.CenteredLoading
import com.focuslock.app.ui.components.EmptyState
import com.focuslock.app.ui.components.FocusScaffold
import com.focuslock.app.ui.components.listPadding
import kotlinx.coroutines.launch

@Composable
fun InstalledAppsScreen(
    onConfigure: (String) -> Unit,
    viewModel: InstalledAppsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmSelectAll by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    FocusScaffold(
        title = "Apps",
        topLevel = true,
        snackbarHostState = snackbar,
        actions = {
            TextButton(onClick = { confirmSelectAll = true }, enabled = state.visible.isNotEmpty()) { Text("Select all") }
            TextButton(onClick = { confirmClear = true }, enabled = state.selectedCount > 0) { Text("Clear") }
        },
    ) { padding ->
        if (state.syncing) {
            CenteredLoading(Modifier.padding(padding))
        } else LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.listPadding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
            }
            item(key = "filters") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = filter == AppFilter.ALL,
                        onClick = { viewModel.setFilter(AppFilter.ALL) },
                        label = { Text("All (${state.all.size})") },
                    )
                    FilterChip(
                        selected = filter == AppFilter.LIMITED,
                        onClick = { viewModel.setFilter(AppFilter.LIMITED) },
                        label = { Text("Limited (${state.selectedCount})") },
                    )
                }
            }
            if (state.visible.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.Apps,
                        title = if (filter == AppFilter.LIMITED) "No limited apps yet" else "No apps found",
                        body = if (filter == AppFilter.LIMITED) "Tick the apps you want to limit from the All list."
                        else "Try a different search.",
                    )
                }
            }
            items(state.visible, key = { it.packageName }) { app ->
                AppRow(
                    app = app,
                    onToggle = {
                        viewModel.toggle(app)
                        if (!app.isSelected) {
                            scope.launch {
                                snackbar.showSnackbar("${app.appName} limited to ${TimeUtils.formatMinutes(app.dailyLimitMinutes)} a day. Tap ✎ to change.")
                            }
                        }
                    },
                    onConfigure = { onConfigure(app.packageName) },
                )
            }
        }
    }

    if (confirmSelectAll) {
        val count = state.visible.count { !it.isSelected }
        AlertDialog(
            onDismissRequest = { confirmSelectAll = false },
            title = { Text("Limit $count apps?") },
            text = { Text("Every app in the current list gets its own daily limit (default 30 minutes). You can fine-tune each one afterwards.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.selectAll(state.visible)
                    confirmSelectAll = false
                }) { Text("Limit all") }
            },
            dismissButton = { TextButton(onClick = { confirmSelectAll = false }) { Text("Cancel") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Remove all limits?") },
            text = { Text("${state.selectedCount} apps will no longer be limited or blocked.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAll()
                    confirmClear = false
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AppRow(app: AppEntity, onToggle: () -> Unit, onConfigure: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.packageName, size = 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (app.isSelected) "Limit: ${TimeUtils.formatMinutes(app.dailyLimitMinutes)} per day" else app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = if (app.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onConfigure) {
            Icon(Icons.Rounded.Edit, contentDescription = "Set limit for ${app.appName}")
        }
        Checkbox(checked = app.isSelected, onCheckedChange = { onToggle() })
    }
}
