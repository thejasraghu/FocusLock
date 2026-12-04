package com.focuslock.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AppEntity::class,
        UsageEntity::class,
        SettingsEntity::class,
        UnlockHistoryEntity::class,
        BlockEventEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun usageDao(): UsageDao
    abstract fun settingsDao(): SettingsDao
    abstract fun unlockHistoryDao(): UnlockHistoryDao
    abstract fun blockEventDao(): BlockEventDao

    companion object {
        const val NAME = "focuslock.db"
    }
}
