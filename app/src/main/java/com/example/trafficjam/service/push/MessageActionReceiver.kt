package com.example.trafficjam.service.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.example.trafficjam.BuildConfig
import com.example.trafficjam.service.api.AuthApiClient
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.auth.EncryptedSessionStore
import com.example.trafficjam.service.location.AndroidAutoConnection
import com.example.trafficjam.service.location.ChatInputPolicy
import com.example.trafficjam.service.location.DrivingModeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles "Antworten" and "Als gelesen markieren" from message notifications (phone and Android
 * Auto) and the answer to a jam group invitation without opening the app. Runs even when the app process was not started.
 */
class MessageActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = conversationKey(intent) ?: return
        val action = intent.action
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(EXTRA_REPLY_TEXT)?.toString()
        val appContext = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                val repository = AuthRepository(
                    remote = AuthApiClient.create(BuildConfig.API_BASE_URL),
                    sessionStore = EncryptedSessionStore(appContext)
                )
                when (action) {
                    ACTION_REPLY -> {
                        val text = replyText(reply) ?: return@launch
                        // Same driving lock as the chat input; voice replies in Android Auto stay allowed.
                        val allowed = ChatInputPolicy.canReplyFromNotification(
                            carConnected = AndroidAutoConnection.isConnected(appContext),
                            passengerConfirmed = DrivingModeController.passengerMode.value,
                            lastDrivingAtMillis = DrivingModeController.lastDrivingAtMillis.value,
                            nowMillis = System.currentTimeMillis()
                        )
                        if (!allowed) {
                            MessageNotifications.showReplyBlocked(appContext, key)
                            return@launch
                        }
                        when (key.kind) {
                            ConversationKind.CHAT -> repository.sendChatMessage(key.id, text)
                            ConversationKind.JAM -> repository.sendJamMessage(key.id, text)
                        }
                        markRead(repository, key)
                        MessageNotifications.appendOwnReply(appContext, key, text)
                    }
                    ACTION_MARK_READ -> {
                        markRead(repository, key)
                        MessageNotifications.cancel(appContext, key)
                    }
                    ACTION_JAM_JOIN -> {
                        repository.joinJamGroup(key.id)
                        MessageNotifications.cancelJamInvite(appContext, key.id)
                    }
                    ACTION_JAM_DECLINE -> {
                        repository.declineJamInvite(key.id)
                        MessageNotifications.cancelJamInvite(appContext, key.id)
                    }
                }
            } catch (error: Exception) {
                Log.w(TAG, "Notification action failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun markRead(repository: AuthRepository, key: ConversationKey) {
        when (key.kind) {
            ConversationKind.CHAT -> repository.markConversationRead(key.id)
            ConversationKind.JAM -> repository.markJamGroupRead(key.id)
        }
    }

    companion object {
        const val ACTION_REPLY = "com.example.trafficjam.action.REPLY"
        const val ACTION_MARK_READ = "com.example.trafficjam.action.MARK_READ"
        const val ACTION_JAM_JOIN = "com.example.trafficjam.action.JAM_JOIN"
        const val ACTION_JAM_DECLINE = "com.example.trafficjam.action.JAM_DECLINE"
        const val EXTRA_REPLY_TEXT = "reply_text"
        private const val EXTRA_KIND = "conversation_kind"
        private const val EXTRA_ID = "conversation_id"
        private const val TAG = "MessageActionReceiver"
        /** Same limit as the backend (MAX_MESSAGE_LENGTH). */
        private const val MAX_REPLY_LENGTH = 1000
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun intent(context: Context, action: String, key: ConversationKey): Intent =
            Intent(context, MessageActionReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_KIND, key.kind.name)
                .putExtra(EXTRA_ID, key.id)

        internal fun replyText(raw: String?): String? =
            raw?.trim()?.take(MAX_REPLY_LENGTH)?.takeIf { it.isNotEmpty() }

        private fun conversationKey(intent: Intent): ConversationKey? {
            val kind = intent.getStringExtra(EXTRA_KIND)?.let { runCatching { ConversationKind.valueOf(it) }.getOrNull() }
            val id = intent.getStringExtra(EXTRA_ID)
            return if (kind != null && !id.isNullOrBlank()) ConversationKey(kind, id) else null
        }
    }
}
