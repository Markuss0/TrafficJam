package com.example.trafficjam.ui.jam

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.model.jam.JamMessage
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.location.ChatInputPolicy
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import com.example.trafficjam.service.voice.VoiceRecording
import com.example.trafficjam.ui.components.DrivingVoiceBar
import com.example.trafficjam.ui.radio.GroupRadioBar
import com.example.trafficjam.ui.moderation.moderationRejection
import com.example.trafficjam.ui.moderation.moderationRejectionText
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.service.radio.RadioPlayer
import com.example.trafficjam.ui.chat.ConfirmBlockDialog
import com.example.trafficjam.ui.chat.ReportUserDialog
import androidx.compose.foundation.clickable
import com.example.trafficjam.ui.components.HoldToTalkButton
import com.example.trafficjam.ui.components.VoiceMessageContent
import com.example.trafficjam.ui.chat.SystemLine
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.components.formatDistance
import com.example.trafficjam.ui.theme.TrafficJamTheme
import com.example.trafficjam.ui.theme.avatarColorFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import retrofit2.HttpException

private const val MAX_MESSAGE_LENGTH = 1000

@Composable
fun JamChatScreen(
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    group: JamGroup,
    ownUserId: String,
    nearbyDrivers: List<NearbyDriver>,
    onLeft: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var messages by remember(group.id) { mutableStateOf<List<JamMessage>>(emptyList()) }
    var loaded by remember(group.id) { mutableStateOf(false) }
    var draft by rememberSaveable(group.id) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var safetyTarget by remember { mutableStateOf<ChatUser?>(null) }
    var blockTarget by remember { mutableStateOf<ChatUser?>(null) }
    var reportTarget by remember { mutableStateOf<ChatUser?>(null) }
    val lastDrivingAtMillis by DrivingModeController.lastDrivingAtMillis.collectAsState()
    val passengerMode by DrivingModeController.passengerMode.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val canType = ChatInputPolicy.canType(passengerMode, lastDrivingAtMillis, nowMillis)
    val name = rememberJamName(group)

    fun merge(incoming: List<JamMessage>) {
        messages = (messages + incoming).associateBy { it.id }.values
            .sortedWith(compareBy<JamMessage> { it.createdAt }.thenBy { it.id })
    }

    LaunchedEffect(group.id) {
        try {
            merge(authRepository.getJamMessages(group.id).messages)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (error is HttpException && error.code() == 403) onLeft()
            else snackbarHostState.showSnackbar("Nachrichten konnten nicht geladen werden.")
        } finally {
            loaded = true
        }
    }
    LaunchedEffect(realtimeClient, group.id) {
        realtimeClient.jamMessages.collect { message ->
            if (message.groupId != group.id) return@collect
            merge(listOf(message))
            if (message.senderUserId != ownUserId) runCatching { authRepository.markJamGroupRead(group.id) }
        }
    }
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(2_000L)
        }
    }

    fun sendVoice(recording: VoiceRecording) {
        if (sending) return
        sending = true
        scope.launch {
            try {
                merge(listOf(authRepository.sendJamVoiceMessage(group.id, recording.audio, recording.durationMs)))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val rejection = moderationRejection(error)
                if (rejection != null) snackbarHostState.showSnackbar(moderationRejectionText(rejection))
                else if (error is HttpException && error.code() == 403) onLeft()
                else snackbarHostState.showSnackbar("Sprachnachricht konnte nicht gesendet werden.")
            } finally {
                sending = false
            }
        }
    }

    fun sendGroupRadio(recording: VoiceRecording) {
        if (sending) return
        sending = true
        scope.launch {
            try {
                val result = authRepository.sendRadio(null, group.id, recording.audio, recording.durationMs)
                snackbarHostState.showSnackbar(
                    if (result.listeners == 0) "Gerade hört niemand aus der Gruppe zu." else "Gefunkt an ${result.listeners} in der Gruppe."
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                snackbarHostState.showSnackbar(
                    moderationRejection(error)?.let(::moderationRejectionText)
                        ?: if (error is HttpException && error.code() == 429) "Zu viele Funksprüche – kurz warten."
                        else "Funkspruch konnte nicht gesendet werden."
                )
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
                merge(listOf(authRepository.sendJamMessage(group.id, body)))
                draft = ""
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val rejection = moderationRejection(error)
                if (rejection != null) snackbarHostState.showSnackbar(moderationRejectionText(rejection))
                else if (error is HttpException && error.code() == 403) onLeft()
                else snackbarHostState.showSnackbar("Nachricht konnte nicht gesendet werden.")
            } finally {
                sending = false
            }
        }
    }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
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
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.danger)
                    ) { Text("${group.memberCount}", color = Color.White, fontWeight = FontWeight.Bold) }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                            // Small grey hand-mic: this group has its own group radio.
                            TjIcon(R.drawable.ic_cb_mic, colors.muted, size = 16.dp, modifier = Modifier.padding(start = 6.dp))
                        }
                        Text(jamStats(group), color = colors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.danger.copy(alpha = 0.12f),
                        contentColor = colors.danger,
                        onClick = { confirmLeave = true },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            "Verlassen",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!loaded) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
                    ) {
                        item { SystemLine("Automatische Stau-Gruppe: alle, die hier mit dir im Stau stehen.") }
                        items(messages, key = { it.id }) { message ->
                            when {
                                message.isSystem && message.senderUserId == ownUserId &&
                                    message.body.endsWith("automatisch hinzugefügt.") ->
                                    SystemLine("Du wurdest automatisch hinzugefügt, weil du hier im Stau stehst.")
                                message.isSystem -> SystemLine(message.body)
                                else -> JamBubble(
                                    message = message,
                                    isOwn = message.senderUserId == ownUserId,
                                    distanceMeters = message.senderDistanceMeters
                                        ?: nearbyDrivers.firstOrNull { it.id == message.senderUserId }?.approximateDistanceMeters,
                                    loadVoice = authRepository::getVoiceAudio,
                                    onSenderClick = { safetyTarget = ChatUser(message.senderUserId, message.senderUsername) }
                                )
                            }
                        }
                    }
                }
                SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
            }
            // Group radio works while driving too: hold one button and speak.
            GroupRadioBar(groupId = group.id, sending = sending, onTransmit = ::sendGroupRadio)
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
                        placeholder = { Text("Nachricht an die Gruppe") },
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

    safetyTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { safetyTarget = null },
            title = { Text(target.username) },
            text = { Text("Bei Problemen kannst du diese Person blockieren oder melden.") },
            confirmButton = {
                TextButton(onClick = { safetyTarget = null; reportTarget = target }) {
                    Text("Melden", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { safetyTarget = null; blockTarget = target }) { Text("Blockieren") }
            }
        )
    }
    blockTarget?.let { target ->
        ConfirmBlockDialog(
            username = target.username,
            onConfirm = {
                blockTarget = null
                RadioPlayer.setUserMuted(target.id, true)
                scope.launch {
                    val text = try {
                        authRepository.blockUser(target.id)
                        messages = messages.filter { it.senderUserId != target.id }
                        "${target.username} ist blockiert."
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        "Blockieren hat nicht funktioniert."
                    }
                    snackbarHostState.showSnackbar(text)
                }
            },
            onDismiss = { blockTarget = null }
        )
    }
    reportTarget?.let { target ->
        ReportUserDialog(
            username = target.username,
            onReport = { reason ->
                reportTarget = null
                scope.launch {
                    val text = try {
                        authRepository.reportUser(target.id, reason, context = "jam")
                        "Danke, die Meldung ist eingegangen."
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        "Melden hat nicht funktioniert."
                    }
                    snackbarHostState.showSnackbar(text)
                }
            },
            onDismiss = { reportTarget = null }
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Gruppe verlassen?") },
            text = { Text("Du wirst zu diesem Stau nicht mehr automatisch hinzugefügt. Über die Karte kannst du wieder beitreten.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    scope.launch {
                        try {
                            authRepository.leaveJamGroup(group.id)
                            onLeft()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            snackbarHostState.showSnackbar("Verlassen hat nicht funktioniert.")
                        }
                    }
                }) { Text("Verlassen", color = colors.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun JamBubble(
    message: JamMessage,
    isOwn: Boolean,
    distanceMeters: Int?,
    loadVoice: suspend (String) -> ByteArray,
    onSenderClick: () -> Unit = {}
) {
    val colors = TrafficJamTheme.colors
    Column(
        horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!isOwn) {
            Text(
                message.senderUsername + (distanceMeters?.let { " · ${formatDistance(it)}" } ?: ""),
                color = avatarColorFor(message.senderUserId),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .clickable(onClick = onSenderClick)
                    .padding(start = 6.dp, bottom = 2.dp)
            )
        }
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
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            if (message.isVoice) {
                VoiceMessageContent(message.id, message.voiceDurationMs ?: 0, isOwn, loadVoice)
            } else {
                Text(message.body, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
            }
        }
    }
}
