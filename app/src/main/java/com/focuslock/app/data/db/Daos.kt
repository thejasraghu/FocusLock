package com.focuslock.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM apps WHERE isInstalled = 1 ORDER BY appName COLLATE NOCASE")
    fun observeInstalled(): Flow<List<AppEntity>>

    @Query("SELECT * FROM apps WHERE isSelected = 1 AND isInstalled = 1 ORDER BY appName COLLATE NOCASE")
    fun observeSelected(): Flow<List<AppEntity>>

    @Query("SELECT * FROM apps WHERE isSelected = 1 AND isInstalled = 1")
    suspend fun getSelected(): List<AppEntity>

    @Query("SELECT * FROM apps")
    suspend fun getAll(): List<AppEntity>

    @Query("SELECT * FROM apps WHERE packageName = :packageName LIMIT 1")
    suspend fun get(packageName: String): AppEntity?

    @Query("SELECT * FROM apps WHERE packageName = :packageName LIMIT 1")
    fun observe(packageName: String): Flow<AppEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(apps: List<AppEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: AppEntity)

    @Update
    suspend fun update(app: AppEntity)

    @Update
    suspend fun updateAll(apps: List<AppEntity>)

    @Query("UPDATE apps SET isBlocked = :blocked WHERE packageName = :packageName")
    suspend fun setBlocked(packageName: String, blocked: Boolean)

    @Query("UPDATE apps SET isBlocked = 0")
    suspend fun clearBlocked()
}

@Dao
abstract class UsageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(rows: List<UsageEntity>)

    @Query("DELETE FROM daily_usage WHERE date = :date")
    abstract suspend fun deleteDate(date: String)

    /** Atomically replaces all rows of one day with a fresh snapshot. */
    @Transaction
    open suspend fun replaceDate(date: String, rows: List<UsageEntity>) {
        deleteDate(date)
        if (rows.isNotEmpty()) insertAll(rows)
    }

    @Query("SELECT * FROM daily_usage WHERE date BETWEEN :from AND :to")
    abstract suspend fun between(from: String, to: String): List<UsageEntity>

    @Query("SELECT * FROM daily_usage WHERE packageName = :packageName AND date BETWEEN :from AND :to ORDER BY date")
    abstract suspend fun forPackageBetween(packageName: String, from: String, to: String): List<UsageEntity>

    @Query("SELECT DISTINCT date FROM daily_usage WHERE date BETWEEN :from AND :to")
    abstract suspend fun datesWithData(from: String, to: String): List<String>

    @Query("SELECT COUNT(*) FROM daily_usage WHERE date = :date")
    abstract suspend fun countForDate(date: String): Int

    @Query("DELETE FROM daily_usage WHERE date < :before")
    abstract suspend fun deleteBefore(before: String)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1 LIMIT 1")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1 LIMIT 1")
    suspend fun get(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(settings: SettingsEntity)
}

@Dao
interface UnlockHistoryDao {
    @Insert
    suspend fun insert(entry: UnlockHistoryEntity): Long

    @Query("SELECT * FROM unlock_history WHERE packageName = :packageName ORDER BY unlockTimestamp DESC LIMIT 1")
    suspend fun latestFor(packageName: String): UnlockHistoryEntity?

    @Query("SELECT COUNT(*) FROM unlock_history WHERE unlockTimestamp >= :from AND unlockTimestamp < :to")
    suspend fun countBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM unlock_history WHERE unlockTimestamp >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    @Query("SELECT * FROM unlock_history ORDER BY unlockTimestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<UnlockHistoryEntity>>

    @Query("SELECT * FROM unlock_history WHERE packageName = :packageName ORDER BY unlockTimestamp DESC LIMIT :limit")
    fun observeForPackage(packageName: String, limit: Int): Flow<List<UnlockHistoryEntity>>
}

@Dao
interface BlockEventDao {
    @Insert
    suspend fun insert(event: BlockEventEntity)

    @Query("SELECT COUNT(*) FROM block_events WHERE timestamp >= :from AND timestamp < :to")
    suspend fun countBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM block_events WHERE timestamp >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    @Query("DELETE FROM block_events WHERE timestamp < :before")
    suspend fun deleteBefore(before: Long)
}
