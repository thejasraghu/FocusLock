package com.focuslock.app.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.SystemClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Packages FocusLock must never block: emergency calling, the dialer/SMS apps, the home screen,
 * keyboards, system UI, Settings and permission dialogs. Keeping these available is both a safety
 * requirement and an Android accessibility-policy requirement.
 */
@Singleton
class SystemPackages @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private class Snapshot(val alwaysAllowed: Set<String>, val noise: Set<String>, val ignoredForTotals: Set<String>, val at: Long)

    @Volatile private var cached: Snapshot? = null

    private fun snapshot(): Snapshot {
        val now = SystemClock.elapsedRealtime()
        cached?.let { if (now - it.at < CACHE_MS) return it }

        val launchers = launcherPackages()
        val imes = inputMethodPackages()
        val allowed = HashSet<String>(STATIC_ALWAYS_ALLOWED).apply {
            add(context.packageName)
            addAll(launchers)
            addAll(imes)
            defaultDialer()?.let { add(it) }
            defaultSms()?.let { add(it) }
        }
        val noise = HashSet<String>(WINDOW_NOISE).apply { addAll(imes) }
        val ignored = HashSet<String>(WINDOW_NOISE).apply {
            add(context.packageName)
            addAll(launchers)
            addAll(imes)
        }
        return Snapshot(allowed, noise, ignored, now).also { cached = it }
    }

    /** Never blocked, never offered for limits. */
    fun alwaysAllowed(): Set<String> = snapshot().alwaysAllowed

    /** Windows from these packages (keyboard, status bar, system dialogs) don't change the foreground app. */
    fun isWindowNoise(packageName: String): Boolean = packageName in snapshot().noise

    /** Excluded from "total screen time" so the launcher and FocusLock itself don't inflate it. */
    fun ignoredForTotals(): Set<String> = snapshot().ignoredForTotals

    private fun launcherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return queryActivities(intent).mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun queryActivities(intent: Intent): List<ResolveInfo> = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            pm.queryIntentActivities(intent, 0)
        }
    }.getOrDefault(emptyList())

    private fun inputMethodPackages(): Set<String> = runCatching {
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.enabledInputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
    }.getOrDefault(emptySet())

    private fun defaultDialer(): String? = runCatching {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    }.getOrNull()

    private fun defaultSms(): String? = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()

    companion object {
        private const val CACHE_MS = 60_000L

        /** Overlays (status bar, system dialogs, permission prompts) that sit on top of the real app. */
        private val WINDOW_NOISE = setOf(
            "android",
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
        )

        val STATIC_ALWAYS_ALLOWED = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.android.cellbroadcastreceiver",
            "com.google.android.cellbroadcastreceiver",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.android.contacts",
            "com.google.android.contacts",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
        )
    }
}
