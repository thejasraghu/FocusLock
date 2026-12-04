package com.focuslock.app.notifications

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.focuslock.app.MainActivity
import com.focuslock.app.R
import com.focuslock.app.data.prefs.UserPrefs
import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.SettingsRepository
import com.focuslock.app.domain.TimeUtils
import com.focuslock.app.permissions.PermissionChecker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: UserPreferencesRepository,
    private val settingsRepository: SettingsRepository,
    private val permissionChecker: PermissionChecker,
) {

    fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CH_WARNINGS, "Time-left warnings", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "5 minutes and 1 minute left in a limited app"
                },
                NotificationChannel(CH_LIMITS, "Limits and locks", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Daily limit reached and app locked"
                },
                NotificationChannel(CH_DAILY, "Daily reset", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Limits reset at midnight"
                },
                NotificationChannel(CH_FOCUS, "Focus Mode", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Focus Mode started or ended"
                },
            ),
        )
    }

    suspend fun timeRemaining(packageName: String, label: String, minutesLeft: Int) {
        if (!allowed { it.notifyWarnings }) return
        val text = if (minutesLeft <= 1) "1 minute left today. $label will lock when time is up."
        else "$minutesLeft minutes left today. $label will lock when time is up."
        post(idFor(packageName, 1), CH_WARNINGS, "$label: $minutesLeft min left", text)
    }

    suspend fun limitReached(packageName: String, label: String, limitMinutes: Int) {
        if (!allowed { it.notifyLimitReached }) return
        post(
            idFor(packageName, 2), CH_LIMITS,
            "Daily limit reached: $label",
            "You've used your ${TimeUtils.formatMinutes(limitMinutes)} for today. It resets at midnight.",
        )
    }

    suspend fun appLocked(packageName: String, label: String, relock: Boolean) {
        if (!allowed { it.notifyLocked }) return
        val text = if (relock) "Your temporary unlock ended. $label is locked again until midnight."
        else "$label is now locked until your limits reset at midnight."
        post(idFor(packageName, 3), CH_LIMITS, if (relock) "$label re-locked" else "$label locked", text)
    }

    suspend fun dailyReset() {
        if (!allowed { it.notifyReset }) return
        post(ID_RESET, CH_DAILY, "New day, fresh limits", "Your daily app limits have been reset.")
    }

    suspend fun focusActivated(endsAt: Long) {
        if (!allowed { it.notifyFocus }) return
        post(ID_FOCUS, CH_FOCUS, "Focus Mode is on", "Only your allowed apps are available until ${TimeUtils.formatClock(endsAt)}.")
    }

    suspend fun focusEnded(early: Boolean) {
        if (!allowed { it.notifyFocus }) return
        post(ID_FOCUS, CH_FOCUS, "Focus Mode ended", if (early) "You ended Focus Mode early." else "Nice work — your focus session is complete.")
    }

    private suspend fun allowed(category: (UserPrefs) -> Boolean): Boolean =
        settingsRepository.get().notificationEnabled &&
            category(prefs.current()) &&
            permissionChecker.hasNotificationPermission()

    @SuppressLint("MissingPermission") // checked in allowed() via PermissionChecker
    private fun post(id: Int, channel: String, title: String, text: String) {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_focuslock)
            .setColor(BRAND_COLOR)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the post; nothing else to do.
        }
    }

    private fun idFor(packageName: String, kind: Int): Int = kind * 100_000 + (packageName.hashCode() and 0xFFFF)

    companion object {
        const val CH_WARNINGS = "usage_warnings"
        const val CH_LIMITS = "limits_and_locks"
        const val CH_DAILY = "daily_reset"
        const val CH_FOCUS = "focus_mode"
        private const val ID_RESET = 9_000_001
        private const val ID_FOCUS = 9_000_002
        private val BRAND_COLOR: Int = 0xFF5146E5.toInt()
    }
}
