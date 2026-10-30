package com.example.trafficjam.service.game

import com.example.trafficjam.model.chat.GameType
import com.example.trafficjam.ui.components.formatDistance
import com.example.trafficjam.ui.components.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoundGameRulesTest {
    @Test
    fun readsPicksAndRevealedRounds() {
        val board = "x.rpss"
        assertTrue(RoundGameRules.hasPicked(board, isInviter = true))
        assertFalse(RoundGameRules.hasPicked(board, isInviter = false))
        assertEquals(2, RoundGameRules.completedRounds(board))
        assertEquals(
            listOf(RoundGameRules.ROCK to RoundGameRules.PAPER, RoundGameRules.SCISSORS to RoundGameRules.SCISSORS),
            RoundGameRules.rounds(GameType.ROCK_PAPER_SCISSORS, board)
        )
        assertEquals(listOf(3 to 1), RoundGameRules.rounds(GameType.PLATE_DUEL, "..31"))
    }

    @Test
    fun decidesRockPaperScissorsRounds() {
        assertEquals(1, RoundGameRules.rpsRoundWinner(RoundGameRules.ROCK, RoundGameRules.SCISSORS))
        assertEquals(2, RoundGameRules.rpsRoundWinner(RoundGameRules.ROCK, RoundGameRules.PAPER))
        assertNull(RoundGameRules.rpsRoundWinner(RoundGameRules.PAPER, RoundGameRules.PAPER))
    }

    @Test
    fun formatsDistancesAndInitials() {
        assertEquals("350 m", formatDistance(350))
        assertEquals("1,2 km", formatDistance(1_200, java.util.Locale.GERMAN))
        assertEquals("1.2 km", formatDistance(1_200, java.util.Locale.ENGLISH))
        assertEquals("12 km", formatDistance(12_400))
        assertEquals("AB", initialsOf("Anna Berg"))
        assertEquals("ST", initialsOf("stauheld"))
    }
}
