package com.example.trafficjam.ui.map

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import com.example.trafficjam.ui.components.DriverBadges
import com.example.trafficjam.model.report.DriverStats
import androidx.compose.ui.res.stringResource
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
    onReport: (() -> Unit)?,
    loadStats: suspend (String) -> DriverStats,
    ratingActions: com.example.trafficjam.ui.components.RatingActions? = null,
    canType: Boolean = true
) {
    val colors = TrafficJamTheme.colors
    var stats by remember(driver.id) { mutableStateOf<DriverStats?>(null) }
    LaunchedEffect(driver.id) { runCatching { loadStats(driver.id) }.onSuccess { stats = it } }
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
                    append(stringResource(if (driver.online) R.string.common_online else R.string.common_offline))
                    distanceMeters?.let { append(stringResource(R.string.driver_distance, formatDistance(it))) }
                },
                color = if (driver.online) colors.online else colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )
            com.example.trafficjam.ui.components.VehicleType.from(driver.vehicleType).let { type ->
                Text("${type.emoji} " + stringResource(type.labelRes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            }
            stats?.takeIf { it.points > 0 }?.let { DriverBadges(it, Modifier.padding(top = 10.dp)) }
            ratingActions?.let {
                com.example.trafficjam.ui.components.DriverRatingSection(driver.id, it, canType, Modifier.padding(top = 10.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                // Car details are optional; empty ones are left out.
                driver.car?.takeIf { it.isNotBlank() }?.let { InfoTile(stringResource(R.string.driver_car), it, Modifier.weight(1f)) }
                driver.plateDistrict?.takeIf { it.isNotBlank() }?.let { InfoTile(stringResource(R.string.driver_district), it, Modifier.weight(1f)) }
                InfoTile(
                    stringResource(R.string.driver_status),
                    stringResource(
                        when {
                            !driver.online -> R.string.common_offline
                            driver.stationary -> R.string.driver_in_jam
                            else -> R.string.driver_driving
                        }
                    ),
                    Modifier.weight(1f)
                )
            }
            if (driver.spokenLanguages.isNotEmpty()) {
                Text(
                    "${stringResource(R.string.driver_speaks)}: " +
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
                    ) { Text(stringResource(R.string.chat_open)) }
                    OutlinedButton(
                        onClick = onStartGame,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        TjIcon(R.drawable.ic_game, colors.accent, size = 18.dp)
                        Text(stringResource(R.string.game_start), modifier = Modifier.padding(start = 6.dp))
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
                            stringResource(if (contact == DriverContact.Sending) R.string.request_sending else R.string.request_waiting),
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
                ) { Text(stringResource(R.string.request_accept)) }
                DriverContact.None -> {
                    val available = driver.online && driver.chatRequestsEnabled
                    Button(
                        onClick = onSendRequest,
                        enabled = available,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) { Text(stringResource(R.string.request_send)) }
                    if (!available) {
                        Text(
                            if (!driver.online) stringResource(R.string.driver_offline_requests)
                            else stringResource(R.string.driver_no_requests, driver.username),
                            color = colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.only_when_stopped),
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
                        TextButton(onClick = onReport) { Text(stringResource(R.string.common_report), color = colors.muted) }
                    }
                    if (onBlock != null) {
                        TextButton(onClick = onBlock) { Text(stringResource(R.string.common_block), color = colors.danger) }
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
