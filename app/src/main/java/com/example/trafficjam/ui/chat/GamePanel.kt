package com.example.trafficjam.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.R
import com.example.trafficjam.model.chat.Game
import com.example.trafficjam.model.chat.GameType
import com.example.trafficjam.service.game.GameRules
import com.example.trafficjam.service.game.RoundGameRules
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.theme.GameBlue
import com.example.trafficjam.ui.theme.GameGreen
import com.example.trafficjam.ui.theme.GameOrange
import com.example.trafficjam.ui.theme.GamePurple
import com.example.trafficjam.ui.theme.OverpassMono
import com.example.trafficjam.ui.theme.TrafficJamTheme

internal val OPEN_GAME_STATUSES = setOf("invited", "active")

private fun GameType.color(): Color = when (this) {
    GameType.TIC_TAC_TOE -> GameBlue
    GameType.CONNECT_FOUR -> GamePurple
    GameType.ROCK_PAPER_SCISSORS -> GameOrange
    GameType.PLATE_DUEL -> GameGreen
}

private fun GameType.symbol(): String = when (this) {
    GameType.TIC_TAC_TOE -> "#"
    GameType.CONNECT_FOUR -> "●"
    GameType.ROCK_PAPER_SCISSORS -> "✌"
    GameType.PLATE_DUEL -> "B·"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePickerSheet(otherUsername: String, onPick: (GameType) -> Unit, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Text("Spiel starten", style = MaterialTheme.typography.titleLarge)
            Text(
                "$otherUsername bekommt eine Einladung und muss sie annehmen.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
            )
            GameType.entries.chunked(2).forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    row.forEach { type ->
                        Surface(
                            color = type.color(),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(18.dp),
                            onClick = { onPick(type) },
                            modifier = Modifier.weight(1f).height(118.dp)
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(type.symbol(), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Text(type.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    type.tagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Centered card in the message list for an invitation or a running game. */
@Composable
fun GameInviteCard(
    game: Game,
    ownUserId: String,
    otherUsername: String,
    canPlay: Boolean,
    busy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onWithdraw: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val type = game.gameType ?: return
    val colors = TrafficJamTheme.colors
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            color = colors.panel,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(2.dp, colors.accent),
            shadowElevation = 3.dp,
            modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(type.color())
                ) { Text(type.symbol(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
                Text(type.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                val invitedMe = game.status == "invited" && game.inviteeUserId == ownUserId
                Text(
                    when {
                        invitedMe -> "$otherUsername lädt dich ein."
                        game.status == "invited" -> "Warte, bis $otherUsername annimmt …"
                        else -> "Das Spiel läuft."
                    },
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                when {
                    invitedMe -> {
                        Button(
                            onClick = onAccept,
                            enabled = !busy && canPlay,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Mitspielen") }
                        TextButton(onClick = onDecline, enabled = !busy) { Text("Ablehnen", color = colors.muted) }
                        if (!canPlay) DrivingHint()
                    }
                    game.status == "invited" ->
                        TextButton(onClick = onWithdraw, enabled = !busy) { Text("Einladung zurückziehen") }
                    else -> Button(
                        onClick = onOpen,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Spiel öffnen") }
                }
            }
        }
    }
}

@Composable
private fun DrivingHint() {
    Text(
        "Nur im Stillstand oder als Beifahrer",
        color = TrafficJamTheme.colors.warning,
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/** Full screen game board with score line, result and rematch. */
@Composable
fun GameOverlay(
    game: Game,
    ownUserId: String,
    otherUsername: String,
    canPlay: Boolean,
    busy: Boolean,
    onMove: (Int) -> Unit,
    onEnd: () -> Unit,
    onRematch: () -> Unit,
    onClose: () -> Unit
) {
    val type = game.gameType ?: return
    val colors = TrafficJamTheme.colors
    val isInviter = game.inviterUserId == ownUserId
    BackHandler(onBack = onClose)
    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Surface(shape = CircleShape, color = colors.panel, shadowElevation = 2.dp, onClick = onClose) {
                    TjIcon(R.drawable.ic_close, colors.text, modifier = Modifier.padding(10.dp), size = 20.dp)
                }
                Text(
                    type.label,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(40.dp))
            }

            val (ownScore, otherScore) = scoresFor(game, ownUserId)
            Surface(
                color = colors.panel,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp)
                ) {
                    Text("Du", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(
                        "$ownScore : $otherScore",
                        fontFamily = OverpassMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp,
                        color = colors.accent,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Text(otherUsername, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
            Text(
                statusText(game, ownUserId, otherUsername),
                style = MaterialTheme.typography.titleSmall,
                color = if (game.status == "finished" && game.winnerUserId == ownUserId) colors.online else colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp)
            )

            val active = game.status == "active"
            when (type) {
                GameType.TIC_TAC_TOE, GameType.CONNECT_FOUR -> {
                    val myTurn = active && game.currentTurnUserId == ownUserId
                    GameBoard(
                        type = type,
                        board = game.board,
                        ownPiece = if (isInviter) '1' else '2',
                        highlighted = if (game.status == "finished") GameRules.winningCells(type, game.board) else emptySet(),
                        onMove = if (myTurn && canPlay && !busy) onMove else null
                    )
                    if (myTurn && !canPlay) DrivingHint()
                }
                GameType.ROCK_PAPER_SCISSORS -> RockPaperScissors(game, isInviter, otherUsername, canPlay && !busy, onMove)
                GameType.PLATE_DUEL -> PlateDuel(game, isInviter, otherUsername, canPlay && !busy, onMove)
            }
            if (active && !canPlay && type.simultaneous) DrivingHint()

            Spacer(Modifier.height(20.dp))
            if (active) {
                TextButton(onClick = onEnd, enabled = !busy) { Text("Spiel beenden", color = colors.danger) }
            } else {
                Button(
                    onClick = onRematch,
                    enabled = !busy && canPlay,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) { Text("Revanche") }
                TextButton(onClick = onClose) { Text("Zurück zum Chat") }
            }
        }
    }
}

private fun scoresFor(game: Game, ownUserId: String): Pair<Int, Int> {
    val isInviter = game.inviterUserId == ownUserId
    game.scores?.let { return if (isInviter) it.inviter to it.invitee else it.invitee to it.inviter }
    return when (game.winnerUserId) {
        null -> 0 to 0
        ownUserId -> 1 to 0
        else -> 0 to 1
    }
}

private val COUNTRY_NAMES = mapOf(
    "A" to "Österreich", "D" to "Deutschland", "CH" to "Schweiz", "I" to "Italien",
    "SLO" to "Slowenien", "SK" to "Slowakei"
)

private val RPS_LABELS = listOf("✊" to "Stein", "✋" to "Papier", "✌" to "Schere")

@Composable
private fun RockPaperScissors(
    game: Game,
    isInviter: Boolean,
    otherUsername: String,
    enabled: Boolean,
    onPick: (Int) -> Unit
) {
    val colors = TrafficJamTheme.colors
    val rounds = RoundGameRules.rounds(GameType.ROCK_PAPER_SCISSORS, game.board)
    val picked = RoundGameRules.hasPicked(game.board, isInviter)
    var lastPick by remember(game.id, rounds.size) { mutableStateOf<Int?>(null) }

    rounds.lastOrNull()?.let { (inviterPick, inviteePick) ->
        val own = if (isInviter) inviterPick else inviteePick
        val other = if (isInviter) inviteePick else inviterPick
        val winner = RoundGameRules.rpsRoundWinner(inviterPick, inviteePick)
        val text = when (winner) {
            null -> "Unentschieden"
            if (isInviter) 1 else 2 -> "Punkt für dich"
            else -> "Punkt für $otherUsername"
        }
        Surface(color = colors.panel2, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
                Text("Runde ${rounds.size}", color = colors.muted, style = MaterialTheme.typography.labelSmall)
                Text(
                    "${RPS_LABELS.getOrNull(own)?.first ?: "?"}  vs  ${RPS_LABELS.getOrNull(other)?.first ?: "?"}",
                    fontSize = 34.sp
                )
                Text(text, style = MaterialTheme.typography.titleSmall)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (game.status == "active") {
        if (picked) {
            WaitingFor(otherUsername, lastPick?.let { "Du hast ${RPS_LABELS[it].second} gewählt." })
        } else {
            Text("Wähle verdeckt:", color = colors.muted, style = MaterialTheme.typography.bodyMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                RPS_LABELS.forEachIndexed { index, (emoji, label) ->
                    Surface(
                        color = colors.panel,
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 3.dp,
                        enabled = enabled,
                        onClick = { lastPick = index; onPick(index) },
                        modifier = Modifier.weight(1f).aspectRatio(0.9f)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(emoji, fontSize = 40.sp)
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlateDuel(
    game: Game,
    isInviter: Boolean,
    otherUsername: String,
    enabled: Boolean,
    onAnswer: (Int) -> Unit
) {
    val colors = TrafficJamTheme.colors
    val quiz = game.quiz.orEmpty()
    val rounds = RoundGameRules.rounds(GameType.PLATE_DUEL, game.board)
    val picked = RoundGameRules.hasPicked(game.board, isInviter)

    rounds.lastOrNull()?.let { (inviterAnswer, inviteeAnswer) ->
        val question = quiz.getOrNull(rounds.size - 1) ?: return@let
        val own = if (isInviter) inviterAnswer else inviteeAnswer
        val other = if (isInviter) inviteeAnswer else inviterAnswer
        val correct = question.answer
        Surface(color = colors.panel2, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "Auflösung: ${question.code} = ${correct?.let(question.options::getOrNull) ?: "?"}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "Du ${if (own == correct) "✓" else "✗"}   ·   $otherUsername ${if (other == correct) "✓" else "✗"}",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    val question = quiz.getOrNull(rounds.size)
    if (game.status != "active" || question == null) return
    Text(
        "Frage ${rounds.size + 1} von ${quiz.size}",
        color = colors.muted,
        style = MaterialTheme.typography.labelMedium
    )
    Text(
        if (question.asksForCountry) "Welches Land hat dieses Kennzeichen?"
        else "Welcher Bezirk? (${COUNTRY_NAMES[question.country] ?: question.country})",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 6.dp)
    )
    LicencePlate(question.code, question.country, Modifier.padding(vertical = 14.dp))
    if (picked) {
        WaitingFor(otherUsername, null)
    } else {
        question.options.forEachIndexed { index, option ->
            OutlinedButton(
                onClick = { onAnswer(index) },
                enabled = enabled,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(50.dp)
            ) { Text(option, color = colors.text) }
        }
    }
}

@Composable
private fun LicencePlate(code: String, country: String?, modifier: Modifier = Modifier) {
    // Country questions show the oval international sticker, district questions a plate with EU strip.
    if (country == "INT") {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(width = 140.dp, height = 84.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .border(3.dp, Color(0xFF1B2230), RoundedCornerShape(50))
        ) {
            Text(code, color = Color(0xFF1B2230), fontFamily = OverpassMono, fontWeight = FontWeight.Bold, fontSize = 34.sp)
        }
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .border(3.dp, Color(0xFF1B2230), RoundedCornerShape(8.dp))
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier.width(28.dp).height(64.dp).background(Color(0xFF1F4FBF))
        ) {
            Text(
                country ?: "A",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = if ((country?.length ?: 1) > 2) 9.sp else 13.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Text(
            code,
            color = Color(0xFF1B2230),
            fontFamily = OverpassMono,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            modifier = Modifier.padding(horizontal = 18.dp)
        )
    }
}

@Composable
private fun WaitingFor(otherUsername: String, detail: String?) {
    val colors = TrafficJamTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        CircularProgressIndicator(strokeWidth = 2.dp, color = colors.accent, modifier = Modifier.size(18.dp))
        Column(Modifier.padding(start = 10.dp)) {
            Text("Warte auf $otherUsername …", style = MaterialTheme.typography.titleSmall)
            if (detail != null) Text(detail, color = colors.muted, style = MaterialTheme.typography.bodySmall)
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
    val colors = TrafficJamTheme.colors
    val rows = GameRules.rows(type)
    val columns = GameRules.columns(type)
    val ownColor = colors.accent
    val otherColor = colors.warning
    Surface(color = colors.panel, shape = RoundedCornerShape(20.dp), shadowElevation = 3.dp) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .widthIn(max = if (type == GameType.TIC_TAC_TOE) 280.dp else 360.dp)
                .padding(10.dp)
        ) {
            for (row in 0 until rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (column in 0 until columns) {
                        val index = row * columns + column
                        val piece = board.getOrNull(index) ?: GameRules.EMPTY
                        val move = if (type == GameType.TIC_TAC_TOE) index else column
                        val allowed = onMove != null && GameRules.isMoveAllowed(type, board, move)
                        val pieceColor = if (piece == ownPiece) ownColor else otherColor
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.panel2)
                                .border(
                                    width = if (index in highlighted) 3.dp else 0.dp,
                                    color = if (index in highlighted) colors.online else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .then(if (allowed) Modifier.clickable { onMove?.invoke(move) } else Modifier)
                        ) {
                            if (piece == GameRules.EMPTY) return@Box
                            if (type == GameType.TIC_TAC_TOE) {
                                Text(
                                    if (piece == '1') "X" else "O",
                                    color = pieceColor,
                                    fontSize = 40.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            } else {
                                Box(Modifier.padding(4.dp).fillMaxSize().clip(CircleShape).background(pieceColor))
                            }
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
    "active" -> when {
        game.gameType?.simultaneous == true -> "Ihr wählt gleichzeitig – der Server deckt auf."
        game.currentTurnUserId == ownUserId -> "Du bist dran."
        else -> "$otherUsername ist dran."
    }
    "finished" -> when (game.winnerUserId) {
        null -> "Unentschieden!"
        ownUserId -> "Du hast gewonnen!"
        else -> "$otherUsername hat gewonnen."
    }
    "declined" -> if (game.inviteeUserId == ownUserId) "Du hast die Einladung abgelehnt."
    else "$otherUsername hat die Einladung abgelehnt."
    else -> "Das Spiel wurde beendet."
}
