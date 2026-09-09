package com.example.trafficjam.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.example.trafficjam.ui.map.MapScreen
import com.example.trafficjam.ui.theme.TrafficJamTheme

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onOpenProfile: (() -> Unit)? = null,
    onLogout: (() -> Unit)? = null
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            MapScreen(modifier = Modifier.fillMaxSize())
            if (onOpenProfile != null || onLogout != null) {
                Row(modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    if (onOpenProfile != null) {
                        TextButton(onClick = onOpenProfile) {
                            Text("Profil")
                        }
                    }
                    if (onLogout != null) {
                        TextButton(onClick = onLogout) {
                            Text("Abmelden")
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
