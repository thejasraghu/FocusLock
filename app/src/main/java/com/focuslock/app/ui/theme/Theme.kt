package com.focuslock.app.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focuslock.app.data.db.ThemeMode

private val LightColors = lightColorScheme(
    primary = BrandIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E1FF),
    onPrimaryContainer = Color(0xFF17106B),
    inversePrimary = BrandIndigoBright,
    secondary = BrandBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E8FA),
    onSecondaryContainer = Color(0xFF0B3558),
    tertiary = SuccessGreen,
    onTertiary = Color.White,
    background = CloudBackground,
    onBackground = Color(0xFF12152A),
    surface = CloudBackground,
    onSurface = Color(0xFF12152A),
    surfaceVariant = CloudHighest,
    onSurfaceVariant = Color(0xFF4A4F66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBFE),
    surfaceContainer = Color.White,
    surfaceContainerHigh = CloudHigh,
    surfaceContainerHighest = CloudHighest,
    outline = Color(0xFFC3C6D6),
    outlineVariant = Color(0xFFDDE0EA),
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFE2E2),
    onErrorContainer = Color(0xFF7A1010),
)

private val DarkColors = darkColorScheme(
    primary = BrandIndigoBright,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B2675),
    onPrimaryContainer = Color(0xFFE3E0FF),
    inversePrimary = BrandIndigo,
    secondary = Color(0xFF5AA2E8),
    onSecondary = Color(0xFF00213D),
    secondaryContainer = Color(0xFF13324F),
    onSecondaryContainer = Color(0xFFCFE5FA),
    tertiary = SuccessGreen,
    onTertiary = Color(0xFF00210C),
    background = BrandNavy,
    onBackground = Color(0xFFE8EAF5),
    surface = BrandNavy,
    onSurface = Color(0xFFE8EAF5),
    surfaceVariant = NavyHighest,
    onSurfaceVariant = Color(0xFFA5ABC6),
    surfaceContainerLowest = NavyLowest,
    surfaceContainerLow = NavyLow,
    surfaceContainer = NavyContainer,
    surfaceContainerHigh = NavyHigh,
    surfaceContainerHighest = NavyHighest,
    outline = Color(0xFF3A4160),
    outlineVariant = Color(0xFF2A3150),
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFF4A1414),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val FocusShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun isAppInDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun FocusLockTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = isAppInDarkTheme(themeMode)
    val activity = LocalContext.current as? Activity
    LaunchedEffect(dark, activity) {
        // Keep status/navigation bar icons readable when the in-app theme differs from the system's.
        (activity as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = FocusTypography,
        shapes = FocusShapes,
        content = content,
    )
}
