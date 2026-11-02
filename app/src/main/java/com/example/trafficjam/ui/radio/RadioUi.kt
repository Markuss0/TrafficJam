package com.example.trafficjam.ui.radio

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.model.radio.ActiveRadioChannel
import com.example.trafficjam.model.radio.DEFAULT_RANGE_KM
import com.example.trafficjam.model.radio.EMERGENCY_CHANNEL
import com.example.trafficjam.model.radio.MAX_RANGE_KM
import com.example.trafficjam.model.radio.MAX_TRANSMISSION_MS
import com.example.trafficjam.model.radio.QUICK_CHANNELS
import com.example.trafficjam.model.radio.RadioStatus
import com.example.trafficjam.model.radio.TRUCKER_CHANNEL
import com.example.trafficjam.model.radio.truckerChannelName
import com.example.trafficjam.model.radio.normalizeRadioChannel
import com.example.trafficjam.model.radio.radioChannelLabel
import com.example.trafficjam.service.radio.RadioPlayer
import com.example.trafficjam.service.voice.VoiceRecording
import com.example.trafficjam.R
import com.example.trafficjam.ui.components.HoldToTalkButton
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.theme.TrafficJamTheme

/**
 * CB radio: pick a channel (number or name), see who listens nearby, hold the big button to talk.
 * Received messages play automatically one after another; drivers can be muted or reported.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioSheet(
    status: RadioStatus?,
    activeChannels: List<ActiveRadioChannel>,
    recentSenders: List<ChatUser>,
    sending: Boolean,
    onSelectChannel: (String?) -> Unit,
    onRangeChange: (Int) -> Unit,
    onTransmit: (VoiceRecording) -> Unit,
    onReport: (ChatUser) -> Unit,
    onBlock: (ChatUser) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    val resources = LocalContext.current.resources
    val mutedUsers by RadioPlayer.mutedUsers.collectAsState()
    var input by remember { mutableStateOf("") }
    val channel = status?.channel
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.panel
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TjIcon(R.drawable.ic_cb_mic, colors.warning, size = 28.dp)
                Text(stringResource(R.string.radio_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                if (channel == null) stringResource(R.string.radio_off_hint)
                else stringResource(R.string.radio_listeners, radioChannelLabel(resources, channel), status.listeners),
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.radio_public_note),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (channel == EMERGENCY_CHANNEL) {
                Text(
                    stringResource(R.string.radio_emergency_note),
                    color = colors.danger,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (channel != null) {
                HoldToTalkButton(
                    onRecorded = onTransmit,
                    large = true,
                    enabled = !sending,
                    maxDurationMs = MAX_TRANSMISSION_MS,
                    idleLabel = stringResource(R.string.radio_hold_to_talk),
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
                )
                TextButton(onClick = { onSelectChannel(null) }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.radio_switch_off), color = colors.muted)
                }
            }

            var range by remember(status?.rangeKm) { mutableStateOf((status?.rangeKm ?: DEFAULT_RANGE_KM).toFloat()) }
            Text(
                stringResource(R.string.radio_range, range.toInt()),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 10.dp)
            )
            Slider(
                value = range,
                onValueChange = { range = it },
                onValueChangeFinished = { onRangeChange(range.toInt()) },
                valueRange = 1f..MAX_RANGE_KM.toFloat(),
                // Same colours as the radius slider (the default track was purple).
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.panel2,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )
            Text(
                stringResource(R.string.radio_range_note),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )

            Text(stringResource(R.string.radio_quick), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                QUICK_CHANNELS.forEach { quick ->
                    ChannelChip(
                        label = if (quick == EMERGENCY_CHANNEL) stringResource(R.string.radio_emergency_chip) else quick,
                        selected = quick == channel,
                        modifier = Modifier.weight(1f)
                    ) { onSelectChannel(quick) }
                }
            }

            val road = rememberCurrentRoad()
            val truckerName = truckerChannelName(stringResource(R.string.radio_trucker_word), road)
            Text(stringResource(R.string.radio_trucker_suggestions), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
            ChannelChip(
                label = stringResource(R.string.radio_trucker_classic),
                selected = channel == TRUCKER_CHANNEL,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) { onSelectChannel(TRUCKER_CHANNEL) }
            ChannelChip(
                label = stringResource(R.string.radio_trucker_emergency),
                selected = channel == EMERGENCY_CHANNEL,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) { onSelectChannel(EMERGENCY_CHANNEL) }
            if (truckerName != null) {
                ChannelChip(
                    label = radioChannelLabel(resources, truckerName),
                    selected = channel == truckerName,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                ) { onSelectChannel(truckerName) }
            }

            val cleaned = normalizeRadioChannel(input)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(30) },
                    label = { Text(stringResource(R.string.radio_own_channel)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { cleaned?.let(onSelectChannel); input = "" },
                    enabled = cleaned != null,
                    modifier = Modifier.padding(start = 8.dp)
                ) { Text(stringResource(R.string.radio_join_channel)) }
            }

            if (activeChannels.isNotEmpty()) {
                Text(stringResource(R.string.radio_active_nearby), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp))
                activeChannels.forEach { active ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active.channel == channel) colors.accent.copy(alpha = 0.12f) else colors.panel2,
                        onClick = { onSelectChannel(active.channel) },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            TjIcon(R.drawable.ic_cb_mic, colors.muted, size = 20.dp)
                            Text(radioChannelLabel(resources, active.channel), modifier = Modifier.weight(1f).padding(start = 8.dp))
                            Text("${active.listeners} 🎧", color = colors.muted)
                        }
                    }
                }
            }

            if (recentSenders.isNotEmpty()) {
                Text(stringResource(R.string.radio_recent), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp))
                recentSenders.forEach { sender ->
                    val muted = sender.id in mutedUsers
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        TjIcon(R.drawable.ic_cb_mic, colors.muted, size = 20.dp)
                        Text(sender.username, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        TextButton(onClick = { RadioPlayer.setUserMuted(sender.id, !muted) }) {
                            Text(stringResource(if (muted) R.string.radio_unmute else R.string.radio_mute))
                        }
                        TextButton(onClick = { onBlock(sender) }) { Text(stringResource(R.string.common_block)) }
                        TextButton(onClick = { onReport(sender) }) { Text(stringResource(R.string.common_report), color = colors.danger) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accent else colors.panel2,
        contentColor = if (selected) Color.White else colors.text,
        onClick = onClick,
        modifier = modifier
    ) {
        Text(
            label,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/** Small banner while a radio message plays: who talks on which channel. */
