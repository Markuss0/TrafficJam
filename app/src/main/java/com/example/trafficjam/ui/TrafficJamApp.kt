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
import com.example.trafficjam.service.realtime.IncomingMessageRequest
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.service.push.PushTokenManager
import com.example.trafficjam.ui.auth.AuthScreen
import com.example.trafficjam.ui.home.HomeScreen
import com.example.trafficjam.ui.profile.ProfileScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import retrofit2.HttpException

private sealed interface AuthGateState {
    data class Loading(val message: String) : AuthGateState
    data class LoggedOut(val message: String? = null) : AuthGateState
    data class LoggedIn(val profile: UserProfile) : AuthGateState
    data class ValidationFailed(val message: String) : AuthGateState
}

@Composable
fun TrafficJamApp(
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    firebaseEnabled: Boolean
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val drivingModeActive by DrivingModeController.active.collectAsState()
    var retryKey by rememberSaveable { mutableIntStateOf(0) }
    var loginNotice by rememberSaveable { mutableStateOf<String?>(null) }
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
                value = AuthGateState.LoggedIn(authRepository.getProfile().user)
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
        is AuthGateState.LoggedIn -> {
            val lifecycleOwner = LocalLifecycleOwner.current
            val loggedInProfile = (authState as AuthGateState.LoggedIn).profile
            var showProfile by rememberSaveable { mutableStateOf(false) }
            var profile by remember(loggedInProfile.id) {
                mutableStateOf(loggedInProfile)
            }
            var incomingRequest by remember { mutableStateOf<IncomingMessageRequest?>(null) }

            LaunchedEffect(loggedInProfile.id, firebaseEnabled) {
                if (firebaseEnabled) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    PushTokenManager.registerCurrentDevice()
                }
            }

            LaunchedEffect(realtimeClient, loggedInProfile.id) {
                realtimeClient.incomingMessageRequests.collect { incomingRequest = it }
            }
            DisposableEffect(lifecycleOwner, realtimeClient, loggedInProfile.id) {
                var connectJob: kotlinx.coroutines.Job? = null
                fun connect() {
                    connectJob?.cancel()
                    connectJob = scope.launch {
                        authRepository.getStoredAccessToken()?.let(realtimeClient::connect)
                    }
                }
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> connect()
                        Lifecycle.Event.ON_STOP -> realtimeClient.disconnect()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) connect()
                onDispose {
                    connectJob?.cancel()
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    realtimeClient.disconnect()
                }
            }
            if (showProfile) {
                ProfileScreen(
                    profile = profile,
                    authRepository = authRepository,
                    onProfileUpdated = { updatedProfile ->
                        if (profile.visibilityEnabled && !updatedProfile.visibilityEnabled) {
                            DrivingModeController.stop(context)
                            scope.launch { runCatching { authRepository.deleteLocation() } }
                        }
                        profile = updatedProfile
                    },
                    onBack = { showProfile = false }
                )
            } else {
                HomeScreen(
                    incomingMessageRequest = incomingRequest,
                    visibilityEnabled = profile.visibilityEnabled,
                    onLocationUpload = authRepository::updateLocation,
                    onNearbyDriversLoad = authRepository::getNearbyDrivers,
                    onMessageRequestSend = { recipientUserId ->
                        authRepository.sendMessageRequest(recipientUserId)
                    },
                    drivingModeActive = drivingModeActive,
                    onStartDriving = { DrivingModeController.start(context) },
                    onStopDriving = { DrivingModeController.stop(context) },
                    onOpenProfile = { showProfile = true },
                    onLogout = {
                        DrivingModeController.stop(context)
                        scope.launch {
                            runCatching { authRepository.deleteLocation() }
                            PushTokenManager.unregisterCurrentDevice()
                            authRepository.logout()
                        }
                    }
                )
            }
        }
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
