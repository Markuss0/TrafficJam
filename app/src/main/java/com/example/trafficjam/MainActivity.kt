package com.example.trafficjam

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.trafficjam.service.api.AuthApiClient
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.auth.EncryptedSessionStore
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.service.push.NotificationTarget
import com.example.trafficjam.service.push.PushTokenManager
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val notificationTarget = MutableStateFlow<NotificationTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) notificationTarget.value = NotificationTarget.fromIntent(intent)
        PushTokenManager.initialize(authRepository, BuildConfig.FIREBASE_ENABLED)
        enableEdgeToEdge()
        setContent {
            TrafficJamTheme {
                TrafficJamApp(
                    authRepository = authRepository,
                    realtimeClient = realtimeClient,
                    firebaseEnabled = BuildConfig.FIREBASE_ENABLED,
                    notificationTarget = notificationTarget,
                    onNotificationTargetHandled = { notificationTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotificationTarget.fromIntent(intent)?.let { notificationTarget.value = it }
    }
}
