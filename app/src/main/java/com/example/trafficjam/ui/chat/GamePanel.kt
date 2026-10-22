package com.example.trafficjam.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.model.chat.Game
import com.example.trafficjam.model.chat.GameType
import com.example.trafficjam.service.game.GameRules

@Composable
fun GamePanel(
    game: Game,
    ownUserId: String,
    otherUsername: String,
    canPlay: Boolean,
    busy: Boolean,
    onMove: (Int) -> Unit,
    onAnswerInvite: (accept: Boolean) -> Unit,
    onEnd: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val type = game.gameType ?: return
    val ownPiece = if (game.inviterUserId == ownUserId) '1' else '2'
    Surface(tonalElevation = 3.dp, shape = RoundedCornerShape(16.dp), modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Text(type.label, style = MaterialTheme.typography.titleMedium)
            Text(statusText(game, ownUserId, otherUsername), style = MaterialTheme.typography.bodyMedium)

            val showBoard = game.status == "active" || game.status == "finished" ||
                (game.status == "cancelled" && game.moveCount > 0)
            if (showBoard) {
                val myTurn = game.status == "active" && game.currentTurnUserId == ownUserId
                val interactive = myTurn && canPlay && !busy
                GameBoard(
                    type = type,
                    board = game.board,
                    ownPiece = ownPiece,
                    highlighted = if (game.status == "finished") GameRules.winningCells(type, game.board) else emptySet(),
                    onMove = if (interactive) onMove else null
                )
                if (myTurn && !canPlay) {
                    Text(
                        "Nur im Stillstand oder als Beifahrer",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    game.status == "invited" && game.inviteeUserId == ownUserId -> {
                        Button(onClick = { onAnswerInvite(true) }, enabled = !busy && canPlay) { Text("Annehmen") }
                        OutlinedButton(onClick = { onAnswerInvite(false) }, enabled = !busy) { Text("Ablehnen") }
                    }
                    game.status == "invited" ->
                        TextButton(onClick = onEnd, enabled = !busy) { Text("Einladung zurückziehen") }
                    game.status == "active" ->
                        TextButton(onClick = onEnd, enabled = !busy) { Text("Spiel beenden") }
                    else -> TextButton(onClick = onDismiss) { Text("Schließen") }
                }
            }
            if (game.status == "invited" && game.inviteeUserId == ownUserId && !canPlay) {
                Text(
                    "Nur im Stillstand oder als Beifahrer",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun GameBoard(
    type: GameType,
    board: String,
    ownPiece: Char,
    highlighted: Set<Int>,
    onMove: ((Int) -> Unit)?
) {
    val rows = GameRules.rows(type)
    val columns = GameRules.columns(type)
    val ownColor = MaterialTheme.colorScheme.primary
    val otherColor = MaterialTheme.colorScheme.tertiary
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.widthIn(max = if (type == GameType.TIC_TAC_TOE) 220.dp else 320.dp)
    ) {
        for (row in 0 until rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (column in 0 until columns) {
                    val index = row * columns + column
                    val piece = board.getOrNull(index) ?: GameRules.EMPTY
                    val move = if (type == GameType.TIC_TAC_TOE) index else column
                    val allowed = onMove != null && GameRules.isMoveAllowed(type, board, move)
                    val pieceColor = when (piece) {
                        GameRules.EMPTY -> emptyColor
                        ownPiece -> ownColor
                        else -> otherColor
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                width = if (index in highlighted) 3.dp else 1.dp,
                                color = if (index in highlighted) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .then(if (allowed) Modifier.clickable { onMove?.invoke(move) } else Modifier)
                    ) {
                        if (type == GameType.TIC_TAC_TOE) {
                            if (piece != GameRules.EMPTY) {
                                Text(
                                    if (piece == '1') "X" else "O",
                                    color = pieceColor,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Box(
                                Modifier
                                    .padding(4.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (piece == GameRules.EMPTY) Color.Transparent else pieceColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun statusText(game: Game, ownUserId: String, otherUsername: String): String = when (game.status) {
    "invited" -> if (game.inviteeUserId == ownUserId) "$otherUsername lädt dich zum Spielen ein."
    else "Warte, bis $otherUsername die Einladung annimmt …"
    "active" -> if (game.currentTurnUserId == ownUserId) "Du bist dran." else "$otherUsername ist dran."
    "finished" -> when (game.winnerUserId) {
        null -> "Unentschieden!"
        ownUserId -> "Du hast gewonnen!"
        else -> "$otherUsername hat gewonnen."
    }
    "declined" -> if (game.inviteeUserId == ownUserId) "Du hast die Einladung abgelehnt."
    else "$otherUsername hat die Einladung abgelehnt."
    else -> "Das Spiel wurde beendet."
}
