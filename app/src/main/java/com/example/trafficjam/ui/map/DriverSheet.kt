package com.example.trafficjam.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.ui.components.Avatar
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.components.formatDistance
import com.example.trafficjam.ui.theme.TrafficJamTheme

/** What the sheet offers, depending on requests and chats with this driver. */
internal sealed interface DriverContact {
    data object None : DriverContact
    data object Sending : DriverContact
    data object RequestPending : DriverContact
    data class RequestReceived(val requestId: String) : DriverContact
    data class ChatOpen(val conversationId: String) : DriverContact
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DriverSheet(
    driver: NearbyDriver,
    distanceMeters: Int?,
    contact: DriverContact,
    onDismiss: () -> Unit,
    onSendRequest: () -> Unit,
    onAcceptRequest: () -> Unit,
    onOpenChat: () -> Unit,
    onStartGame: () -> Unit,
    onBlock: (() -> Unit)?,
    onReport: (() -> Unit)?
) {
    val colors = TrafficJamTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp)
        ) {
            Avatar(driver.id, driver.username, size = 72.dp, online = driver.online)
            Text(
                driver.username,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 10.dp)
            )
            Text(
                buildString {
                    append(if (driver.online) "Online" else "Offline")
                    distanceMeters?.let { append(" · ca. ${formatDistance(it)} entfernt") }
                },
                color = if (driver.online) colors.online else colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                // Car details are optional; empty ones are left out.
                driver.car?.takeIf { it.isNotBlank() }?.let { InfoTile("Auto", it, Modifier.weight(1f)) }
                driver.plateDistrict?.takeIf { it.isNotBlank() }?.let { InfoTile("Bezirk", it, Modifier.weight(1f)) }
                InfoTile(
                    "Status",
                    if (!driver.online) "Offline" else if (driver.stationary) "Im Stau" else "Fährt",
                    Modifier.weight(1f)
                )
            }
            if (driver.spokenLanguages.isNotEmpty()) {
                Text(
                    "${androidx.compose.ui.res.stringResource(com.example.trafficjam.R.string.driver_speaks)}: " +
                        driver.spokenLanguages.joinToString(" ") { it.uppercase() },
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            driver.statusText?.takeIf { it.isNotBlank() }?.let { status ->
                Text(
                    "„$status“",
                    fontStyle = FontStyle.Italic,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            Spacer(Modifier.height(18.dp))
            when (contact) {
                is DriverContact.ChatOpen -> Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onOpenChat,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Text("Chat öffnen") }
                    OutlinedButton(
                        onClick = onStartGame,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        TjIcon(R.drawable.ic_game, colors.accent, size = 18.dp)
                        Text("Spiel starten", modifier = Modifier.padding(start = 6.dp))
                    }
                }
                DriverContact.RequestPending, DriverContact.Sending -> Surface(
                    color = colors.panel2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            if (contact == DriverContact.Sending) "Anfrage wird gesendet …"
                            else "Anfrage gesendet, warte auf Antwort …",
                            color = colors.muted,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 10.dp)
                        )
                    }
                }
                is DriverContact.RequestReceived -> Button(
                    onClick = onAcceptRequest,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.online),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) { Text("Chat-Anfrage annehmen") }
                DriverContact.None -> {
                    val available = driver.online && driver.chatRequestsEnabled
                    Button(
                        onClick = onSendRequest,
                        enabled = available,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) { Text("Chat-Anfrage senden") }
                    if (!available) {
                        Text(
                            if (!driver.online) "Gerade offline – Anfragen gehen nur an aktive Fahrer."
                            else "${driver.username} nimmt gerade keine Chat-Anfragen an.",
                            color = colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
            Text(
                "Bitte nur im Stillstand bedienen.",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 10.dp)
            )
            if (onBlock != null || onReport != null) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    if (onReport != null) {
                        TextButton(onClick = onReport) { Text("Melden", color = colors.muted) }
                    }
                    if (onBlock != null) {
                        TextButton(onClick = onBlock) { Text("Blockieren", color = colors.danger) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.panel2)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(label.uppercase(), color = colors.muted, style = MaterialTheme.typography.labelSmall)
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}
