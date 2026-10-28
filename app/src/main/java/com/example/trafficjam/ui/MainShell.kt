package com.example.trafficjam.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.trafficjam.R
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.auth.UpdateProfileRequest
import com.example.trafficjam.model.auth.UserProfile
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.model.chat.MessageRequestSummary
import com.example.trafficjam.model.report.TrafficReport
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.service.push.NotificationTarget
import com.example.trafficjam.service.push.PushTokenManager
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.ui.chat.ChatOverview
import com.example.trafficjam.ui.chat.ChatScreen
import com.example.trafficjam.ui.chat.ChatsScreen
import com.example.trafficjam.ui.components.CountBadge
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.ui.jam.JamChatScreen
import com.example.trafficjam.ui.map.MapScreen
import kotlinx.coroutines.delay
import com.example.trafficjam.ui.profile.ProfileScreen
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

private enum class MainTab { MAP, CHATS, ME }

private val TAB_BAR_HEIGHT = 68.dp

/** Logged-in app: map always underneath, "Chats" and "Ich" tabs and the chat on top. */
@Composable
internal fun MainShell(
    loggedInProfile: UserProfile,
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    firebaseEnabled: Boolean,
    notificationTarget: StateFlow<NotificationTarget?>,
    onNotificationTargetHandled: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = TrafficJamTheme.colors
    val drivingModeActive by DrivingModeController.active.collectAsState()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val snackbarHostState = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableStateOf(MainTab.MAP) }
    var chatConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var chatOtherUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var chatOtherUsername by rememberSaveable { mutableStateOf<String?>(null) }
    var chatStartsWithGame by rememberSaveable { mutableStateOf(false) }
    var profile by remember(loggedInProfile.id) { mutableStateOf(loggedInProfile) }
    var overview by remember { mutableStateOf(ChatOverview()) }
    var overviewReloadKey by remember { mutableIntStateOf(0) }
    var nearbyDrivers by remember { mutableStateOf<List<NearbyDriver>>(emptyList()) }
    var answeringRequestId by remember { mutableStateOf<String?>(null) }
    var jamGroups by remember { mutableStateOf<List<JamGroup>>(emptyList()) }
    var jamReloadKey by remember { mutableIntStateOf(0) }
    var openJamGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var trafficReports by remember { mutableStateOf<List<TrafficReport>>(emptyList()) }
    var reportReloadKey by remember { mutableIntStateOf(0) }

    fun openChat(conversation: ConversationSummary, startGame: Boolean = false) {
        chatConversationId = conversation.id
        chatOtherUserId = conversation.otherUser.id
        chatOtherUsername = conversation.otherUser.username
        chatStartsWithGame = startGame
    }

    fun closeChat() {
        chatConversationId = null
        overviewReloadKey++
    }

    LaunchedEffect(loggedInProfile.id, overviewReloadKey) {
        try {
            overview = ChatOverview(
                conversations = authRepository.getConversations(),
                requests = authRepository.getMessageRequests(),
                loaded = true
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            overview = overview.copy(loadFailed = true)
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.incomingMessageRequests.collect {
            overviewReloadKey++
            snackbarHostState.showSnackbar("Neue Chat-Anfrage von ${it.senderUsername}")
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.answeredMessageRequests.collect {
            overviewReloadKey++
            snackbarHostState.showSnackbar(
                if (it.accepted) "${it.recipientUsername} hat deine Anfrage angenommen."
                else "${it.recipientUsername} hat deine Anfrage abgelehnt."
            )
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.chatMessages.collect { overviewReloadKey++ }
    }

    LaunchedEffect(loggedInProfile.id, jamReloadKey) {
        // Jam groups change slowly; the server detects them every 30 seconds.
        while (true) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                runCatching { authRepository.getJamGroups() }.onSuccess { jamGroups = it }
            }
            delay(15_000L)
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.jamMessages.collect { if (it.groupId != openJamGroupId) jamReloadKey++ }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.jamJoined.collect {
            jamReloadKey++
            snackbarHostState.showSnackbar("Du stehst im Stau – du wurdest automatisch zur Stau-Gruppe hinzugefügt.")
        }
    }

    LaunchedEffect(loggedInProfile.id, reportReloadKey) {
        // Socket hints reload right away; polling catches reports that came into the radius by driving.
        while (true) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                runCatching { authRepository.getTrafficReports() }.onSuccess { trafficReports = it }
            }
            delay(20_000L)
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.trafficReportChanges.collect { reportReloadKey++ }
    }

    fun joinJam(group: JamGroup) {
        scope.launch {
            try {
                authRepository.joinJamGroup(group.id)
                jamReloadKey++
                openJamGroupId = group.id
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                snackbarHostState.showSnackbar("Beitreten hat nicht funktioniert.")
            }
        }
    }

    val pendingNotificationTarget by notificationTarget.collectAsState()
    LaunchedEffect(pendingNotificationTarget, loggedInProfile.id) {
        val target = pendingNotificationTarget ?: return@LaunchedEffect
        onNotificationTargetHandled()
        when (target) {
            is NotificationTarget.JamGroup -> {
                chatConversationId = null
                openJamGroupId = target.groupId
                jamReloadKey++
            }
            NotificationTarget.Requests -> {
                chatConversationId = null
                tab = MainTab.CHATS
            }
            is NotificationTarget.Conversation -> {
                val conversation = runCatching { authRepository.getConversations() }
                    .getOrNull()
                    ?.firstOrNull { it.id == target.conversationId }
                if (conversation != null) openChat(conversation) else tab = MainTab.CHATS
            }
        }
    }

    LaunchedEffect(loggedInProfile.id, firebaseEnabled) {
        if (firebaseEnabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            PushTokenManager.registerCurrentDevice()
        }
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
                Lifecycle.Event.ON_START -> {
                    connect()
                    overviewReloadKey++
                }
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

    fun answerRequest(request: MessageRequestSummary, accept: Boolean) {
        if (answeringRequestId != null) return
        answeringRequestId = request.id
        scope.launch {
            try {
                val result = authRepository.answerMessageRequest(request.id, accept)
                overviewReloadKey++
                val conversation = result.conversation
                if (accept && conversation != null) {
                    openChat(conversation)
                } else {
                    snackbarHostState.showSnackbar("Anfrage von ${request.otherUser.username} abgelehnt.")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                overviewReloadKey++
                snackbarHostState.showSnackbar(
                    if (error is HttpException && error.code() == 409) "Diese Anfrage wurde bereits beantwortet."
                    else "Antwort konnte nicht gesendet werden."
                )
            } finally {
                answeringRequestId = null
            }
        }
    }

    fun updateProfile(updatedProfile: UserProfile) {
        if (profile.visibilityEnabled && !updatedProfile.visibilityEnabled) {
            DrivingModeController.stop(context)
            scope.launch { runCatching { authRepository.deleteLocation() } }
        }
        profile = updatedProfile
    }

    val navigationBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabContentPadding = PaddingValues(bottom = TAB_BAR_HEIGHT + navigationBarPadding)

    Box(Modifier.fillMaxSize()) {
        MapScreen(
            profile = profile,
            overview = overview,
            contentPadding = tabContentPadding,
            onLocationUpload = if (drivingModeActive) null else authRepository::updateLocation,
            onNearbyDriversLoad = authRepository::getNearbyDrivers,
            onNearbyDriversChanged = { nearbyDrivers = it },
            onMessageRequestSend = { recipientUserId ->
                authRepository.sendMessageRequest(recipientUserId)
                overviewReloadKey++
            },
            onAcceptRequest = { answerRequest(it, accept = true) },
            onRadiusChange = { meters ->
                scope.launch {
                    try {
                        updateProfile(authRepository.updateProfile(UpdateProfileRequest(nearbyRadiusMeters = meters)).user)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Der Umkreis konnte nicht gespeichert werden.")
                    }
                }
            },
            onOpenChat = { openChat(it) },
            onStartGame = { openChat(it, startGame = true) },
            onOpenProfile = { tab = MainTab.ME },
            // Ended jams stay only in the chat list until their group closes.
            jamGroups = jamGroups.filter { !it.isOver },
            onOpenJam = { openJamGroupId = it.id },
            onJoinJam = ::joinJam,
            drivingModeActive = drivingModeActive,
            onStartDriving = { DrivingModeController.start(context) },
            onStopDriving = { DrivingModeController.stop(context) },
            onBlockUser = { userId ->
                authRepository.blockUser(userId)
                overviewReloadKey++
            },
            onReportUser = { userId, reason -> authRepository.reportUser(userId, reason) },
            trafficReports = trafficReports,
            onCreateReport = { type, text, place ->
                authRepository.createTrafficReport(type, text, place).also { reportReloadKey++ }
            },
            onCreateVoiceReport = { turns ->
                authRepository.createVoiceReport(turns).also { reportReloadKey++ }
            },
            onUploadReportPhoto = { reportId, jpeg ->
                authRepository.uploadTrafficReportPhoto(reportId, jpeg)
                reportReloadKey++
            },
            onLoadReportPhoto = authRepository::getTrafficReportPhoto,
            onVoteReport = { reportId, stillThere ->
                authRepository.voteTrafficReport(reportId, stillThere)
                reportReloadKey++
            },
            onDeleteReport = { reportId ->
                authRepository.deleteTrafficReport(reportId)
                trafficReports = trafficReports.filterNot { it.id == reportId }
                reportReloadKey++
            },
            onReportAbuse = { reportId, reason -> authRepository.reportTrafficReport(reportId, reason) },
            modifier = Modifier.fillMaxSize()
        )

        // Surfaces block touches from reaching the map underneath.
        when (tab) {
            MainTab.CHATS -> Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
                ChatsScreen(
                    overview = overview,
                    ownUserId = profile.id,
                    nearbyDrivers = nearbyDrivers,
                    answeringRequestId = answeringRequestId,
                    onOpenChat = { openChat(it) },
                    onAnswerRequest = ::answerRequest,
                    onRetry = { overviewReloadKey++ },
                    jamGroups = jamGroups,
                    onOpenJam = { openJamGroupId = it.id },
                    contentPadding = PaddingValues(bottom = TAB_BAR_HEIGHT + navigationBarPadding + 16.dp)
                )
            }
            MainTab.ME -> Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
                ProfileScreen(
                    profile = profile,
                    authRepository = authRepository,
                    onProfileUpdated = ::updateProfile,
                    onLogout = {
                        DrivingModeController.stop(context)
                        scope.launch {
                            runCatching { authRepository.deleteLocation() }
                            PushTokenManager.unregisterCurrentDevice()
                            authRepository.logout()
                        }
                    },
                    // The server already removed sessions, location and push tokens with the account.
                    onAccountDeleted = { DrivingModeController.stop(context) },
                    contentPadding = tabContentPadding
                )
            }
            MainTab.MAP -> Unit
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (tab != MainTab.MAP) {
                SnackbarHost(snackbarHostState, Modifier.padding(horizontal = 8.dp))
            }
            TabBar(
                selected = tab,
                chatsBadge = overview.badgeCount + jamGroups.filter { it.isMember }.sumOf { it.unreadCount },
                onSelect = { tab = it }
            )
        }
        if (tab == MainTab.MAP) {
            SnackbarHost(
                snackbarHostState,
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 160.dp, start = 8.dp, end = 8.dp)
            )
        }

        jamGroups.firstOrNull { it.id == openJamGroupId }?.let { group ->
            JamChatScreen(
                authRepository = authRepository,
                realtimeClient = realtimeClient,
                group = group,
                ownUserId = profile.id,
                nearbyDrivers = nearbyDrivers,
                onLeft = {
                    openJamGroupId = null
                    jamReloadKey++
                },
                onBack = {
                    openJamGroupId = null
                    jamReloadKey++
                }
            )
        }

        val conversationId = chatConversationId
        val otherUserId = chatOtherUserId
        val otherUsername = chatOtherUsername
        if (conversationId != null && otherUserId != null && otherUsername != null) {
            ChatScreen(
                authRepository = authRepository,
                realtimeClient = realtimeClient,
                conversationId = conversationId,
                otherUser = ChatUser(otherUserId, otherUsername),
                ownUserId = profile.id,
                otherDriver = nearbyDrivers.firstOrNull { it.id == otherUserId },
                startWithGamePicker = chatStartsWithGame,
                onBlocked = ::closeChat,
                onBack = ::closeChat
            )
        }
    }
}

