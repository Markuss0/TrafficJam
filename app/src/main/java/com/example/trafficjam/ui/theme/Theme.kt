package com.example.trafficjam.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun TrafficJamColors.toMaterial() = if (isDark) {
    darkColorScheme(
        primary = accent, onPrimary = Color.White,
        primaryContainer = accent.copy(alpha = 0.18f), onPrimaryContainer = text,
        secondary = muted, tertiary = warning,
        background = background, onBackground = text,
        surface = panel, onSurface = text,
        surfaceVariant = panel2, onSurfaceVariant = muted,
        surfaceContainerLow = panel, surfaceContainer = panel, surfaceContainerHigh = panel2,
        outline = line, outlineVariant = line,
        error = danger, onError = Color.White
    )
} else {
    lightColorScheme(
        primary = accent, onPrimary = Color.White,
        primaryContainer = accent.copy(alpha = 0.12f), onPrimaryContainer = text,
        secondary = muted, tertiary = warning,
        background = background, onBackground = text,
        surface = panel, onSurface = text,
        surfaceVariant = panel2, onSurfaceVariant = muted,
        surfaceContainerLow = panel, surfaceContainer = panel, surfaceContainerHigh = panel2,
        outline = line, outlineVariant = line,
        error = danger, onError = Color.White
    )
}

private val TrafficJamShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun TrafficJamTheme(
    // Dark with the system setting, and automatically between sunset and sunrise.
    darkTheme: Boolean = isSystemInDarkTheme() || rememberIsNight(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkTrafficJamColors else LightTrafficJamColors
    // Status and navigation bar icons follow the app (night mode can differ from the system setting).
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.window?.let { window ->
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }
    CompositionLocalProvider(LocalTrafficJamColors provides colors) {
        MaterialTheme(
            colorScheme = colors.toMaterial(),
            typography = Typography,
            shapes = TrafficJamShapes,
            content = content
        )
    }
}

object TrafficJamTheme {
    val colors: TrafficJamColors
        @Composable @ReadOnlyComposable get() = LocalTrafficJamColors.current
}
