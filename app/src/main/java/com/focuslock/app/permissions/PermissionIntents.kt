package com.focuslock.app.permissions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast

/** Deep links into the relevant Android settings screens, with safe fallbacks for OEM differences. */
object PermissionIntents {

    fun openUsageAccess(context: Context) {
        val specific = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
        if (!tryStart(context, specific)) tryStartOrToast(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    fun openAccessibility(context: Context) {
        tryStartOrToast(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (!tryStart(context, intent)) openAppDetails(context)
    }

    fun openBatteryOptimization(context: Context) {
        if (!tryStart(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) openAppDetails(context)
    }

    /** App info page: on Android 13+ the ⋮ menu here holds "Allow restricted settings" for sideloaded apps. */
    fun openAppDetails(context: Context) {
        tryStartOrToast(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:${context.packageName}")),
        )
    }

    val needsRestrictedSettingsHint: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun tryStartOrToast(context: Context, intent: Intent) {
        if (!tryStart(context, intent)) {
            Toast.makeText(context, "Couldn't open this settings screen on your device. Open Settings manually.", Toast.LENGTH_LONG).show()
        }
    }
}
