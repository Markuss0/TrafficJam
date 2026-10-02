package com.example.trafficjam.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.example.trafficjam.ui.map.MapScreen
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.ui.theme.TrafficJamTheme
import com.example.trafficjam.service.realtime.IncomingMessageRequest

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    incomingMessageRequest: IncomingMessageRequest? = null,
    visibilityEnabled: Boolean = false,
    onLocationUpload: (suspend (DriverLocationRequest) -> Unit)? = null,
    onNearbyDriversLoad: (suspend () -> List<NearbyDriver>)? = null,
    onMessageRequestSend: (suspend (String) -> Unit)? = null,
    drivingModeActive: Boolean = false,
    onStartDriving: (() -> Unit)? = null,
    onStopDriving: (() -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
    onLogout: (() -> Unit)? = null
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(incomingMessageRequest?.id) {
        incomingMessageRequest?.let {
            snackbarHostState.showSnackbar("Neue Nachrichtenanfrage von ${it.senderUsername}")
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            MapScreen(
                visibilityEnabled = visibilityEnabled,
                onLocationUpload = if (drivingModeActive) null else onLocationUpload,
                onNearbyDriversLoad = onNearbyDriversLoad,
                onMessageRequestSend = onMessageRequestSend,
                drivingModeActive = drivingModeActive,
                onStartDriving = onStartDriving,
                onStopDriving = onStopDriving,
                modifier = Modifier.fillMaxSize()
            )
            if (onOpenProfile != null || onLogout != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onOpenProfile != null) {
                                FilledTonalButton(
                                    onClick = onOpenProfile,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Mein Profil")
                                }
                            }
                            if (onLogout != null) {
                                OutlinedButton(
                                    onClick = onLogout,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Abmelden")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    TrafficJamTheme {
        HomeScreen()
    }
}
