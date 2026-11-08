package com.example.trafficjam.ui.chat

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.chat.ChatMessage
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.model.chat.Game
import com.example.trafficjam.model.chat.GameType
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.location.ChatInputPolicy
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.service.voice.VoiceRecording
import com.example.trafficjam.ui.components.Avatar
import com.example.trafficjam.ui.components.ratingActions
import com.example.trafficjam.ui.moderation.moderationRejection
import com.example.trafficjam.ui.moderation.moderationRejectionText
import com.example.trafficjam.ui.components.DrivingVoiceBar
import com.example.trafficjam.ui.components.HoldToTalkButton
import com.example.trafficjam.ui.components.VoiceMessageContent
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.components.formatDistance
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import retrofit2.HttpException

private const val MAX_MESSAGE_LENGTH = 1000

@Composable
fun ChatScreen(
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    conversationId: String,
    otherUser: ChatUser,
    ownUserId: String,
    onBlocked: () -> Unit,
    onBack: () -> Unit,
    otherDriver: NearbyDriver? = null,
    startWithGamePicker: Boolean = false
) {
    BackHandler(onBack = onBack)
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    val listState = rememberLazyListState()
    var messages by remember(conversationId) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var nextBefore by remember(conversationId) { mutableStateOf<String?>(null) }
    var initialLoadDone by remember(conversationId) { mutableStateOf(false) }
    var loadFailed by remember(conversationId) { mutableStateOf(false) }
    var loadingOlder by remember { mutableStateOf(false) }
    var draft by rememberSaveable(conversationId) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var showRating by remember { mutableStateOf(false) }
    val lastDrivingAtMillis by DrivingModeController.lastDrivingAtMillis.collectAsState()
    val passengerMode by DrivingModeController.passengerMode.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val canType = ChatInputPolicy.canType(passengerMode, lastDrivingAtMillis, nowMillis)
    var game by remember(conversationId) { mutableStateOf<Game?>(null) }
    var overlayDismissedGameId by rememberSaveable(conversationId) { mutableStateOf<String?>(null) }
    var gameBusy by remember { mutableStateOf(false) }
    var showGamePicker by rememberSaveable(conversationId) { mutableStateOf(startWithGamePicker) }

    LaunchedEffect(conversationId) {
        try {
            val current = authRepository.getCurrentGame(conversationId)
            // An old result should not pop up again when the chat is opened.
            if (current != null && current.status !in OPEN_GAME_STATUSES) overlayDismissedGameId = current.id
            game = current
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // The chat stays usable without games.
        }
    }
    LaunchedEffect(realtimeClient, conversationId) {
        realtimeClient.gameUpdates.collect { update ->
            if (update.conversationId == conversationId) game = newerGame(game, update)
        }
    }

    var askHangmanWord by remember { mutableStateOf(false) }

    fun runGameAction(badRequestMessage: Int = R.string.chat_game_action_failed, action: suspend () -> Game) {
        if (gameBusy) return
        gameBusy = true
        scope.launch {
            try {
                val updated = action()
                game = newerGame(game, updated)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (error is HttpException && error.code() == 403) {
                    onBlocked()
                    return@launch
                }
                snackbarHostState.showSnackbar(
                    resources.getString(
                        when ((error as? HttpException)?.code()) {
                            409 -> R.string.chat_game_changed
                            400 -> badRequestMessage
                            else -> R.string.chat_game_action_failed
                        }
                    )
                )
                runCatching { game = authRepository.getCurrentGame(conversationId) }
            } finally {
                gameBusy = false
            }
        }
    }

    fun invite(type: GameType) {
        if (type == GameType.HANGMAN) askHangmanWord = true
        else runGameAction { authRepository.inviteToGame(conversationId, type) }
    }

    fun openGamePicker() {
        val current = game
        when {
            current != null && current.status in OPEN_GAME_STATUSES -> {
                overlayDismissedGameId = null
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.chat_game_running)) }
            }
            !canType -> scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.only_stopped_or_passenger)) }
            else -> showGamePicker = true
        }
    }

    LaunchedEffect(Unit) {
        // Re-evaluates the driving lock when location updates pause while standing still.
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(2_000L)
        }
    }

    suspend fun loadLatest() {
        try {
            val page = authRepository.getMessages(conversationId)
            messages = mergeMessages(messages, page.messages)
            if (!initialLoadDone) nextBefore = page.nextBefore
            initialLoadDone = true
            loadFailed = false
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (error is HttpException && error.code() == 403) {
                onBlocked()
                return
            }
            loadFailed = true
        }
    }

    LaunchedEffect(conversationId) { loadLatest() }
    LaunchedEffect(realtimeClient, conversationId) {
        realtimeClient.chatMessages.collect { message ->
            if (message.conversationId == conversationId) {
                messages = mergeMessages(messages, listOf(message))
                if (message.senderUserId != ownUserId) {
                    runCatching { authRepository.markConversationRead(conversationId) }
                }
            }
        }
    }

    val currentGame = game
    val showInviteCard = currentGame != null && (currentGame.status == "invited" ||
        (currentGame.status == "active" && currentGame.id == overlayDismissedGameId))
    LaunchedEffect(messages.lastOrNull()?.id, showInviteCard) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size + 1)
    }

    fun sendVoice(recording: VoiceRecording) {
        if (sending) return
        sending = true
        scope.launch {
            try {
                val message = authRepository.sendVoiceMessage(conversationId, recording.audio, recording.durationMs)
                messages = mergeMessages(messages, listOf(message))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val rejection = moderationRejection(error)
                if (rejection != null) snackbarHostState.showSnackbar(moderationRejectionText(resources, rejection))
                else if (error is HttpException && error.code() == 403) onBlocked()
                else snackbarHostState.showSnackbar(resources.getString(R.string.chat_voice_failed))
            } finally {
                sending = false
            }
        }
    }

    fun send() {
        val body = draft.trim()
        if (body.isEmpty() || sending || !canType) return
        sending = true
        scope.launch {
            try {
                val message = authRepository.sendChatMessage(conversationId, body)
                messages = mergeMessages(messages, listOf(message))
                draft = ""
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val rejection = moderationRejection(error)
                if (rejection != null) {
                    snackbarHostState.showSnackbar(moderationRejectionText(resources, rejection))
                } else if (error is HttpException && error.code() == 403) {
                    onBlocked()
                } else {
                    snackbarHostState.showSnackbar(resources.getString(R.string.chat_send_failed))
                }
            } finally {
                sending = false
            }
        }
    }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            ChatHeader(
                otherUser = otherUser,
                otherDriver = otherDriver,
                onBack = onBack,
                onGame = ::openGamePicker,
                menuOpen = menuOpen,
                onMenuOpenChange = { menuOpen = it },
                onReport = { menuOpen = false; showReport = true },
                onRate = { menuOpen = false; showRating = true },
                onBlock = { menuOpen = false; confirmBlock = true }
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !initialLoadDone && loadFailed -> ErrorWithRetry(
                        message = stringResource(R.string.chat_load_failed),
                        onRetry = { scope.launch { loadLatest() } },
                        modifier = Modifier.align(Alignment.Center)
                    )
                    !initialLoadDone -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
                    ) {
                        item {
                            val before = nextBefore
                            if (before != null) {
                                TextButton(
                                    onClick = {
                                        if (loadingOlder) return@TextButton
                                        loadingOlder = true
                                        scope.launch {
                                            try {
                                                val page = authRepository.getMessages(conversationId, before)
                                                messages = mergeMessages(messages, page.messages)
                                                nextBefore = page.nextBefore
                                            } catch (error: CancellationException) {
                                                throw error
                                            } catch (_: Exception) {
                                                snackbarHostState.showSnackbar(resources.getString(R.string.chat_older_failed))
                                            } finally {
                                                loadingOlder = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(stringResource(if (loadingOlder) R.string.common_loading else R.string.chat_load_older)) }
                            } else if (messages.isEmpty()) {
                                SystemLine(stringResource(R.string.chat_connected, otherUser.username))
                            }
                        }
                        items(messages, key = { it.id }) { message ->
                            if (message.isSystem) SystemLine(systemMessageText(resources, message.systemCode, message.systemArgs, message.body))
                            else MessageBubble(message, isOwn = message.senderUserId == ownUserId, loadVoice = authRepository::getVoiceAudio)
                        }
                        item {
                            if (showInviteCard && currentGame != null) {
                                GameInviteCard(
                                    game = currentGame,
                                    ownUserId = ownUserId,
                                    otherUsername = otherUser.username,
                                    canPlay = canType,
                                    busy = gameBusy,
                                    onAccept = {
                                        overlayDismissedGameId = null
                                        runGameAction { authRepository.answerGameInvite(currentGame.id, true) }
                                    },
                                    onDecline = { runGameAction { authRepository.answerGameInvite(currentGame.id, false) } },
                                    onWithdraw = { runGameAction { authRepository.endGame(currentGame.id) } },
                                    onOpen = { overlayDismissedGameId = null },
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
            }
            if (canType) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.panel)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(MAX_MESSAGE_LENGTH) },
                        placeholder = { Text(stringResource(R.string.chat_message_placeholder)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = colors.panel2,
                            focusedContainerColor = colors.panel2,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (draft.isBlank()) {
                        HoldToTalkButton(onRecorded = ::sendVoice, large = false, enabled = !sending)
                    } else Surface(
                        shape = CircleShape,
                        color = if (draft.isNotBlank() && !sending) colors.accent else colors.panel2,
                        enabled = !sending && draft.isNotBlank(),
                        onClick = ::send,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            TjIcon(R.drawable.ic_send, if (draft.isNotBlank()) Color.White else colors.muted, size = 20.dp)
                        }
                    }
                }
            } else {
                DrivingVoiceBar(
                    onRecorded = ::sendVoice,
                    onPassenger = { DrivingModeController.setPassengerMode(true) },
                    sending = sending
                )
            }
        }
    }

    if (currentGame != null && currentGame.id != overlayDismissedGameId &&
        (currentGame.status == "active" || currentGame.status == "finished")
    ) {
        GameOverlay(
            game = currentGame,
            ownUserId = ownUserId,
            otherUsername = otherUser.username,
            canPlay = canType,
            busy = gameBusy,
            onMove = { move -> runGameAction { authRepository.makeGameMove(currentGame.id, move) } },
            loadOwnShips = { gameId -> authRepository.getGameShips(gameId) },
            loadOwnWord = { gameId -> authRepository.getGameWord(gameId) },
            onPlayWord = { word ->
                runGameAction(badRequestMessage = R.string.word_chain_rejected) {
                    authRepository.playGameWord(currentGame.id, word)
                }
            },
            onTimeUp = {
                // Both apps ask when the time is over: whoever comes second just gets a refusal.
                scope.launch {
                    runCatching { authRepository.claimGameTimeout(currentGame.id) }
                        .onSuccess { updated -> game = newerGame(game, updated) }
                }
            },
            onEnd = { runGameAction { authRepository.endGame(currentGame.id) } },
            onRematch = {
                invite(currentGame.gameType ?: return@GameOverlay)
            },
            onClose = { overlayDismissedGameId = currentGame.id }
        )
    }

    if (showGamePicker) {
        GamePickerSheet(
            otherUsername = otherUser.username,
            onPick = { type ->
                showGamePicker = false
                invite(type)
            },
            onDismiss = { showGamePicker = false }
        )
    }

    if (askHangmanWord && canType) {
        HangmanWordDialog(
            onConfirm = { word ->
                askHangmanWord = false
                runGameAction(badRequestMessage = R.string.hangman_word_rejected) {
                    authRepository.inviteToGame(conversationId, GameType.HANGMAN, word)
                }
            },
            onDismiss = { askHangmanWord = false }
        )
    }

    if (confirmBlock) {
        ConfirmBlockDialog(
            username = otherUser.username,
            onDismiss = { confirmBlock = false },
            onConfirm = {
                confirmBlock = false
                scope.launch {
                    try {
                        authRepository.blockUser(otherUser.id)
                        onBlocked()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar(resources.getString(R.string.block_failed))
                    }
                }
            }
        )
    }
    if (showRating) {
        com.example.trafficjam.ui.components.RateDriverDialog(
            userId = otherUser.id,
            name = otherUser.username,
            actions = remember(authRepository) { authRepository.ratingActions() },
            canType = canType,
            onDismiss = { showRating = false }
        )
    }
    if (showReport) {
        ReportUserDialog(
            username = otherUser.username,
            onDismiss = { showReport = false },
            onReport = { reason ->
                showReport = false
                scope.launch {
                    val message = try {
                        authRepository.reportUser(otherUser.id, reason, conversationId, context = "chat")
                        resources.getString(R.string.report_user_thanks)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        resources.getString(R.string.report_user_failed)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        )
    }
}

@Composable
private fun ChatHeader(
    otherUser: ChatUser,
    otherDriver: NearbyDriver?,
    onBack: () -> Unit,
    onGame: () -> Unit,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onReport: () -> Unit,
    onRate: () -> Unit,
    onBlock: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    Surface(color = colors.panel, shadowElevation = 4.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Surface(shape = CircleShape, color = Color.Transparent, onClick = onBack) {
                TjIcon(R.drawable.ic_back, colors.text, modifier = Modifier.padding(10.dp))
            }
            Avatar(otherUser.id, otherUser.username, size = 40.dp, online = otherDriver?.online ?: false)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(otherUser.username, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    when {
                        otherDriver == null -> stringResource(R.string.chat_not_nearby)
                        else -> stringResource(if (otherDriver.online) R.string.common_online else R.string.common_offline) +
                            (otherDriver.approximateDistanceMeters?.let { stringResource(R.string.chat_distance, formatDistance(it)) } ?: "")
                    },
                    color = if (otherDriver?.online == true) colors.online else colors.muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.accent.copy(alpha = 0.12f),
                contentColor = colors.accent,
                onClick = onGame
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    TjIcon(R.drawable.ic_game, colors.accent, size = 18.dp)
                    Text(stringResource(R.string.chat_game), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
                }
            }
            Box {
                Surface(shape = CircleShape, color = Color.Transparent, onClick = { onMenuOpenChange(true) }) {
                    TjIcon(R.drawable.ic_more, colors.muted, modifier = Modifier.padding(10.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.rating_menu)) }, onClick = onRate)
                    DropdownMenuItem(text = { Text(stringResource(R.string.common_report)) }, onClick = onReport)
                    DropdownMenuItem(text = { Text(stringResource(R.string.common_block), color = colors.danger) }, onClick = onBlock)
                }
            }
        }
    }
}

