package com.example.trafficjam.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.trafficjam.model.auth.UserProfile
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.auth.NotAuthenticatedException
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.service.realtime.AnsweredMessageRequest
import com.example.trafficjam.service.realtime.IncomingMessageRequest
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.service.push.NotificationTarget
import com.example.trafficjam.service.push.PushTokenManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.example.trafficjam.ui.auth.AuthScreen
import com.example.trafficjam.ui.privacy.PrivacyConsentScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import retrofit2.HttpException

private enum class AppScreen { HOME, PROFILE, REQUESTS, CHATS, CHAT }

private sealed interface AuthGateState {
    data class Loading(val message: String) : AuthGateState
    data class LoggedOut(val message: String? = null) : AuthGateState
    data class LoggedIn(val profile: UserProfile) : AuthGateState
    data class NeedsConsent(val currentVersion: Int) : AuthGateState
    data class ValidationFailed(val message: String) : AuthGateState
}

@Composable
fun TrafficJamApp(
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    firebaseEnabled: Boolean,
    notificationTarget: StateFlow<NotificationTarget?> = MutableStateFlow(null),
    onNotificationTargetHandled: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val drivingModeActive by DrivingModeController.active.collectAsState()
    var retryKey by rememberSaveable { mutableIntStateOf(0) }
    var loginNotice by rememberSaveable { mutableStateOf<String?>(null) }
    var consentBusy by remember { mutableStateOf(false) }
    var consentError by remember { mutableStateOf<String?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val authState by produceState<AuthGateState>(
        AuthGateState.Loading("Sitzung wird geprüft …"),
        authRepository,
        retryKey
    ) {
        authRepository.session.collectLatest { session ->
            if (session == null) {
                value = AuthGateState.LoggedOut(loginNotice)
                return@collectLatest
            }

            value = AuthGateState.Loading("Anmeldung wird geprüft …")
            try {
                val profile = authRepository.getProfile().user
                val consent = authRepository.getPrivacyConsent()
                // Without consent the main app (and with it location sharing) does not start.
                value = if (consent.isCurrent) AuthGateState.LoggedIn(profile)
                else AuthGateState.NeedsConsent(consent.currentVersion)
                loginNotice = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                value = if (error is NotAuthenticatedException ||
                    (error is HttpException && error.code() == 401)
                ) {
                    loginNotice = "Deine Sitzung ist abgelaufen. Bitte melde dich erneut an."
                    AuthGateState.LoggedOut(loginNotice)
                } else {
                    AuthGateState.ValidationFailed(error.sessionValidationMessage())
                }
            }
        }
    }

    when (authState) {
        is AuthGateState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Text(
                    text = (authState as AuthGateState.Loading).message,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
        is AuthGateState.LoggedOut -> AuthScreen(
            authRepository = authRepository,
            noticeMessage = (authState as AuthGateState.LoggedOut).message
        )
        is AuthGateState.NeedsConsent -> PrivacyConsentScreen(
            busy = consentBusy,
            errorMessage = consentError,
            onAccept = {
                consentBusy = true
                consentError = null
                scope.launch {
                    try {
                        authRepository.acceptPrivacy((authState as AuthGateState.NeedsConsent).currentVersion)
                        retryKey++
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        consentError = "Die Zustimmung konnte nicht gespeichert werden. Bitte versuche es erneut."
                    } finally {
                        consentBusy = false
                    }
                }
            },
            onLogout = { scope.launch { authRepository.logout() } }
        )
        is AuthGateState.LoggedIn -> MainShell(
            loggedInProfile = (authState as AuthGateState.LoggedIn).profile,
            authRepository = authRepository,
            realtimeClient = realtimeClient,
            firebaseEnabled = firebaseEnabled,
            notificationTarget = notificationTarget,
            onNotificationTargetHandled = onNotificationTargetHandled
        )
        is AuthGateState.ValidationFailed -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text((authState as AuthGateState.ValidationFailed).message)
                Button(
                    onClick = { retryKey++ },
                    modifier = Modifier.padding(top = 16.dp)
                ) {
                    Text("Erneut versuchen")
                }
                TextButton(onClick = { scope.launch { authRepository.logout() } }) {
                    Text("Abmelden")
                }
            }
        }
    }
}

private fun Exception.sessionValidationMessage(): String = when {
    this is java.net.SocketTimeoutException ->
        "Die Sitzungsprüfung dauert zu lange. Prüfe, ob das Backend läuft."
    this is java.io.IOException ->
        "Das Backend ist nicht erreichbar. Prüfe WLAN, PC-Adresse und Serverstatus."
    this is HttpException && code() >= 500 ->
        "Der Server konnte deine Sitzung gerade nicht prüfen. Bitte versuche es erneut."
    else -> "Die Sitzung konnte nicht geprüft werden. Bitte versuche es erneut."
}
