package com.example.trafficjam.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.realtime.TrafficJamRealtimeClient
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    authRepository: AuthRepository,
    realtimeClient: TrafficJamRealtimeClient,
    ownUserId: String,
    onOpenChat: (ConversationSummary) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var conversations by remember { mutableStateOf<List<ConversationSummary>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        try {
            conversations = authRepository.getConversations()
            loadFailed = false
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            loadFailed = true
        }
    }
    LaunchedEffect(realtimeClient) {
        realtimeClient.chatMessages.collect { reloadKey++ }
    }
    LaunchedEffect(realtimeClient) {
        realtimeClient.answeredMessageRequests.collect { reloadKey++ }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chats") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Zurück") } }
            )
        }
    ) { innerPadding ->
        val current = conversations
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                current == null && loadFailed -> ErrorWithRetry(
                    message = "Chats konnten nicht geladen werden.",
                    onRetry = { reloadKey++ },
                    modifier = Modifier.align(Alignment.Center)
                )
                current == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                current.isEmpty() -> Text(
                    "Noch keine Chats. Sende jemandem in deiner Nähe eine Nachrichtenanfrage.",
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(current, key = { it.id }) { conversation ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChat(conversation) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(conversation.otherUser.username, style = MaterialTheme.typography.titleMedium)
                            val lastMessage = conversation.lastMessage
                            Text(
                                text = when {
                                    lastMessage == null -> "Noch keine Nachrichten"
                                    lastMessage.senderUserId == ownUserId -> "Du: ${lastMessage.body}"
                                    else -> lastMessage.body
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
