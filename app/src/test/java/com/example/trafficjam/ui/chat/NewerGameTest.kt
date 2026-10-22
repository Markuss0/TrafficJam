package com.example.trafficjam.ui.chat

import com.example.trafficjam.model.chat.Game
import org.junit.Assert.assertEquals
import org.junit.Test

class NewerGameTest {
    private fun game(id: String, moveCount: Int, createdAt: String = "2030-01-01T00:00:00.000Z") = Game(
        id = id,
        conversationId = "conversation-1",
        type = "tic_tac_toe",
        status = "active",
        inviterUserId = "a",
        inviteeUserId = "b",
        board = ".........",
        currentTurnUserId = "a",
        winnerUserId = null,
        result = null,
        moveCount = moveCount,
        createdAt = createdAt,
        updatedAt = "2030-01-01T00:00:0$moveCount.000Z"
    )

    @Test
    fun laterMoveWins() {
        assertEquals(2, newerGame(game("g", 1), game("g", 2)).moveCount)
    }

    @Test
    fun staleEventIsIgnored() {
        assertEquals(2, newerGame(game("g", 2), game("g", 1)).moveCount)
    }

    @Test
    fun newGameReplacesOldGame() {
        val next = game("h", 0, createdAt = "2030-01-02T00:00:00.000Z")
        assertEquals("h", newerGame(game("g", 5), next).id)
    }
}
