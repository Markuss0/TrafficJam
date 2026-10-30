package com.example.trafficjam.ui.chat

import androidx.compose.ui.platform.LocalContext
import com.example.trafficjam.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.model.chat.MessageRequestSummary
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.ui.components.Avatar
import com.example.trafficjam.ui.jam.jamStats
import com.example.trafficjam.ui.jam.rememberJamName
import com.example.trafficjam.ui.components.CountBadge
import com.example.trafficjam.ui.components.PanelCard
import com.example.trafficjam.ui.theme.TrafficJamTheme

@Composable
fun ChatsScreen(
    overview: ChatOverview,
    ownUserId: String,
    nearbyDrivers: List<NearbyDriver>,
    answeringRequestId: String?,
    onOpenChat: (ConversationSummary) -> Unit,
    onAnswerRequest: (MessageRequestSummary, Boolean) -> Unit,
    onRetry: () -> Unit,
    jamGroups: List<JamGroup> = emptyList(),
    onOpenJam: (JamGroup) -> Unit = {},
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues()
) {
    val colors = TrafficJamTheme.colors
    val onlineIds = nearbyDrivers.filter { it.online }.map { it.id }.toSet()
    Box(
        modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        when {
            !overview.loaded && overview.loadFailed -> ErrorWithRetry(
                message = stringResource(R.string.chats_load_failed),
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center)
            )
            !overview.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = contentPadding,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.chats_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }
                val myJams = jamGroups.filter { it.isMember }
                if (myJams.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.chats_jam_groups)) }
                    items(myJams, key = { "jam-${it.id}" }) { group -> JamRow(group, onClick = { onOpenJam(group) }) }
                }
                val incoming = overview.requests.incoming
                if (incoming.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.chats_requests_in)) }
                    items(incoming, key = { "in-${it.id}" }) { request ->
                        PanelCard(shadow = 2.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Avatar(
                                    request.otherUser.id,
                                    request.otherUser.username,
                                    size = 44.dp,
                                    online = request.otherUser.id in onlineIds
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(request.otherUser.username, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        stringResource(R.string.chats_wants_to_chat),
                                        color = colors.muted,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                val enabled = answeringRequestId == null
                                Button(
                                    onClick = { onAnswerRequest(request, true) },
                                    enabled = enabled,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.online)
                                ) { Text(stringResource(R.string.common_accept)) }
                                Button(
                                    onClick = { onAnswerRequest(request, false) },
                                    enabled = enabled,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                                    modifier = Modifier.padding(start = 6.dp)
                                ) { Text(stringResource(R.string.common_decline)) }
                            }
                        }
                    }
                }

                item { SectionTitle(stringResource(R.string.chats_your_chats)) }
                if (overview.conversations.isEmpty()) {
                    item { EmptyChatsHint() }
                }
                items(overview.conversations, key = { "chat-${it.id}" }) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        ownUserId = ownUserId,
                        online = conversation.otherUser.id in onlineIds,
                        onClick = { onOpenChat(conversation) }
                    )
                }

                val outgoing = overview.requests.outgoing
                if (outgoing.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.chats_requests_out)) }
                    items(outgoing, key = { "out-${it.id}" }) { request ->
                        PanelCard(shadow = 2.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Avatar(request.otherUser.id, request.otherUser.username, size = 44.dp)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(request.otherUser.username, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        stringResource(R.string.chats_waiting),
                                        color = colors.muted,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = colors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: ConversationSummary,
    ownUserId: String,
    online: Boolean,
    onClick: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    PanelCard(shadow = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(12.dp)
        ) {
            Avatar(conversation.otherUser.id, conversation.otherUser.username, size = 48.dp, online = online)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(conversation.otherUser.username, style = MaterialTheme.typography.titleSmall)
                val lastMessage = conversation.lastMessage
                Text(
                    text = when {
                        lastMessage == null -> stringResource(R.string.chats_no_messages)
                        lastMessage.isSystem -> systemMessageText(
                            LocalContext.current.resources, lastMessage.systemCode, lastMessage.systemArgs, lastMessage.body
                        )
                        lastMessage.senderUserId == ownUserId -> stringResource(R.string.chats_you_prefix, lastMessage.body)
                        else -> lastMessage.body
                    },
                    color = if (conversation.unreadCount > 0) colors.text else colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            CountBadge(conversation.unreadCount, colors.accent)
        }
    }
}

@Composable
private fun JamRow(group: JamGroup, onClick: () -> Unit) {
    val colors = TrafficJamTheme.colors
    PanelCard(shadow = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(colors.danger)
            ) { Text("${group.memberCount}", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleMedium) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(rememberJamName(group), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(jamStats(group), color = colors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            CountBadge(group.unreadCount, colors.accent)
        }
    }
}

@Composable
private fun EmptyChatsHint() {
    val colors = TrafficJamTheme.colors
    Text(
        stringResource(R.string.chats_empty),
        color = colors.muted,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    color = colors.line,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    ),
                    cornerRadius = CornerRadius(16.dp.toPx())
                )
            }
            .clip(RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 28.dp)
    )
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = TrafficJamTheme.colors.muted,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
    )
}

@Composable
internal fun ErrorWithRetry(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(24.dp)) {
        Text(message)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.common_retry)) }
    }
}
