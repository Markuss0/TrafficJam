package com.example.trafficjam.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.ui.theme.Overpass
import com.example.trafficjam.ui.theme.TrafficJamTheme
import com.example.trafficjam.ui.theme.avatarColorFor
import kotlin.math.roundToInt

/** "Anna Berg" -> "AB", "stauheld" -> "ST". */
fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("[\\s_.-]+")).filter { it.isNotEmpty() }
    val initials = when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}"
        words.size == 1 -> words[0].take(2)
        else -> "?"
    }
    return initials.uppercase()
}

/** Approximate distance with the decimal sign of the app language: "350 m", "1,2 km" / "1.2 km", "12 km". */
fun formatDistance(meters: Int, locale: java.util.Locale = java.util.Locale.getDefault()): String = when {
    meters < 1_000 -> "$meters m"
    meters < 10_000 -> "${(meters / 100.0).roundToInt() / 10}" +
        java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator +
        "${(meters / 100.0).roundToInt() % 10} km"
    else -> "${(meters / 1_000.0).roundToInt()} km"
}

@Composable
fun Avatar(
    userId: String,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    online: Boolean? = null,
    ring: Boolean = false,
    color: Color = avatarColorFor(userId)
) {
    val colors = TrafficJamTheme.colors
    Box(modifier.size(size)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .then(if (ring) Modifier.border(2.dp, colors.accent, CircleShape).padding(3.dp) else Modifier)
                .clip(CircleShape)
                .background(color)
        ) {
            Text(
                initialsOf(name),
                color = Color.White,
                fontFamily = Overpass,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.36f).sp
            )
        }
        if (online != null) {
            val dotSize = (size * 0.28f).coerceAtLeast(10.dp)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(colors.panel)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (online) colors.online else colors.offline)
            )
        }
    }
}

/** Small round counter, e.g. unread messages. */
@Composable
fun CountBadge(count: Int, color: Color, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .padding(horizontal = 6.dp)
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontFamily = Overpass,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}

/** White (dark: dark grey) rounded card with a soft shadow. */
@Composable
fun PanelCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    shadow: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = shape,
        color = TrafficJamTheme.colors.panel,
        contentColor = TrafficJamTheme.colors.text,
        shadowElevation = shadow,
        modifier = modifier
    ) {
        Column(content = content)
    }
}

@Composable
fun TjIcon(@DrawableRes icon: Int, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = modifier.size(size))
}
