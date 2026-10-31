package com.example.trafficjam.ui.jam

import com.example.trafficjam.R
import androidx.compose.ui.res.stringResource
import android.content.res.Resources
import android.content.Context
import android.location.Geocoder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.ui.components.Avatar
import com.example.trafficjam.ui.components.formatDistance
import com.example.trafficjam.ui.theme.OverpassMono
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Road (may be null) and place of a jam from the phone's geocoder. */
private data class JamPlace(val road: String?, val place: String)

private val placeNames = HashMap<String, JamPlace>()

@Composable
private fun rememberJamPlaceData(group: JamGroup): JamPlace? {
    val context = LocalContext.current
    val key = "${group.centerLatitude},${group.centerLongitude}"
    var found by remember(key) { mutableStateOf(placeNames[key]) }
    LaunchedEffect(key) {
        if (placeNames.containsKey(key)) return@LaunchedEffect
        lookUpPlace(context, group.centerLatitude, group.centerLongitude)?.let {
            placeNames[key] = it
            found = it
        }
    }
    return found
}

/** Jam name with the place from the phone's geocoder, e.g. "Stau auf A2 bei Gleisdorf". */
@Composable
fun rememberJamName(group: JamGroup): String {
    val place = rememberJamPlaceData(group) ?: return stringResource(R.string.jam_name_generic)
    return if (place.road != null) stringResource(R.string.jam_name_road_place, place.road, place.place)
    else stringResource(R.string.jam_name_place, place.place)
}

/** Only the place part, e.g. "auf A2 bei Gleisdorf" (empty while unknown). */
@Composable
fun rememberJamPlace(group: JamGroup): String {
    val place = rememberJamPlaceData(group) ?: return ""
    return if (place.road != null) stringResource(R.string.jam_place_road_place, place.road, place.place)
    else stringResource(R.string.jam_place_place, place.place)
}

@Suppress("DEPRECATION")
private suspend fun lookUpPlace(context: Context, latitude: Double, longitude: Double): JamPlace? =
    withContext(Dispatchers.IO) {
        runCatching {
            if (!Geocoder.isPresent()) return@runCatching null
            val address = Geocoder(context, Locale.getDefault()).getFromLocation(latitude, longitude, 1)?.firstOrNull()
                ?: return@runCatching null
            val place = address.locality ?: address.subAdminArea ?: return@runCatching null
            JamPlace(address.thoroughfare, place)
        }.getOrNull()
    }

fun minutesSince(isoTime: String, nowMillis: Long = System.currentTimeMillis()): Long =
    runCatching { Duration.between(Instant.parse(isoTime), Instant.ofEpochMilli(nowMillis)).toMinutes() }
        .getOrDefault(0L)
        .coerceAtLeast(0L)

/** "800 m · ⌀ 6 km/h · seit 12 Min.", or the closing note once the jam is over. */
@Composable
fun jamStats(group: JamGroup): String = jamStats(LocalContext.current.resources, group)

fun jamStats(resources: Resources, group: JamGroup): String =
    group.closesAt?.let { closesAt ->
        jamClosingTime(closesAt)?.let { resources.getString(R.string.jam_closes_at, it) }
            ?: resources.getString(R.string.jam_closes_soon)
    } ?: resources.getString(
        R.string.jam_stats,
        formatDistance(group.lengthMeters.coerceAtLeast(100)),
        group.averageSpeedKmh,
        minutesSince(group.startedAt).toInt()
    )

/** "ca. 850 Autos (geschätzt) · noch ca. 25 Min. · wächst", or null once the jam is over or nothing is known. */
@Composable
fun jamEstimate(group: JamGroup): String? = jamEstimate(LocalContext.current.resources, group)

fun jamEstimate(resources: Resources, group: JamGroup): String? {
    if (group.isOver || group.estimatedCars <= 0) return null
    val parts = mutableListOf(
        resources.getString(
            R.string.jam_estimate_cars,
            java.text.NumberFormat.getIntegerInstance().format(group.estimatedCars)
        ),
        if (group.minutesToEnd >= MAX_MINUTES_TO_END) resources.getString(R.string.jam_estimate_long)
        else resources.getString(R.string.jam_estimate_minutes, group.minutesToEnd.coerceAtLeast(1))
    )
    when (group.trend) {
        "growing" -> parts += resources.getString(R.string.jam_trend_growing)
        "shrinking" -> parts += resources.getString(R.string.jam_trend_shrinking)
    }
    return parts.joinToString(" · ")
}

/** Same limit as the server: longer waits are shown as "more than 3 hours". */
const val MAX_MINUTES_TO_END = 180

/** Closing time "04:15" in the phone's time zone, or null when the time cannot be read. */
fun jamClosingTime(closesAt: String, zone: ZoneId = ZoneId.systemDefault()): String? =
    runCatching { DateTimeFormatter.ofPattern("HH:mm").format(Instant.parse(closesAt).atZone(zone)) }.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamSheet(group: JamGroup, onJoin: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    val name = rememberJamName(group)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(colors.danger)
                ) { Text("${group.memberCount}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
                Column(Modifier.padding(start = 12.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.jam_detected) + (group.distanceMeters?.let { stringResource(R.string.driver_distance, formatDistance(it)) } ?: ""),
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                StatTile(stringResource(R.string.jam_stat_drivers), "${group.memberCount}", Modifier.weight(1f))
                StatTile(stringResource(R.string.jam_stat_length), formatDistance(group.lengthMeters.coerceAtLeast(100)), Modifier.weight(1f))
                StatTile(stringResource(R.string.jam_stat_speed), "${group.averageSpeedKmh} km/h", Modifier.weight(1f))
                StatTile(stringResource(R.string.jam_stat_since), stringResource(R.string.jam_minutes, minutesSince(group.startedAt).toInt()), Modifier.weight(1f))
            }
            jamEstimate(group)?.let { estimate ->
                Text(
                    estimate,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Text(
                    stringResource(R.string.jam_estimate_note),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            val members = group.members.orEmpty()
            if (members.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                    members.take(6).forEachIndexed { index, member ->
                        Avatar(
                            member.id,
                            member.username,
                            size = 36.dp,
                            modifier = Modifier
                                .offset(x = (-8 * index).dp)
                                .clip(CircleShape)
                                .background(colors.panel)
                                .padding(2.dp)
                        )
                    }
                    if (members.size > 6) {
                        Text("+${members.size - 6}", color = colors.muted, modifier = Modifier.offset(x = (-40).dp))
                    }
                }
            }
            Button(
                onClick = if (group.isMember) onOpen else onJoin,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(50.dp)
            ) {
                Text(
                    when (group.membership) {
                        "member" -> stringResource(R.string.jam_open)
                        "left" -> stringResource(R.string.jam_rejoin)
                        else -> stringResource(R.string.jam_join)
                    }
                )
            }
            Text(
                stringResource(R.string.only_when_stopped),
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.panel2)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Text(label.uppercase(), color = colors.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(value, fontFamily = OverpassMono, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}
