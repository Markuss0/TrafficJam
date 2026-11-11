package com.example.trafficjam.ui.map

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.border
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
    filterLabel: String,
    onFilterClick: () -> Unit,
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
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = colors.muted, style = MaterialTheme.typography.bodySmall)
            }
            // Filters and radius behind one small button instead of a row of chips and a big card.
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.panel2,
                onClick = onFilterClick,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Text(
                    filterLabel,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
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

enum class BannerTone { CALM, WARNING, DANGER, JAM }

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
        BannerTone.JAM -> colors.warning
    }
    val filled = tone == BannerTone.DANGER || tone == BannerTone.JAM
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (filled) stripe else colors.panel,
        contentColor = if (filled) Color.White else colors.text,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (filled) Color.White else stripe)
            )
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (text != null) {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (filled) Color.White.copy(alpha = 0.9f) else colors.muted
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

/** Orange pill for a jam ahead, e.g. "Stau auf A2 bei Gleisdorf · 14 Fahrer in 2 km". */
@Composable
internal fun JamPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.warning,
        contentColor = Color.White,
        shadowElevation = 4.dp,
        onClick = onClick,
        modifier = modifier
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}

/** Bottom pill: radio (green) and "Online gehen" / "Offline gehen" with a short hint. */
@Composable
internal fun MapBottomPill(
    radioOn: Boolean,
    onOpenRadio: (() -> Unit)?,
    online: Boolean,
    onlineEnabled: Boolean,
    onToggleOnline: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (onOpenRadio == null && onToggleOnline == null) return
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.panel,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(6.dp)) {
            if (onOpenRadio != null) {
                RoundMapButton(
                    icon = R.drawable.ic_cb_mic,
                    // Green radio button; a white ring shows that the radio is on.
                    background = colors.online,
                    tint = Color.White,
                    contentDescription = stringResource(R.string.map_radio_cd),
                    onClick = onOpenRadio,
                    modifier = if (radioOn) Modifier.border(3.dp, colors.online.copy(alpha = 0.35f), CircleShape) else Modifier
                )
            }
            if (onToggleOnline != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = onlineEnabled, onClick = onToggleOnline)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(if (online) R.string.map_stop_driving else R.string.map_start_driving),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (onlineEnabled) colors.text else colors.muted
                        )
                        Text(
                            stringResource(if (online) R.string.map_online_running_hint else R.string.map_online_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                            maxLines = 1
                        )
                    }
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (online) colors.online else colors.offline)
                    )
                }
            }
        }
    }
}

/** Filters and radius in one sheet, opened from the "Filter · 13 km" button. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(
    onlyOnline: Boolean,
    onlyStationary: Boolean,
    onlyChats: Boolean,
    showReports: Boolean,
    onToggleOnline: () -> Unit,
    onToggleStationary: () -> Unit,
    onToggleChats: () -> Unit,
    onToggleReports: () -> Unit,
    showRestAreas: Boolean,
    showTruckParking: Boolean,
    showFuel: Boolean,
    onToggleRestAreas: () -> Unit,
    onToggleTruckParking: () -> Unit,
    onToggleFuel: () -> Unit,
    showTraffic: Boolean,
    onToggleTraffic: () -> Unit,
    shownVehicles: Set<com.example.trafficjam.ui.components.VehicleType>,
    onToggleVehicle: (com.example.trafficjam.ui.components.VehicleType) -> Unit,
    radiusKm: Float,
    onlineCount: Int,
    offlineCount: Int,
    onRadiusChange: (Float) -> Unit,
    onRadiusChangeFinished: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(stringResource(R.string.map_filter_title), style = MaterialTheme.typography.titleMedium)
            FilterChipRow(
                onlyOnline = onlyOnline,
                onlyStationary = onlyStationary,
                onlyChats = onlyChats,
                showReports = showReports,
                onToggleOnline = onToggleOnline,
                onToggleStationary = onToggleStationary,
                onToggleChats = onToggleChats,
                onToggleReports = onToggleReports
            )
            Text(stringResource(R.string.filter_vehicles), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.trafficjam.ui.components.VehicleType.entries.forEach { type ->
                    MapChip(type.emoji + " " + stringResource(type.labelRes), type in shownVehicles) { onToggleVehicle(type) }
                }
            }
            Text(stringResource(R.string.filter_places), style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                MapChip("🌳 " + stringResource(R.string.filter_rest_areas), showRestAreas, onToggleRestAreas)
                MapChip("🚛 " + stringResource(R.string.filter_truck_parking), showTruckParking, onToggleTruckParking)
                MapChip("⛽ " + stringResource(R.string.filter_fuel), showFuel, onToggleFuel)
            }
            Text(stringResource(R.string.poi_source), color = colors.muted, style = MaterialTheme.typography.bodySmall)
            MapChip("🚦 " + stringResource(R.string.filter_traffic), showTraffic, onToggleTraffic)
            Text(stringResource(R.string.traffic_source), color = colors.muted, style = MaterialTheme.typography.bodySmall)
            RadiusCard(
                radiusKm = radiusKm,
                onlineCount = onlineCount,
                offlineCount = offlineCount,
                onRadiusChange = onRadiusChange,
                onRadiusChangeFinished = onRadiusChangeFinished
            )
        }
    }
}

/** Name and type of a place from OpenStreetMap, with the source. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PoiSheet(poi: com.example.trafficjam.model.poi.Poi, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    val type = poi.type
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(type.emoji, fontSize = 28.sp)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(poi.name ?: stringResource(type.labelRes), style = MaterialTheme.typography.titleMedium)
                    if (poi.name != null) Text(stringResource(type.labelRes), color = colors.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                stringResource(R.string.poi_source),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 14.dp)
            )
        }
    }
}