@Composable
internal fun DrivingLockBar(onPassenger: () -> Unit) {
    val colors = TrafficJamTheme.colors
    Surface(
        color = colors.warning.copy(alpha = 0.10f),
        border = BorderStroke(2.dp, colors.warning),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.chat_driving_locked), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.chat_driving_still_see),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedButton(
                onClick = onPassenger,
                border = BorderStroke(1.dp, colors.warning),
                shape = RoundedCornerShape(12.dp)
            ) { Text(stringResource(R.string.passenger_button), color = colors.warning) }
        }
    }
}

@Composable
internal fun SystemLine(text: String) {
    val colors = TrafficJamTheme.colors
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = colors.muted,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .background(colors.panel2, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, isOwn: Boolean, loadVoice: suspend (String) -> ByteArray) {
    val colors = TrafficJamTheme.colors
    Box(Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isOwn) 18.dp else 4.dp,
                bottomEnd = if (isOwn) 4.dp else 18.dp
            ),
            color = if (isOwn) colors.accent else colors.panel,
            contentColor = if (isOwn) Color.White else colors.text,
            shadowElevation = if (isOwn) 0.dp else 1.dp,
            modifier = Modifier
                .align(if (isOwn) Alignment.CenterEnd else Alignment.CenterStart)
                .widthIn(max = 300.dp)
        ) {
            if (message.isVoice) {
                VoiceMessageContent(message.id, message.voiceDurationMs ?: 0, isOwn, loadVoice)
            } else {
                Text(message.body, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
    }
}

/**
 * REST responses and Socket.IO events can arrive in any order; keeps the most recent state of
 * the same game and always switches to a different (newer) game.
 */
internal fun newerGame(current: Game?, update: Game): Game =
    if (current == null || current.id != update.id) {
        if (current != null && current.createdAt > update.createdAt) current else update
    } else if (update.moveCount > current.moveCount ||
        (update.moveCount == current.moveCount && update.updatedAt >= current.updatedAt)
    ) {
        update
    } else {
        current
    }

/** Combines message lists without duplicates (REST and Socket.IO may deliver the same message). */
internal fun mergeMessages(existing: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> =
    (existing + incoming)
        .associateBy { it.id }
        .values
        .sortedWith(compareBy<ChatMessage> { it.createdAt }.thenBy { it.id })
