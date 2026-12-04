package com.focuslock.app.ui.theme

import androidx.compose.ui.graphics.Color

// Brand palette
val BrandIndigo = Color(0xFF5146E5)
val BrandIndigoBright = Color(0xFF7068FF)
val BrandBlue = Color(0xFF3182CE)
val BrandNavy = Color(0xFF101426)

// Status colours
val SuccessGreen = Color(0xFF22C55E)
val WarningAmber = Color(0xFFF59E0B)
val DangerRed = Color(0xFFEF4444)

// Dark surfaces (tinted navy)
val NavyLowest = Color(0xFF0B0E1C)
val NavyLow = Color(0xFF141933)
val NavyContainer = Color(0xFF181D35)
val NavyHigh = Color(0xFF20263F)
val NavyHighest = Color(0xFF2A3150)

// Light surfaces
val CloudBackground = Color(0xFFF6F7FB)
val CloudHigh = Color(0xFFEEF0F7)
val CloudHighest = Color(0xFFE6E8F2)

/** Green → amber → red as an app approaches its limit. */
fun usageColor(fraction: Float): Color = when {
    fraction >= 1f -> DangerRed
    fraction >= 0.8f -> WarningAmber
    else -> SuccessGreen
}
