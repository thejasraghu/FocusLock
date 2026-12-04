package com.focuslock.app.data.repo

import com.focuslock.app.data.db.SettingsDao
import com.focuslock.app.data.db.SettingsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(
    private val dao: SettingsDao,
) {
    private val mutex = Mutex()

    val settings: Flow<SettingsEntity> = dao.observe().map { it ?: SettingsEntity() }.distinctUntilChanged()

    suspend fun get(): SettingsEntity = dao.get() ?: SettingsEntity()

    suspend fun update(transform: (SettingsEntity) -> SettingsEntity) {
        mutex.withLock {
            dao.put(transform(get()).copy(id = SettingsEntity.SINGLETON_ID))
        }
    }

    companion object {
        fun isFocusActive(settings: SettingsEntity, now: Long = System.currentTimeMillis()): Boolean =
            settings.strictModeEnabled && settings.strictModeEndsAt > now
    }
}
