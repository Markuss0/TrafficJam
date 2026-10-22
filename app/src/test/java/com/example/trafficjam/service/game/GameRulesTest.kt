package com.example.trafficjam.service.game

import com.example.trafficjam.model.chat.GameType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRulesTest {
    private val emptyConnectFour = ".".repeat(42)

    private fun connectFour(vararg pieces: Triple<Int, Int, Char>): String {
        val cells = emptyConnectFour.toCharArray()
        pieces.forEach { (row, column, player) -> cells[row * 7 + column] = player }
        return String(cells)
    }

    @Test
    fun ticTacToeAllowsOnlyEmptyCells() {
        val board = "1...2...."
        assertFalse(GameRules.isMoveAllowed(GameType.TIC_TAC_TOE, board, 0))
        assertTrue(GameRules.isMoveAllowed(GameType.TIC_TAC_TOE, board, 1))
        assertFalse(GameRules.isMoveAllowed(GameType.TIC_TAC_TOE, board, 9))
    }

    @Test
    fun connectFourBlocksFullColumns() {
        val full = connectFour(*(0..5).map { Triple(it, 2, if (it % 2 == 0) '1' else '2') }.toTypedArray())
        assertFalse(GameRules.isMoveAllowed(GameType.CONNECT_FOUR, full, 2))
        assertTrue(GameRules.isMoveAllowed(GameType.CONNECT_FOUR, full, 3))
        assertFalse(GameRules.isMoveAllowed(GameType.CONNECT_FOUR, full, 7))
    }

    @Test
    fun ticTacToeFindsDiagonal() {
        assertEquals(setOf(2, 4, 6), GameRules.winningCells(GameType.TIC_TAC_TOE, "2.1.1.1.2"))
    }

    @Test
    fun connectFourFindsFallingDiagonal() {
        val board = connectFour(
            Triple(2, 3, '2'), Triple(3, 4, '2'), Triple(4, 5, '2'), Triple(5, 6, '2')
        )
        assertEquals(setOf(17, 25, 33, 41), GameRules.winningCells(GameType.CONNECT_FOUR, board))
    }

    @Test
    fun noWinnerWithoutCompleteLine() {
        assertTrue(GameRules.winningCells(GameType.TIC_TAC_TOE, "12.21....").isEmpty())
        val three = connectFour(Triple(5, 0, '1'), Triple(5, 1, '1'), Triple(5, 2, '1'))
        assertTrue(GameRules.winningCells(GameType.CONNECT_FOUR, three).isEmpty())
    }
}
