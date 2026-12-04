package com.focuslock.app.data.repo

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import com.focuslock.app.data.db.AppDao
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.domain.TimeUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appDao: AppDao,
) {
    private val pm: PackageManager get() = context.packageManager
    private val syncMutex = Mutex()
    private val labelCache = ConcurrentHashMap<String, String>()
    private val launchableCache = ConcurrentHashMap<String, Boolean>()

    val installedApps: Flow<List<AppEntity>> = appDao.observeInstalled()
    val selectedApps: Flow<List<AppEntity>> = appDao.observeSelected()

    fun observe(packageName: String): Flow<AppEntity?> = appDao.observe(packageName)

    suspend fun get(packageName: String): AppEntity? = appDao.get(packageName)
    suspend fun getAll(): List<AppEntity> = appDao.getAll()
    suspend fun getSelected(): List<AppEntity> = appDao.getSelected()

    /** All apps that have a launcher icon (what the user thinks of as "installed apps"). */
    @Suppress("DEPRECATION")
    fun queryLaunchableApps(): List<Pair<String, String>> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            pm.queryIntentActivities(intent, 0)
        }
        return infos.asSequence()
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                pkg to info.loadLabel(pm).toString()
            }
            .filter { it.first != context.packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
            .toList()
    }

    /** Mirrors the installed launchable apps into Room: inserts new apps, renames, flags uninstalled ones. */
    suspend fun syncInstalledApps() = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val installed = queryLaunchableApps()
            val installedMap = installed.toMap()
            installedMap.forEach { (pkg, label) -> labelCache[pkg] = label }
            launchableCache.clear()

            val existing = appDao.getAll().associateBy { it.packageName }
            val fresh = installed
                .filter { (pkg, _) -> pkg !in existing }
                .map { (pkg, label) -> AppEntity(packageName = pkg, appName = label, appIconReference = pkg) }
            if (fresh.isNotEmpty()) appDao.insertIgnore(fresh)

            val changed = existing.values.mapNotNull { entity ->
                val label = installedMap[entity.packageName]
                when {
                    label == null && entity.isInstalled -> entity.copy(isInstalled = false, isBlocked = false)
                    label != null && (!entity.isInstalled || entity.appName != label) ->
                        entity.copy(isInstalled = true, appName = label)
                    else -> null
                }
            }
            if (changed.isNotEmpty()) appDao.updateAll(changed)
        }
    }

    suspend fun setSelected(packages: Collection<String>, selected: Boolean) = withContext(Dispatchers.IO) {
        val wanted = packages.toHashSet()
        val today = TimeUtils.todayKey()
        val updates = appDao.getAll()
            .filter { it.packageName in wanted && it.isSelected != selected }
            .map {
                it.copy(
                    isSelected = selected,
                    limitSinceDate = if (selected) it.limitSinceDate ?: today else it.limitSinceDate,
                    isBlocked = if (selected) it.isBlocked else false,
                )
            }
        if (updates.isNotEmpty()) appDao.updateAll(updates)
    }

    suspend fun saveLimit(packageName: String, minutes: Int, selected: Boolean, allowedInFocus: Boolean) =
        withContext(Dispatchers.IO) {
            val today = TimeUtils.todayKey()
            val current = appDao.get(packageName) ?: AppEntity(
                packageName = packageName,
                appName = labelFor(packageName),
                appIconReference = packageName,
            )
            appDao.upsert(
                current.copy(
                    dailyLimitMinutes = minutes.coerceIn(1, 24 * 60),
                    isSelected = selected,
                    allowedInFocus = allowedInFocus,
                    limitSinceDate = if (selected) current.limitSinceDate ?: today else current.limitSinceDate,
                    isBlocked = if (selected) current.isBlocked else false,
                ),
            )
        }

    suspend fun setFocusAllowed(allowed: Set<String>) = withContext(Dispatchers.IO) {
        val updates = appDao.getAll()
            .filter { (it.packageName in allowed) != it.allowedInFocus }
            .map { it.copy(allowedInFocus = it.packageName in allowed) }
        if (updates.isNotEmpty()) appDao.updateAll(updates)
    }

    suspend fun setBlocked(packageName: String, blocked: Boolean) = appDao.setBlocked(packageName, blocked)

    suspend fun clearBlocked() = appDao.clearBlocked()

    /** Keeps the isBlocked column in sync with today's usage (used by dashboard counters). */
    suspend fun refreshBlockedFlags(todayUsageMs: Map<String, Long>) = withContext(Dispatchers.IO) {
        val updates = appDao.getSelected().mapNotNull { app ->
            val blocked = (todayUsageMs[app.packageName] ?: 0L) >= app.dailyLimitMinutes * TimeUtils.MINUTE_MS
            if (blocked != app.isBlocked) app.copy(isBlocked = blocked) else null
        }
        if (updates.isNotEmpty()) appDao.updateAll(updates)
    }

    fun labelFor(packageName: String): String = labelCache.getOrPut(packageName) {
        runCatching { pm.getApplicationLabel(appInfo(packageName)).toString() }.getOrDefault(packageName)
    }

    fun isLaunchable(packageName: String): Boolean = launchableCache.getOrPut(packageName) {
        runCatching { pm.getLaunchIntentForPackage(packageName) != null }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun appInfo(packageName: String): ApplicationInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            pm.getApplicationInfo(packageName, 0)
        }
}
