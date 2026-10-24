package com.example.trafficjam.service.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationTargetTest {
    @Test
    fun messageRequestOpensRequests() {
        assertEquals(NotificationTarget.Requests, NotificationTarget.from("message_request", null))
    }

    @Test
    fun jamJoinedOpensTheJamGroup() {
        assertEquals(NotificationTarget.JamGroup("g-1"), NotificationTarget.from("jam_joined", null, "g-1"))
        assertEquals(null, NotificationTarget.from("jam_joined", null, null))
    }

    @Test
    fun chatRelatedNotificationsOpenTheConversation() {
        for (type in listOf("new_message", "message_request_accepted", "game_invite")) {
            assertEquals(
                NotificationTarget.Conversation("c-1"),
                NotificationTarget.from(type, "c-1")
            )
        }
    }

    @Test
    fun missingConversationOrUnknownTypeOpensNothing() {
        assertNull(NotificationTarget.from("new_message", null))
        assertNull(NotificationTarget.from("new_message", " "))
        assertNull(NotificationTarget.from("something_else", "c-1"))
        assertNull(NotificationTarget.from(null, null))
    }
}
