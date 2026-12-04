package com.focuslock.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.focuslock.app.ui.components.PinGate
import com.focuslock.app.ui.screens.apps.InstalledAppsScreen
import com.focuslock.app.ui.screens.dashboard.DashboardScreen
import com.focuslock.app.ui.screens.focus.FocusModeScreen
import com.focuslock.app.ui.screens.limit.AppLimitScreen
import com.focuslock.app.ui.screens.onboarding.OnboardingScreen
import com.focuslock.app.ui.screens.permissions.PermissionsScreen
import com.focuslock.app.ui.screens.pin.CreatePinScreen
import com.focuslock.app.ui.screens.settings.SettingsScreen
import com.focuslock.app.ui.screens.splash.SplashScreen
import com.focuslock.app.ui.screens.stats.StatisticsScreen

@Composable
fun FocusLockNavHost(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in TopLevelDestination.routes

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    TopLevelDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { navController.navigateTopLevel(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(180)) },
        ) {
            composable(Routes.SPLASH) {
                SplashScreen(onFinished = { destination ->
                    navController.navigate(destination) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                })
            }
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onGetStarted = { navController.navigate(Routes.PERMISSIONS_SETUP) })
            }
            composable(Routes.PERMISSIONS_SETUP) {
                PermissionsScreen(
                    setupMode = true,
                    onContinue = { navController.navigate(Routes.CREATE_PIN) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.CREATE_PIN) {
                CreatePinScreen(
                    setup = true,
                    onDone = {
                        navController.navigate(Routes.DASHBOARD) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onOpenApps = { navController.navigateTopLevel(Routes.APPS) },
                    onOpenFocus = { navController.navigateTopLevel(Routes.FOCUS) },
                    onOpenStats = { navController.navigateTopLevel(Routes.STATS) },
                    onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    onOpenApp = { pkg -> navController.navigate(Routes.limit(pkg)) },
                )
            }
            composable(Routes.APPS) {
                PinGate(
                    title = "Enter PIN to manage limits",
                    subtitle = "Changing restrictions needs your FocusLock PIN.",
                    onCancel = { navController.popBackStack() },
                ) {
                    InstalledAppsScreen(onConfigure = { pkg -> navController.navigate(Routes.limit(pkg)) })
                }
            }
            composable(
                route = Routes.LIMIT,
                arguments = listOf(navArgument("pkg") { type = NavType.StringType }),
            ) {
                PinGate(
                    title = "Enter PIN to change this limit",
                    subtitle = "Changing restrictions needs your FocusLock PIN.",
                    onCancel = { navController.popBackStack() },
                ) {
                    AppLimitScreen(onBack = { navController.popBackStack() })
                }
            }
            composable(Routes.FOCUS) {
                FocusModeScreen()
            }
            composable(Routes.STATS) {
                StatisticsScreen(onOpenApp = { pkg -> navController.navigate(Routes.limit(pkg)) })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    onChangePin = { navController.navigate(Routes.CHANGE_PIN) },
                )
            }
            composable(Routes.PERMISSIONS) {
                PermissionsScreen(
                    setupMode = false,
                    onContinue = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.CHANGE_PIN) {
                PinGate(
                    title = "Enter your current PIN",
                    subtitle = "Confirm it's you before choosing a new PIN.",
                    onCancel = { navController.popBackStack() },
                    alwaysRequire = true,
                ) {
                    CreatePinScreen(
                        setup = false,
                        onDone = { navController.popBackStack() },
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(Routes.DASHBOARD) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
