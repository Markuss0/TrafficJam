package com.example.trafficjam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.trafficjam.service.api.AuthApiClient
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.auth.EncryptedSessionStore
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.ui.TrafficJamApp
import com.example.trafficjam.ui.theme.TrafficJamTheme

class MainActivity : ComponentActivity() {
    private val authRepository by lazy {
        AuthRepository(
            remote = AuthApiClient.create(BuildConfig.API_BASE_URL),
            sessionStore = EncryptedSessionStore(applicationContext)
        )
    }
    private val realtimeClient by lazy { TrafficJamRealtimeClient(BuildConfig.API_BASE_URL) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TrafficJamTheme {
                TrafficJamApp(authRepository, realtimeClient)
            }
        }
    }
}
