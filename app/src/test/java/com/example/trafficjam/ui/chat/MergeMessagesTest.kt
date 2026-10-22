package com.example.trafficjam.ui.chat

import com.example.trafficjam.model.chat.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeMessagesTest {
    private fun message(id: String, createdAt: String) =
        ChatMessage(id, "conversation-1", "user-1", "text $id", createdAt)

    @Test
    fun duplicatesAreRemovedAndOrderIsChronological() {
        val existing = listOf(
            message("b", "2030-01-01T00:00:02.000Z"),
            message("c", "2030-01-01T00:00:03.000Z")
        )
        val incoming = listOf(
            message("c", "2030-01-01T00:00:03.000Z"),
            message("a", "2030-01-01T00:00:01.000Z")
        )

        assertEquals(listOf("a", "b", "c"), mergeMessages(existing, incoming).map { it.id })
    }
}
