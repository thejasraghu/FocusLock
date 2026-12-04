package com.focuslock.app.ui.screens.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.data.repo.AppRepository
import com.focuslock.app.system.SystemPackages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AppFilter { ALL, LIMITED }

data class InstalledAppsState(
    val syncing: Boolean = true,
    val all: List<AppEntity> = emptyList(),
    val visible: List<AppEntity> = emptyList(),
    val selectedCount: Int = 0,
)

@HiltViewModel
class InstalledAppsViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val systemPackages: SystemPackages,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _filter = MutableStateFlow(AppFilter.ALL)
    val filter: StateFlow<AppFilter> = _filter.asStateFlow()
    private val syncing = MutableStateFlow(true)

    val state: StateFlow<InstalledAppsState> = combine(
        appRepository.installedApps,
        _query,
        _filter,
        syncing,
    ) { apps, q, f, isSyncing ->
        val essentials = systemPackages.alwaysAllowed()
        val controllable = apps.filter { it.packageName !in essentials }
        val needle = q.trim()
        val visible = controllable
            .filter { f == AppFilter.ALL || it.isSelected }
            .filter { needle.isEmpty() || it.appName.contains(needle, ignoreCase = true) || it.packageName.contains(needle, ignoreCase = true) }
        InstalledAppsState(
            syncing = isSyncing && apps.isEmpty(),
            all = controllable,
            visible = visible,
            selectedCount = controllable.count { it.isSelected },
        )
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InstalledAppsState())

    init {
        viewModelScope.launch {
            runCatching { appRepository.syncInstalledApps() }
            syncing.value = false
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setFilter(value: AppFilter) {
        _filter.value = value
    }

    fun toggle(app: AppEntity) {
        viewModelScope.launch { appRepository.setSelected(listOf(app.packageName), !app.isSelected) }
    }

    fun selectAll(apps: List<AppEntity>) {
        viewModelScope.launch { appRepository.setSelected(apps.map { it.packageName }, true) }
    }

    fun clearAll() {
        viewModelScope.launch { appRepository.setSelected(state.value.all.map { it.packageName }, false) }
    }
}
