package com.example.trafficjam.ui.jam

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

private val placeNames = HashMap<String, String>()

/** Jam name with the place from the phone's geocoder, e.g. "Stau auf A2 bei Gleisdorf". */
@Composable
fun rememberJamName(group: JamGroup): String {
    val context = LocalContext.current
    val key = "${group.centerLatitude},${group.centerLongitude}"
    var name by remember(key) { mutableStateOf(placeNames[key] ?: group.name) }
    LaunchedEffect(key) {
        if (placeNames.containsKey(key)) return@LaunchedEffect
        lookUpPlace(context, group.centerLatitude, group.centerLongitude)?.let {
            placeNames[key] = it
            name = it
        }
    }
    return name
}

@Suppress("DEPRECATION")
private suspend fun lookUpPlace(context: Context, latitude: Double, longitude: Double): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            if (!Geocoder.isPresent()) return@runCatching null
            val address = Geocoder(context, Locale.GERMAN).getFromLocation(latitude, longitude, 1)?.firstOrNull()
                ?: return@runCatching null
            val place = address.locality ?: address.subAdminArea
            val road = address.thoroughfare
            when {
                road != null && place != null -> "Stau auf $road bei $place"
                place != null -> "Stau bei $place"
                else -> null
            }
        }.getOrNull()
    }

fun minutesSince(isoTime: String, nowMillis: Long = System.currentTimeMillis()): Long =
    runCatching { Duration.between(Instant.parse(isoTime), Instant.ofEpochMilli(nowMillis)).toMinutes() }
        .getOrDefault(0L)
        .coerceAtLeast(0L)

/** "800 m · ⌀ 6 km/h · seit 12 Min.", or the closing note once the jam is over. */
fun jamStats(group: JamGroup): String =
    group.closesAt?.let { jamClosingNote(it) }
        ?: ("${formatDistance(group.lengthMeters.coerceAtLeast(100))} · ⌀ ${group.averageSpeedKmh} km/h · " +
            "seit ${minutesSince(group.startedAt)} Min.")

/** "Stau vorbei – Gruppe schließt um 04:15" in the phone's time zone. */
fun jamClosingNote(closesAt: String, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = runCatching { DateTimeFormatter.ofPattern("HH:mm").format(Instant.parse(closesAt).atZone(zone)) }
        .getOrNull()
    return if (time != null) "Stau vorbei – Gruppe schließt um $time" else "Stau vorbei – Gruppe schließt bald"
}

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
                        "Automatisch erkannt" + (group.distanceMeters?.let { " · ca. ${formatDistance(it)} entfernt" } ?: ""),
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                StatTile("Fahrer", "${group.memberCount}", Modifier.weight(1f))
                StatTile("Länge", formatDistance(group.lengthMeters.coerceAtLeast(100)), Modifier.weight(1f))
                StatTile("⌀ Tempo", "${group.averageSpeedKmh} km/h", Modifier.weight(1f))
                StatTile("Seit", "${minutesSince(group.startedAt)} Min.", Modifier.weight(1f))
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
                        "member" -> "Gruppe öffnen"
                        "left" -> "Wieder beitreten"
                        else -> "Gruppe beitreten"
                    }
                )
            }
            Text(
                "Bitte nur im Stillstand bedienen.",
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
