package com.example.trafficjam.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.R
import com.example.trafficjam.model.radio.MAX_TRANSMISSION_MS
import com.example.trafficjam.model.report.TrafficReportType
import com.example.trafficjam.service.voice.VoiceRecording
import com.example.trafficjam.ui.components.HoldToTalkButton
import com.example.trafficjam.ui.theme.TrafficJamTheme

/**
 * Driving view: shown while the phone detects driving (not as a passenger). Only the map, what is
 * ahead and three big buttons: talk on the radio, report, go offline. No chat, filters or typing.
 */
@Composable
internal fun DrivingTopCard(ahead: String, aheadDistance: String?, radioLabel: String?, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1D2125),
        contentColor = Color.White,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Column(Modifier.weight(1f)) {
                if (aheadDistance != null) Text(aheadDistance, color = Color(0xFFB9C0C6), style = MaterialTheme.typography.bodyMedium)
                Text(ahead, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, maxLines = 2)
            }
            if (radioLabel != null) {
                Text(
                    radioLabel,
                    color = Color(0xFFFF8A3D),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}

@Composable
internal fun DrivingControls(
    radioOn: Boolean,
    radioSending: Boolean,
    onTransmit: ((VoiceRecording) -> Unit)?,
    onOpenRadio: (() -> Unit)?,
    onReport: (() -> Unit)?,
    online: Boolean,
    onToggleOnline: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = TrafficJamTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth()) {
        if (radioOn && onTransmit != null) {
            HoldToTalkButton(
                onRecorded = onTransmit,
                large = true,
                enabled = !radioSending,
                maxDurationMs = MAX_TRANSMISSION_MS,
                idleLabel = stringResource(R.string.driving_hold_to_talk),
                idleColor = colors.online,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (onOpenRadio != null) {
            BigButton(stringResource(R.string.driving_radio_on), colors.online, Color.White, onOpenRadio, Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onReport != null) {
                BigButton(stringResource(R.string.driving_report), colors.warning, Color.White, onReport, Modifier.weight(1f))
            }
            if (onToggleOnline != null) {
                BigButton(
                    stringResource(if (online) R.string.map_stop_driving else R.string.map_start_driving),
                    colors.panel,
                    colors.text,
                    onToggleOnline,
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BigButton(label: String, background: Color, content: Color, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = background,
        contentColor = content,
        shadowElevation = 6.dp,
        onClick = onClick,
        modifier = modifier.height(64.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1)
        }
    }
}

/** Report while driving: one tap on a big type button, at the own position, no text or photo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickReportSheet(onSend: (TrafficReportType) -> Unit, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(stringResource(R.string.report_what), style = MaterialTheme.typography.titleMedium)
            TrafficReportType.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { type ->
                        BigButton(
                            "${type.emoji} ${stringResource(type.labelRes)}",
                            colors.panel2,
                            colors.text,
                            { onSend(type) },
                            Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
