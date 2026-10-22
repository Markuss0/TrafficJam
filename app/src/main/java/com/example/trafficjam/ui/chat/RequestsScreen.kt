package com.example.trafficjam.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.model.chat.MessageRequestLists
import com.example.trafficjam.model.chat.MessageRequestSummary
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestsScreen(
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    onOpenChat: (ConversationSummary) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var requests by remember { mutableStateOf<MessageRequestLists?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var answeringId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        try {
            requests = authRepository.getMessageRequests()
            loadFailed = false
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            loadFailed = true
        }
    }
    LaunchedEffect(realtimeClient) {
        realtimeClient.incomingMessageRequests.collect { reloadKey++ }
    }
    LaunchedEffect(realtimeClient) {
        realtimeClient.answeredMessageRequests.collect { reloadKey++ }
    }

    fun answer(request: MessageRequestSummary, accept: Boolean) {
        if (answeringId != null) return
        answeringId = request.id
        scope.launch {
            try {
                val result = authRepository.answerMessageRequest(request.id, accept)
                reloadKey++
                val conversation = result.conversation
                if (accept && conversation != null) {
                    onOpenChat(conversation)
                } else {
                    snackbarHostState.showSnackbar("Anfrage von ${request.otherUser.username} abgelehnt.")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reloadKey++
                snackbarHostState.showSnackbar(
                    if (error is HttpException && error.code() == 409) {
                        "Diese Anfrage wurde bereits beantwortet."
                    } else {
                        "Antwort konnte nicht gesendet werden."
                    }
                )
            } finally {
                answeringId = null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Anfragen") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Zurück") } }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val current = requests
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                current == null && loadFailed -> ErrorWithRetry(
                    message = "Anfragen konnten nicht geladen werden.",
                    onRetry = { reloadKey++ },
                    modifier = Modifier.align(Alignment.Center)
                )
                current == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                current.incoming.isEmpty() && current.outgoing.isEmpty() -> Text(
                    "Keine offenen Anfragen.",
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
                ) {
                    if (current.incoming.isNotEmpty()) {
                        item { SectionTitle("Erhalten") }
                        items(current.incoming, key = { it.id }) { request ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(request.otherUser.username, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "möchte mit dir chatten",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(top = 12.dp)
                                    ) {
                                        Button(
                                            onClick = { answer(request, accept = true) },
                                            enabled = answeringId == null
                                        ) { Text("Annehmen") }
                                        OutlinedButton(
                                            onClick = { answer(request, accept = false) },
                                            enabled = answeringId == null
                                        ) { Text("Ablehnen") }
                                    }
                                }
                            }
                        }
                    }
                    if (current.outgoing.isNotEmpty()) {
                        item { SectionTitle("Gesendet") }
                        items(current.outgoing, key = { it.id }) { request ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(request.otherUser.username, style = MaterialTheme.typography.titleMedium)
                                    Text("Wartet auf Antwort", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    )
}

@Composable
internal fun ErrorWithRetry(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(24.dp)) {
        Text(message)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) { Text("Erneut versuchen") }
    }
}
