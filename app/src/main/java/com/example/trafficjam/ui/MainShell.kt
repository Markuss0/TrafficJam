package com.example.trafficjam.ui

import com.example.trafficjam.service.location.JamAheadMonitor
import com.example.trafficjam.ui.jam.JamAheadBanner
import com.example.trafficjam.ui.jam.RescueLaneHint
import com.example.trafficjam.ui.jam.JamInviteBanner
import com.example.trafficjam.service.push.MessageNotifications
import com.example.trafficjam.service.radio.RadioModeration
import androidx.compose.ui.res.stringResource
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
import com.example.trafficjam.ui.components.ratingActions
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
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.ui.chat.ChatOverview
import com.example.trafficjam.ui.chat.ChatScreen
import com.example.trafficjam.ui.chat.ChatsScreen
import com.example.trafficjam.ui.components.CountBadge
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.ui.jam.JamChatScreen
import com.example.trafficjam.ui.map.MapScreen
import com.example.trafficjam.model.radio.ActiveRadioChannel
import com.example.trafficjam.model.radio.DEFAULT_RANGE_KM
import com.example.trafficjam.model.radio.RadioStatus
import com.example.trafficjam.service.radio.RadioPlayer
import com.example.trafficjam.service.voice.VoiceRecording
import com.example.trafficjam.ui.chat.ReportUserDialog
import com.example.trafficjam.ui.chat.ConfirmBlockDialog
import com.example.trafficjam.ui.moderation.AdminReportsScreen
import com.example.trafficjam.ui.moderation.moderationNoticeText
import com.example.trafficjam.ui.moderation.moderationRejection
import com.example.trafficjam.ui.moderation.moderationRejectionText
import com.example.trafficjam.ui.radio.RadioNowPlayingBanner
import com.example.trafficjam.ui.radio.RadioSheet
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.statusBarsPadding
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
    val resources = context.resources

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
    // Hidden right away; the server answer only arrives with the next reload.
    var declinedJamIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Rescue lane reminder: once per jam the driver is invited to or part of, also across restarts.
    val jamHintPreferences = remember(context) { context.getSharedPreferences("jam-hints", android.content.Context.MODE_PRIVATE) }
    var showRescueLaneHint by remember { mutableStateOf(false) }
    var jamAheadMeters by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) JamAheadMonitor.appVisible = true
            if (event == Lifecycle.Event.ON_STOP) JamAheadMonitor.appVisible = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            JamAheadMonitor.appVisible = false
        }
    }
    LaunchedEffect(Unit) { JamAheadMonitor.warnings.collect { jamAheadMeters = it.distanceMeters } }
    LaunchedEffect(jamAheadMeters) {
        if (jamAheadMeters != null) {
            delay(JAM_AHEAD_VISIBLE_MILLIS)
            jamAheadMeters = null
        }
    }
    var openJamGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var trafficReports by remember { mutableStateOf<List<TrafficReport>>(emptyList()) }
    var pois by remember { mutableStateOf<List<com.example.trafficjam.model.poi.Poi>>(emptyList()) }
    var reportReloadKey by remember { mutableIntStateOf(0) }
    // CB radio: own channel and range are remembered on the phone and sent again after a restart.
    val radioPreferences = remember(context) { context.getSharedPreferences("radio-settings", android.content.Context.MODE_PRIVATE) }
    var radioStatus by remember { mutableStateOf<RadioStatus?>(null) }
    var activeRadioChannels by remember { mutableStateOf<List<ActiveRadioChannel>>(emptyList()) }
    var recentRadioSenders by remember { mutableStateOf<List<ChatUser>>(emptyList()) }
    var showRadio by rememberSaveable { mutableStateOf(false) }
    var radioSending by remember { mutableStateOf(false) }
    var radioReportCandidate by remember { mutableStateOf<ChatUser?>(null) }
    var radioBlockCandidate by remember { mutableStateOf<ChatUser?>(null) }
    var showAdmin by rememberSaveable { mutableStateOf(false) }

    fun updateRadio(channel: String?, rangeKm: Int? = null) {
        scope.launch {
            try {
                val status = authRepository.setRadioChannel(channel, rangeKm)
                radioStatus = status
                radioPreferences.edit().putString("channel", status.channel).putInt("rangeKm", status.rangeKm).apply()
                if (status.channel == null) RadioPlayer.clearChannelMessages()
                activeRadioChannels = authRepository.getActiveRadioChannels()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                snackbarHostState.showSnackbar(
                    resources.getString(if (error is HttpException && error.code() == 400) R.string.radio_invalid_channel else R.string.radio_unreachable)
                )
            }
        }
    }

    fun sendChannelRadio(recording: VoiceRecording) {
        val channel = radioStatus?.channel ?: return
        if (radioSending) return
        radioSending = true
        scope.launch {
            try {
                val result = authRepository.sendRadio(channel, null, recording.audio, recording.durationMs)
                RadioModeration.checkAfterSending(context, authRepository, recording.audio)
                snackbarHostState.showSnackbar(
                    if (result.listeners == 0) resources.getString(R.string.radio_nobody_range) else resources.getString(R.string.radio_sent, result.listeners)
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                snackbarHostState.showSnackbar(
                    moderationRejection(error)?.let { moderationRejectionText(resources, it) }
                        ?: if (error is HttpException && error.code() == 429) resources.getString(R.string.radio_too_many)
                        else resources.getString(R.string.radio_send_failed)
                )
            } finally {
                radioSending = false
            }
        }
    }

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
            snackbarHostState.showSnackbar(resources.getString(R.string.shell_new_request, it.senderUsername))
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.answeredMessageRequests.collect {
            overviewReloadKey++
            snackbarHostState.showSnackbar(
                resources.getString(
                    if (it.accepted) R.string.shell_request_accepted else R.string.shell_request_rejected,
                    it.recipientUsername
                )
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
    LaunchedEffect(loggedInProfile.id) {
        RadioPlayer.init(context)
        val savedChannel = radioPreferences.getString("channel", null)
        val savedRange = radioPreferences.getInt("rangeKm", DEFAULT_RANGE_KM)
        if (savedChannel != null) updateRadio(savedChannel, savedRange)
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.radioTransmissions.collect { transmission ->
            if (transmission.senderUserId == loggedInProfile.id) return@collect
            val sender = ChatUser(transmission.senderUserId, transmission.senderName)
            recentRadioSenders = (listOf(sender) + recentRadioSenders.filter { it.id != sender.id }).take(5)
            RadioPlayer.enqueue(transmission)
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.moderationNotices.collect { notice ->
            snackbarHostState.showSnackbar(moderationNoticeText(resources, notice.step, notice.mutedUntil))
        }
    }
    var ownRoad by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showRadio) {
        // Road for the trucker channel, looked up by the server in OpenStreetMap (no geocoder on the phone).
        if (showRadio) runCatching { authRepository.getOwnRoad() }.onSuccess { ownRoad = it }
    }
    LaunchedEffect(showRadio) {
        // While the radio panel is open, keep the listener numbers fresh.
        while (showRadio) {
            runCatching { radioStatus = authRepository.getRadioStatus() }
            runCatching { activeRadioChannels = authRepository.getActiveRadioChannels() }
            delay(15_000L)
        }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.jamInvited.collect { jamReloadKey++ }
    }
    LaunchedEffect(realtimeClient, loggedInProfile.id) {
        realtimeClient.routeJams.collect { notice ->
            snackbarHostState.showSnackbar(resources.getString(R.string.route_jam_notice, notice.routeName))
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
    LaunchedEffect(loggedInProfile.id) {
        // Places change rarely; the server loads missing map areas in the background, so ask again every minute.
        while (true) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                runCatching { authRepository.getPois() }.onSuccess { pois = it }
            }
            delay(60_000L)
        }
    }

    fun declineJam(group: JamGroup) {
        declinedJamIds = declinedJamIds + group.id
        MessageNotifications.cancelJamInvite(context, group.id)
        scope.launch {
            runCatching { authRepository.declineJamInvite(group.id) }
            jamReloadKey++
        }
    }

    fun joinJam(group: JamGroup) {
        scope.launch {
            try {
                authRepository.joinJamGroup(group.id)
                MessageNotifications.cancelJamInvite(context, group.id)
                jamReloadKey++
                openJamGroupId = group.id
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                snackbarHostState.showSnackbar(resources.getString(R.string.jam_join_failed))
            }
        }
    }

    LaunchedEffect(jamGroups) {
        val seen = jamHintPreferences.getStringSet("rescueLaneSeen", emptySet()).orEmpty()
        val current = jamGroups.filter { (it.isMember || it.invited) && !it.isOver }.map { it.id }.toSet()
        if ((current - seen).isNotEmpty()) {
            showRescueLaneHint = true
            // Groups that are gone are dropped, so the stored list does not keep growing.
            jamHintPreferences.edit().putStringSet("rescueLaneSeen", current).apply()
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
                    snackbarHostState.showSnackbar(resources.getString(R.string.shell_request_declined_by_you, request.otherUser.username))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                overviewReloadKey++
                snackbarHostState.showSnackbar(
                    resources.getString(
                        if (error is HttpException && error.code() == 409) R.string.shell_request_already_answered
                        else R.string.shell_answer_failed
                    )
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
                        snackbarHostState.showSnackbar(resources.getString(R.string.shell_radius_failed))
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
            loadDriverStats = { userId -> authRepository.getDriverStats(userId) },
            ratingActions = remember(authRepository) { authRepository.ratingActions() },
            drivingModeActive = drivingModeActive,
            onStartDriving = { DrivingModeController.start(context) },
            onStopDriving = { DrivingModeController.stop(context) },
            onBlockUser = { userId ->
                authRepository.blockUser(userId)
                overviewReloadKey++
            },
            onReportUser = { userId, reason -> authRepository.reportUser(userId, reason, context = "map") },
            trafficReports = trafficReports,
            pois = pois,
            onCreateReport = { type, text, place ->
                authRepository.createTrafficReport(type, text, place).also { reportReloadKey++ }
            },
            onOpenRadio = { showRadio = true },
            radioOn = radioStatus?.channel != null,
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
                    onOpenAdmin = { showAdmin = true },
                    onLogout = {
                        DrivingModeController.stop(context)
                        scope.launch {
                            runCatching { authRepository.deleteLocation() }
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

        // Not over an open chat: it would hide the header there.
        if (openJamGroupId == null && chatConversationId == null) {
            jamGroups.firstOrNull { it.invited && !it.isMember && it.id !in declinedJamIds }?.let { group ->
                JamInviteBanner(
                    group = group,
                    onJoin = { joinJam(group) },
                    onDecline = { declineJam(group) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 62.dp, start = 12.dp, end = 12.dp)
                        .zIndex(2f)
                )
            }
        }

        jamAheadMeters?.let { meters ->
            JamAheadBanner(
                distanceMeters = meters,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 62.dp, start = 12.dp, end = 12.dp)
                    .zIndex(4f)
            )
        }

        if (showRescueLaneHint) {
            RescueLaneHint(
                onClose = { showRescueLaneHint = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp)
                    .zIndex(3f)
            )
        }

        RadioNowPlayingBanner(
            groupNames = jamGroups.associate { it.id to it.name },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 4.dp)
                .zIndex(2f)
        )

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

        if (showRadio) {
            RadioSheet(
                status = radioStatus,
                road = ownRoad,
                activeChannels = activeRadioChannels,
                recentSenders = recentRadioSenders,
                sending = radioSending,
                onSelectChannel = { updateRadio(it, radioStatus?.rangeKm) },
                onRangeChange = { updateRadio(radioStatus?.channel, it) },
                onTransmit = ::sendChannelRadio,
                onReport = { radioReportCandidate = it },
                onBlock = { radioBlockCandidate = it },
                livePanel = { channel ->
                    com.example.trafficjam.ui.live.LivePanel(
                        key = "channel:$channel",
                        label = com.example.trafficjam.model.radio.radioChannelLabel(LocalContext.current.resources, channel),
                        requestAccess = { authRepository.getLiveAccess(channel = channel) },
                        onReport = { id, name -> radioReportCandidate = ChatUser(id, name) },
                        onBlock = { id, name -> radioBlockCandidate = ChatUser(id, name) }
                    )
                },
                onDismiss = { showRadio = false }
            )
        }
        radioBlockCandidate?.let { candidate ->
            ConfirmBlockDialog(
                username = candidate.username,
                onConfirm = {
                    radioBlockCandidate = null
                    RadioPlayer.setUserMuted(candidate.id, true)
                    scope.launch {
                        val message = try {
                            authRepository.blockUser(candidate.id)
                            resources.getString(R.string.user_is_blocked, candidate.username)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            resources.getString(R.string.block_failed)
                        }
                        snackbarHostState.showSnackbar(message)
                    }
                },
                onDismiss = { radioBlockCandidate = null }
            )
        }
        if (showAdmin) AdminReportsScreen(authRepository = authRepository, onBack = { showAdmin = false })
        radioReportCandidate?.let { candidate ->
            ReportUserDialog(
                username = candidate.username,
                onReport = { reason ->
                    radioReportCandidate = null
                    RadioPlayer.setUserMuted(candidate.id, true)
                    scope.launch {
                        val message = try {
                            authRepository.reportUser(candidate.id, reason, context = "radio")
                            resources.getString(R.string.radio_reported_muted, candidate.username)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            resources.getString(R.string.report_failed)
                        }
                        snackbarHostState.showSnackbar(message)
                    }
                },
                onDismiss = { radioReportCandidate = null }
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
            TabItem(stringResource(R.string.tab_map), R.drawable.ic_tab_map, selected == MainTab.MAP, 0) { onSelect(MainTab.MAP) }
            TabItem(stringResource(R.string.tab_chats), R.drawable.ic_tab_chats, selected == MainTab.CHATS, chatsBadge) { onSelect(MainTab.CHATS) }
            TabItem(stringResource(R.string.tab_me), R.drawable.ic_tab_me, selected == MainTab.ME, 0) { onSelect(MainTab.ME) }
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

private const val JAM_AHEAD_VISIBLE_MILLIS = 10_000L
