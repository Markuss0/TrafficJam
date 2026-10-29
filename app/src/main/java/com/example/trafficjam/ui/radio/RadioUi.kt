package com.example.trafficjam.ui.radio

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
                Text("Funk", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                if (channel == null) "Funk ist aus. Wähle einen Kanal."
                else "${radioChannelLabel(channel)} · ${status.listeners} hören in deiner Nähe",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Funk-Kanäle sind öffentlich: Jeder in Reichweite auf dem Kanal kann mithören. " +
                    "Bitte keine Namen, Adressen oder Telefonnummern durchgeben.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (channel == EMERGENCY_CHANNEL) {
                Text(
                    "Kanal 9 ist für Notfälle – bitte nicht zum Plaudern.",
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
                    idleLabel = "Halten zum Funken (max. 20 s)",
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
                )
                TextButton(onClick = { onSelectChannel(null) }, modifier = Modifier.align(Alignment.End)) {
                    Text("Funk ausschalten", color = colors.muted)
                }
            }

            var range by remember(status?.rangeKm) { mutableStateOf((status?.rangeKm ?: DEFAULT_RANGE_KM).toFloat()) }
            Text(
                "Reichweite: ${range.toInt()} km",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 10.dp)
            )
            Slider(
                value = range,
                onValueChange = { range = it },
                onValueChangeFinished = { onRangeChange(range.toInt()) },
                valueRange = 1f..MAX_RANGE_KM.toFloat()
            )
            Text(
                "Du hörst und erreichst nur Fahrer, die innerhalb deiner und ihrer Reichweite sind.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )

            Text("Schnellwahl", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                QUICK_CHANNELS.forEach { quick ->
                    ChannelChip(
                        label = if (quick == EMERGENCY_CHANNEL) "9 Notfall" else quick,
                        selected = quick == channel,
                        modifier = Modifier.weight(1f)
                    ) { onSelectChannel(quick) }
                }
            }

            val cleaned = normalizeRadioChannel(input)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(30) },
                    label = { Text("Eigener Kanal (Nummer oder Name)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { cleaned?.let(onSelectChannel); input = "" },
                    enabled = cleaned != null,
                    modifier = Modifier.padding(start = 8.dp)
                ) { Text("Rein") }
            }

            if (activeChannels.isNotEmpty()) {
                Text("Aktiv in deiner Nähe", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp))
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
                            Text(radioChannelLabel(active.channel), modifier = Modifier.weight(1f).padding(start = 8.dp))
                            Text("${active.listeners} 🎧", color = colors.muted)
                        }
                    }
                }
            }

            if (recentSenders.isNotEmpty()) {
                Text("Zuletzt gehört", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp))
                recentSenders.forEach { sender ->
                    val muted = sender.id in mutedUsers
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        TjIcon(R.drawable.ic_cb_mic, colors.muted, size = 20.dp)
                        Text(sender.username, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        TextButton(onClick = { RadioPlayer.setUserMuted(sender.id, !muted) }) {
                            Text(if (muted) "Laut" else "Stumm")
                        }
                        TextButton(onClick = { onBlock(sender) }) { Text("Blockieren") }
                        TextButton(onClick = { onReport(sender) }) { Text("Melden", color = colors.danger) }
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
    val where = transmission.channel?.let(::radioChannelLabel)
        ?: transmission.groupId?.let { "Gruppenfunk ${groupNames[it].orEmpty()}".trim() }
        ?: "Funk"
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.text.copy(alpha = 0.88f),
        contentColor = colors.panel,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            TjIcon(R.drawable.ic_cb_mic, colors.panel, size = 20.dp)
            Text(
                "$where · ${transmission.senderName} spricht",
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
            "Gruppenfunk: halten und sprechen",
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).padding(start = 8.dp)
        )
        TextButton(onClick = { RadioPlayer.setGroupMuted(groupId, !muted) }) {
            Text(if (muted) "🔇 Stumm" else "🔊 An")
        }
    }
}
