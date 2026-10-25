package com.example.trafficjam.service.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushPayloadTest {
    @Test
    fun privateMessageBecomesConversationMessage() {
        val payload = PushPayload.parse(
            mapOf(
                "type" to "new_message", "conversationId" to "c-1", "senderUserId" to "u-2",
                "senderUsername" to "Lena", "messageId" to "m-1", "kind" to "text",
                "body" to "Hallo", "title" to "Lena", "sentAt" to "2030-01-01T00:00:00.000Z"
            )
        ) as PushPayload.Message

        assertEquals(ConversationKey(ConversationKind.CHAT, "c-1"), payload.conversation)
        assertNull(payload.groupName)
        assertEquals("Lena", payload.senderName)
        assertEquals("Hallo", payload.text)
        assertEquals(1_893_456_000_000L, payload.sentAtMillis)
    }

    @Test
    fun jamMessageKeepsGroupNameAndVoiceIsReadAsHint() {
        val payload = PushPayload.parse(
            mapOf(
                "type" to "jam_message", "groupId" to "g-1", "groupName" to "A2 Graz",
                "senderUsername" to "Lena", "kind" to "voice", "body" to "🎤 Sprachnachricht"
            ),
            nowMillis = 42
        ) as PushPayload.Message

        assertEquals(ConversationKind.JAM, payload.conversation.kind)
        assertEquals("A2 Graz", payload.groupName)
        assertEquals("🎤 Sprachnachricht von Lena – am Handy anhören", payload.text)
        assertEquals(42L, payload.sentAtMillis)
    }

    @Test
    fun requestsAndReportsBecomeNotices() {
        val report = PushPayload.parse(
            mapOf("type" to "traffic_report", "reportId" to "r-1", "title" to "⚠️ Unfall in deiner Nähe")
        ) as PushPayload.Notice
        assertEquals("⚠️ Unfall in deiner Nähe", report.title)
        assertTrue(report.body.isNotBlank())

        val request = PushPayload.parse(mapOf("type" to "message_request")) as PushPayload.Notice
        assertEquals("Neue Nachrichtenanfrage", request.title)
        assertNull(PushPayload.parse(mapOf("body" to "ohne Typ")))
    }

    @Test
    fun notificationIdsAreStablePerConversation() {
        val chat = ConversationKey(ConversationKind.CHAT, "same-id")
        assertEquals(chat.notificationId, ConversationKey(ConversationKind.CHAT, "same-id").notificationId)
        assertNotEquals(chat.notificationId, ConversationKey(ConversationKind.JAM, "same-id").notificationId)
    }

    @Test
    fun replyTextIsTrimmedAndLimited() {
        assertNull(MessageActionReceiver.replyText("   "))
        assertNull(MessageActionReceiver.replyText(null))
        assertEquals("Bin gleich da", MessageActionReceiver.replyText("  Bin gleich da "))
        assertEquals(1000, MessageActionReceiver.replyText("x".repeat(1200))!!.length)
    }
}
