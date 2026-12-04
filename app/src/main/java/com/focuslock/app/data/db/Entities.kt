package com.focuslock.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One row per launchable app on the device.
 * [appIconReference] stores the package name used to resolve the live icon from PackageManager
 * (icons are never copied into the database).
 */
@Entity(tableName = "apps")
data class AppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val appIconReference: String,
    val isSelected: Boolean = false,
    val dailyLimitMinutes: Int = DEFAULT_LIMIT_MINUTES,
    val isBlocked: Boolean = false,
    val allowedInFocus: Boolean = false,
    val isInstalled: Boolean = true,
    /** ISO date (yyyy-MM-dd) when this app first got a limit; used for the "time saved" estimate. */
    val limitSinceDate: String? = null,
) {
    companion object {
        const val DEFAULT_LIMIT_MINUTES = 30
    }
}

/** Foreground time of one app on one local calendar day. */
@Entity(
    tableName = "daily_usage",
    indices = [
        Index(value = ["packageName", "date"], unique = true),
        Index(value = ["date"]),
    ],
)
data class UsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    /** ISO local date, yyyy-MM-dd (sorts correctly as text). */
    val date: String,
    val totalUsageSeconds: Long,
)

/** Singleton row with security-sensitive and strict-mode state. */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val strictModeEnabled: Boolean = false,
    val strictModeStartedAt: Long = 0L,
    val strictModeEndsAt: Long = 0L,
    val strictAllowOverride: Boolean = false,
    /** PBKDF2 hash + salt, encrypted with an Android Keystore AES-GCM key. Never the PIN itself. */
    val pinHash: String? = null,
    val theme: String = ThemeMode.SYSTEM.name,
    val notificationEnabled: Boolean = true,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

/** Every successful PIN override is recorded here and shown in the app's history. */
@Entity(
    tableName = "unlock_history",
    indices = [Index(value = ["packageName"]), Index(value = ["unlockTimestamp"])],
)
data class UnlockHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val unlockTimestamp: Long,
    /** Override length in minutes. */
    val unlockDuration: Long,
    val unlockType: String,
)

/** Each time the block screen was shown (used for "blocked attempts" statistics). */
@Entity(tableName = "block_events", indices = [Index(value = ["timestamp"])])
data class BlockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val timestamp: Long,
    val reason: String,
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun from(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

object UnlockType {
    const val LIMIT_OVERRIDE = "PIN_LIMIT_OVERRIDE"
    const val FOCUS_OVERRIDE = "PIN_FOCUS_OVERRIDE"
}
