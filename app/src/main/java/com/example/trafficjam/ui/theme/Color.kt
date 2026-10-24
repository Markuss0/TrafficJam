package com.example.trafficjam.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors of the Traffic Jam design. Read them with `TrafficJamTheme.colors`. */
@Immutable
data class TrafficJamColors(
    val background: Color,
    val panel: Color,
    val panel2: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val online: Color,
    val offline: Color,
    val warning: Color,
    val danger: Color,
    val isDark: Boolean
)

val LightTrafficJamColors = TrafficJamColors(
    background = Color(0xFFF4F6F9),
    panel = Color(0xFFFFFFFF),
    panel2 = Color(0xFFEEF1F6),
    line = Color(0xFFDDE2EA),
    text = Color(0xFF1B2230),
    muted = Color(0xFF667085),
    accent = Color(0xFF1F6FEB),
    online = Color(0xFF1FAE5B),
    offline = Color(0xFFA3ABB9),
    warning = Color(0xFFE8590C),
    danger = Color(0xFFD92D20),
    isDark = false
)

val DarkTrafficJamColors = TrafficJamColors(
    background = Color(0xFF12161E),
    panel = Color(0xFF1C222D),
    panel2 = Color(0xFF262D3A),
    line = Color(0xFF323B4B),
    text = Color(0xFFEEF1F7),
    muted = Color(0xFF9AA4B8),
    accent = Color(0xFF5B9DFF),
    online = Color(0xFF3DDC84),
    offline = Color(0xFF6B7487),
    warning = Color(0xFFFF8A4C),
    danger = Color(0xFFFF6B5E),
    isDark = true
)

/** Marker and avatar colors; each user gets a stable one (see [avatarColorFor]). */
val AvatarPalette = listOf(
    Color(0xFFE8590C), Color(0xFF7048E8), Color(0xFF0CA678), Color(0xFFD6336C), Color(0xFF1971C2),
    Color(0xFFF08C00), Color(0xFF5C940D), Color(0xFFC2255C), Color(0xFF0B7285), Color(0xFF862E9C)
)

/** Game tile colors in the game picker. */
val GameBlue = Color(0xFF1F6FEB)
val GamePurple = Color(0xFF7048E8)
val GameOrange = Color(0xFFE8590C)
val GameGreen = Color(0xFF0CA678)

fun avatarColorFor(userId: String): Color =
    AvatarPalette[Math.floorMod(userId.hashCode(), AvatarPalette.size)]

internal val LocalTrafficJamColors = staticCompositionLocalOf { LightTrafficJamColors }
