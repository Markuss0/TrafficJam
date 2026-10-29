package com.example.trafficjam.ui.map

import com.example.trafficjam.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.ui.components.Avatar
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.theme.OverpassMono
import com.example.trafficjam.ui.theme.TrafficJamTheme

@Composable
internal fun MapTopBar(
    title: String,
    subtitle: String,
    ownUserId: String,
    ownName: String,
    ownVisible: Boolean,
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.panel,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, color = colors.muted, style = MaterialTheme.typography.bodySmall)
            }
            Avatar(
                ownUserId,
                ownName,
                size = 42.dp,
                online = ownVisible,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onAvatarClick)
            )
        }
    }
}

@Composable
internal fun FilterChipRow(
    onlyOnline: Boolean,
    onlyStationary: Boolean,
    onlyChats: Boolean,
    showReports: Boolean,
    onToggleOnline: () -> Unit,
    onToggleStationary: () -> Unit,
    onToggleChats: () -> Unit,
    onToggleReports: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.horizontalScroll(rememberScrollState())
    ) {
        MapChip(stringResource(R.string.filter_online), onlyOnline, onToggleOnline)
        MapChip(stringResource(R.string.filter_reports), showReports, onToggleReports)
        MapChip(stringResource(R.string.filter_stationary), onlyStationary, onToggleStationary)
        MapChip(stringResource(R.string.filter_chats), onlyChats, onToggleChats)
    }
}

@Composable
private fun MapChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) colors.accent else colors.panel,
        contentColor = if (selected) Color.White else colors.text,
        border = if (selected) null else BorderStroke(1.dp, colors.line),
        shadowElevation = 3.dp,
        onClick = onClick
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

enum class BannerTone { CALM, WARNING, DANGER }

@Composable
internal fun MapBanner(
    title: String,
    text: String?,
    tone: BannerTone,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val colors = TrafficJamTheme.colors
    val stripe = when (tone) {
        BannerTone.CALM -> colors.online
        BannerTone.WARNING -> colors.warning
        BannerTone.DANGER -> colors.danger
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (tone == BannerTone.DANGER) colors.danger else colors.panel,
        contentColor = if (tone == BannerTone.DANGER) Color.White else colors.text,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (tone == BannerTone.DANGER) Color.White else stripe)
            )
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (text != null) {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tone == BannerTone.DANGER) Color.White.copy(alpha = 0.9f) else colors.muted
                    )
                }
            }
            action?.invoke()
        }
    }
}

@Composable
internal fun RadiusCard(
    radiusKm: Float,
    onlineCount: Int,
    offlineCount: Int,
    onRadiusChange: (Float) -> Unit,
    onRadiusChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.panel,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.radius_label), color = colors.muted, style = MaterialTheme.typography.labelSmall)
                    Text(
                        stringResource(R.string.radius_counts, onlineCount, offlineCount),
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    "${radiusKm.toInt()} km",
                    color = colors.accent,
                    fontFamily = OverpassMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 30.sp
                )
            }
            Slider(
                value = radiusKm,
                onValueChange = onRadiusChange,
                onValueChangeFinished = onRadiusChangeFinished,
                valueRange = 1f..50f,
                steps = 48,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.panel2,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
internal fun RoundMapButton(
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = TrafficJamTheme.colors.panel,
    tint: Color = TrafficJamTheme.colors.accent,
    size: Dp = 48.dp,
    contentDescription: String? = null
) {
    Surface(
        shape = CircleShape,
        color = background,
        shadowElevation = 6.dp,
        onClick = onClick,
        modifier = modifier
            .size(size)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
    ) {
        Box(contentAlignment = Alignment.Center) { TjIcon(icon, tint) }
    }
}

@Composable
internal fun SmallMapButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.panel,
        contentColor = if (enabled) colors.text else colors.muted,
        shadowElevation = 6.dp,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}
