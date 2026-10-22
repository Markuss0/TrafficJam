package com.example.trafficjam.service.game

import com.example.trafficjam.model.chat.GameType

/**
 * Client-side mirror of the server rules. The server stays authoritative; the app only uses this
 * to disable impossible moves and to highlight the winning line.
 */
object GameRules {
    const val EMPTY = '.'

    fun rows(type: GameType): Int = if (type == GameType.TIC_TAC_TOE) 3 else 6

    fun columns(type: GameType): Int = if (type == GameType.TIC_TAC_TOE) 3 else 7

    private fun lineLength(type: GameType): Int = if (type == GameType.TIC_TAC_TOE) 3 else 4

    /** Tic-Tac-Toe moves are cell indexes, Vier gewinnt moves are column indexes. */
    fun isMoveAllowed(type: GameType, board: String, move: Int): Boolean = when (type) {
        GameType.TIC_TAC_TOE -> move in board.indices && board[move] == EMPTY
        GameType.CONNECT_FOUR -> move in 0 until columns(type) && board.getOrNull(move) == EMPTY
    }

    /** Cell indexes of the first complete line, or an empty set when nobody has won yet. */
    fun winningCells(type: GameType, board: String): Set<Int> {
        val rows = rows(type)
        val columns = columns(type)
        val length = lineLength(type)
        if (board.length != rows * columns) return emptySet()
        val directions = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val owner = board[row * columns + column]
                if (owner == EMPTY) continue
                for ((rowStep, columnStep) in directions) {
                    val cells = (0 until length).map { step ->
                        val nextRow = row + rowStep * step
                        val nextColumn = column + columnStep * step
                        if (nextRow !in 0 until rows || nextColumn !in 0 until columns) return@map null
                        (nextRow * columns + nextColumn).takeIf { board[it] == owner }
                    }
                    if (cells.all { it != null }) return cells.filterNotNull().toSet()
                }
            }
        }
        return emptySet()
    }
}