@Composable
private fun TabBar(selected: MainTab, chatsBadge: Int, onSelect: (MainTab) -> Unit) {
    val colors = TrafficJamTheme.colors
    Surface(color = colors.panel, shadowElevation = 12.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .navigationBarsPadding()
                .height(TAB_BAR_HEIGHT)
                .fillMaxWidth()
        ) {
            TabItem("Karte", R.drawable.ic_tab_map, selected == MainTab.MAP, 0) { onSelect(MainTab.MAP) }
            TabItem("Chats", R.drawable.ic_tab_chats, selected == MainTab.CHATS, chatsBadge) { onSelect(MainTab.CHATS) }
            TabItem("Ich", R.drawable.ic_tab_me, selected == MainTab.ME, 0) { onSelect(MainTab.ME) }
        }
    }
}

@Composable
private fun TabItem(label: String, @DrawableRes icon: Int, selected: Boolean, badge: Int, onClick: () -> Unit) {
    val colors = TrafficJamTheme.colors
    val tint = if (selected) colors.accent else colors.muted
    Surface(
        color = if (selected) colors.accent.copy(alpha = 0.10f) else colors.panel,
        shape = RoundedCornerShape(16.dp),
        onClick = onClick
    ) {
        Box(Modifier.padding(horizontal = 22.dp, vertical = 6.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TjIcon(icon, tint)
                Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
            }
            CountBadge(
                badge,
                colors.danger,
                Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-4).dp)
            )
        }
    }
}
