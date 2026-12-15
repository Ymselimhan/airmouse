package com.airmouse.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography

// Custom color palette — dark OLED-friendly theme with cyan accent
val AirMouseColors = ColorScheme(
    primary = Color(0xFF00D2FF),          // Cyan accent
    onPrimary = Color(0xFF003544),
    primaryContainer = Color(0xFF004D64),
    onPrimaryContainer = Color(0xFF97EEFF),
    secondary = Color(0xFF4FC3F7),        // Light blue
    onSecondary = Color(0xFF003547),
    secondaryContainer = Color(0xFF004D65),
    onSecondaryContainer = Color(0xFFBFE9FF),
    tertiary = Color(0xFF00E676),         // Green for "connected"
    onTertiary = Color(0xFF003919),
    error = Color(0xFFFF5252),            // Red for errors
    onError = Color(0xFF690005),
    background = Color.Black,             // Pure black OLED
    onBackground = Color(0xFFE1E3E5),
    onSurface = Color(0xFFE1E3E5),
    surfaceContainer = Color(0xFF1A1A2E), // Dark blue-tinted surface
    onSurfaceVariant = Color(0xFFC0C8CD),
)

@Composable
fun AirMouseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AirMouseColors,
        typography = Typography(),
        content = content
    )
}