@Composable
fun RadioNowPlayingBanner(groupNames: Map<String, String>, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    val playing by RadioPlayer.nowPlaying.collectAsState()
    val transmission = playing ?: return
    val resources = LocalContext.current.resources
    val where = transmission.channel?.let { radioChannelLabel(resources, it) }
        ?: transmission.groupId?.let { resources.getString(R.string.radio_group, groupNames[it].orEmpty()).trim() }
        ?: resources.getString(R.string.radio_title)
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.text.copy(alpha = 0.88f),
        contentColor = colors.panel,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            TjIcon(R.drawable.ic_cb_mic, colors.panel, size = 20.dp)
            Text(
                stringResource(R.string.radio_speaking, where, transmission.senderName),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

/** Group radio in the jam chat: hold to talk to all members, or mute the group channel. */
@Composable
fun GroupRadioBar(groupId: String, sending: Boolean, onTransmit: (VoiceRecording) -> Unit) {
    val colors = TrafficJamTheme.colors
    val mutedGroups by RadioPlayer.mutedGroups.collectAsState()
    val muted = groupId in mutedGroups
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        HoldToTalkButton(
            onRecorded = onTransmit,
            large = false,
            enabled = !sending,
            maxDurationMs = MAX_TRANSMISSION_MS,
            smallIconRes = R.drawable.ic_cb_mic
        )
        Text(
            stringResource(R.string.radio_group_hint),
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).padding(start = 8.dp)
        )
        TextButton(onClick = { RadioPlayer.setGroupMuted(groupId, !muted) }) {
            Text(stringResource(if (muted) R.string.radio_group_muted else R.string.radio_group_on))
        }
    }
}

/** Road the phone is on (from the last known position and the phone's geocoder), null while unknown. */
@Composable
private fun rememberCurrentRoad(): String? {
    val context = LocalContext.current
    var road by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        road = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { lookUpCurrentRoad(context) }
    }
    return road
}

@Suppress("DEPRECATION", "MissingPermission")
private fun lookUpCurrentRoad(context: android.content.Context): String? = runCatching {
    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.ACCESS_COARSE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    if (!granted || !android.location.Geocoder.isPresent()) return@runCatching null
    val manager = context.getSystemService(android.location.LocationManager::class.java)
    val location = manager.getProviders(true)
        .mapNotNull { manager.getLastKnownLocation(it) }
        .maxByOrNull { it.time } ?: return@runCatching null
    android.location.Geocoder(context, java.util.Locale.getDefault())
        .getFromLocation(location.latitude, location.longitude, 1)
        ?.firstOrNull()?.thoroughfare
}.getOrNull()
