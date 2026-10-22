package com.example.trafficjam.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.trafficjam.model.chat.ChatMessage
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.location.ChatInputPolicy
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import retrofit2.HttpException

private const val MAX_MESSAGE_LENGTH = 1000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    conversationId: String,
    otherUser: ChatUser,
    ownUserId: String,
    onBlocked: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var messages by remember(conversationId) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var nextBefore by remember(conversationId) { mutableStateOf<String?>(null) }
    var initialLoadDone by remember(conversationId) { mutableStateOf(false) }
    var loadFailed by remember(conversationId) { mutableStateOf(false) }
    var loadingOlder by remember { mutableStateOf(false) }
    var draft by rememberSaveable(conversationId) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var passengerConfirmed by rememberSaveable(conversationId) { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    val lastDrivingAtMillis by DrivingModeController.lastDrivingAtMillis.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val canType = ChatInputPolicy.canType(passengerConfirmed, lastDrivingAtMillis, nowMillis)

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
            }
        }
    }
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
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
                if (error is HttpException && error.code() == 403) {
                    onBlocked()
                } else {
                    snackbarHostState.showSnackbar("Nachricht konnte nicht gesendet werden.")
                }
            } finally {
                sending = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(otherUser.username) },
                navigationIcon = { TextButton(onClick = onBack) { Text("Zurück") } },
                actions = {
                    Box {
                        TextButton(onClick = { menuOpen = true }) { Text("Mehr") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Melden") },
                                onClick = { menuOpen = false; showReport = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Blockieren") },
                                onClick = { menuOpen = false; confirmBlock = true }
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !initialLoadDone && loadFailed -> ErrorWithRetry(
                        message = "Nachrichten konnten nicht geladen werden.",
                        onRetry = { scope.launch { loadLatest() } },
                        modifier = Modifier.align(Alignment.Center)
                    )
                    !initialLoadDone -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    messages.isEmpty() -> Text(
                        "Sag hallo zu ${otherUser.username}!",
                        modifier = Modifier.align(Alignment.Center)
                    )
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
                                                snackbarHostState.showSnackbar("Ältere Nachrichten konnten nicht geladen werden.")
                                            } finally {
                                                loadingOlder = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (loadingOlder) "Wird geladen …" else "Ältere Nachrichten laden") }
                            }
                        }
                        items(messages, key = { it.id }) { message ->
                            MessageBubble(message, isOwn = message.senderUserId == ownUserId)
                        }
                    }
                }
            }
            if (canType) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(MAX_MESSAGE_LENGTH) },
                        placeholder = { Text("Nachricht") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        maxLines = 4,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = ::send, enabled = !sending && draft.isNotBlank()) {
                        Text("Senden")
                    }
                }
            } else {
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            "Nur im Stillstand oder als Beifahrer",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Schreiben ist während der Fahrt gesperrt. Neue Nachrichten siehst du trotzdem.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        OutlinedButton(
                            onClick = { passengerConfirmed = true },
                            modifier = Modifier.padding(top = 8.dp)
                        ) { Text("Ich bin Beifahrer") }
                    }
                }
            }
        }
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
                        snackbarHostState.showSnackbar("Blockieren hat nicht funktioniert.")
                    }
                }
            }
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
                        authRepository.reportUser(otherUser.id, reason, conversationId)
                        "Danke, deine Meldung wurde übermittelt."
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        "Meldung konnte nicht gesendet werden."
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, isOwn: Boolean) {
    Box(Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isOwn) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .align(if (isOwn) Alignment.CenterEnd else Alignment.CenterStart)
                .widthIn(max = 300.dp)
        ) {
            Text(message.body, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

/** Combines message lists without duplicates (REST and Socket.IO may deliver the same message). */
internal fun mergeMessages(existing: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> =
    (existing + incoming)
        .associateBy { it.id }
        .values
        .sortedWith(compareBy<ChatMessage> { it.createdAt }.thenBy { it.id })
