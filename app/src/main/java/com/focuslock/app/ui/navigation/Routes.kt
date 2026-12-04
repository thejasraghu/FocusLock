package com.focuslock.app.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val PERMISSIONS_SETUP = "permissions_setup"
    const val CREATE_PIN = "create_pin"
    const val DASHBOARD = "dashboard"
    const val APPS = "apps"
    const val LIMIT = "limit/{pkg}"
    const val FOCUS = "focus"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val PERMISSIONS = "permissions"
    const val CHANGE_PIN = "change_pin"

    fun limit(packageName: String): String = "limit/${Uri.encode(packageName)}"
}

enum class TopLevelDestination(val route: String, val label: String, val icon: ImageVector) {
    DASHBOARD(Routes.DASHBOARD, "Today", Icons.Rounded.Dashboard),
    APPS(Routes.APPS, "Apps", Icons.Rounded.Apps),
    FOCUS(Routes.FOCUS, "Focus", Icons.Rounded.CenterFocusStrong),
    STATS(Routes.STATS, "Stats", Icons.Rounded.BarChart),
    SETTINGS(Routes.SETTINGS, "Settings", Icons.Rounded.Settings);

    companion object {
        val routes: Set<String> = entries.map { it.route }.toSet()
    }
}
