package com.example.trafficjam.ui.live

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.trafficjam.R
import com.example.trafficjam.model.live.LiveAccess
import com.example.trafficjam.service.live.LivePeer
import com.example.trafficjam.service.live.LiveRadio
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException

/**
 * Live radio for one jam group or radio channel: "Live beitreten" once, then talk like on the
 * phone. Big mute button, leave, who is in the room and who speaks. Tapping a person offers local
 * mute, report and block.
 */
@Composable
fun LivePanel(
    key: String,
    label: String,
    requestAccess: suspend () -> LiveAccess,
    onReport: (id: String, name: String) -> Unit,
    onBlock: (id: String, name: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TrafficJamTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by LiveRadio.state.collectAsState()
    var message by remember(key) { mutableStateOf<Int?>(null) }
    var joining by remember(key) { mutableStateOf(false) }
    val here = state.key == key

    fun join() {
        if (joining) return
        joining = true
        message = null
        scope.launch {
            try {
                LiveRadio.join(context, key, label, requestAccess())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = when ((error as? HttpException)?.code()) {
                    503 -> R.string.live_unavailable
                    409 -> R.string.live_location_needed
                    403 -> R.string.live_not_allowed
                    else -> R.string.live_failed
                }
            } finally {
                joining = false
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) join() else message = R.string.live_mic_needed
    }

    Surface(shape = RoundedCornerShape(16.dp), color = colors.panel, shadowElevation = 2.dp, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            if (!here || (!state.connected && !state.connecting)) {
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) join() else permission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    enabled = !joining,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.online),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Text(stringResource(if (state.key != null && !here) R.string.live_switch else R.string.live_join), style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Text(
                    if (state.connecting) stringResource(R.string.live_connecting)
                    else stringResource(R.string.live_in_room, state.peers.size),
                    style = MaterialTheme.typography.titleSmall
                )
                if (!state.canSpeak && state.connected) {
                    Text(stringResource(R.string.live_listen_only), color = colors.muted, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)
                ) {
                    state.peers.forEach { peer -> PeerChip(peer, onReport, onBlock) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = LiveRadio::toggleMic,
                        enabled = state.connected && state.canSpeak,
                        colors = ButtonDefaults.buttonColors(containerColor = if (state.micOn) colors.online else colors.danger),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(2f).height(64.dp)
                    ) {
                        Text(
                            stringResource(if (state.micOn) R.string.live_mic_on else R.string.live_mic_off),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    OutlinedButton(
                        onClick = { LiveRadio.leave(context) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(64.dp)
                    ) { Text(stringResource(R.string.live_leave)) }
                }
            }
            (message ?: if (here && state.failed) R.string.live_failed else null)?.let {
                Text(stringResource(it), color = colors.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
            Text(stringResource(R.string.live_not_recorded), color = colors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun PeerChip(peer: LivePeer, onReport: (String, String) -> Unit, onBlock: (String, String) -> Unit) {
    val colors = TrafficJamTheme.colors
    var menu by remember { mutableStateOf(false) }
    val name = if (peer.isSelf) stringResource(R.string.live_me) else peer.name
    Box {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (peer.speaking) colors.online.copy(alpha = 0.25f) else colors.panel2,
            onClick = { if (!peer.isSelf) menu = true }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(
                    (if (peer.speaking) "🔊 " else "") + (if (peer.mutedByMe) "🔇 " else "") + name,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (peer.mutedByMe) R.string.live_unmute_peer else R.string.live_mute_peer)) },
                onClick = { menu = false; LiveRadio.setPeerMuted(peer.id, !peer.mutedByMe) }
            )
            DropdownMenuItem(text = { Text(stringResource(R.string.common_report)) }, onClick = { menu = false; onReport(peer.id, peer.name) })
            DropdownMenuItem(
                text = { Text(stringResource(R.string.common_block), color = colors.danger) },
                onClick = { menu = false; LiveRadio.setPeerMuted(peer.id, true); onBlock(peer.id, peer.name) }
            )
        }
    }
}
