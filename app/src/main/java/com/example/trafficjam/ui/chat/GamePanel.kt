package com.example.trafficjam.ui.chat

import kotlinx.coroutines.delay
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import android.content.res.Resources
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
import com.example.trafficjam.ui.components.keyboardAwareDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.trafficjam.model.chat.QuizQuestion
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
    GameType.JAM_QUIZ -> GameOrange
    GameType.BATTLESHIP -> GameBlue
    GameType.HANGMAN -> GamePurple
    GameType.WORD_CHAIN -> GameGreen
}

private fun GameType.symbol(): String = when (this) {
    GameType.TIC_TAC_TOE -> "#"
    GameType.CONNECT_FOUR -> "●"
    GameType.ROCK_PAPER_SCISSORS -> "✌"
    GameType.PLATE_DUEL -> "B·"
    GameType.JAM_QUIZ -> "?"
    GameType.BATTLESHIP -> "⚓"
    GameType.HANGMAN -> "A_"
    GameType.WORD_CHAIN -> "A→Z"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePickerSheet(otherUsername: String, onPick: (GameType) -> Unit, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    // All games have to be reachable: open fully and scroll on small screens.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.panel
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(stringResource(R.string.game_start_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.game_invite_hint, otherUsername),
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
                                Text(stringResource(type.labelRes), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(type.taglineRes),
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
                Text(stringResource(type.labelRes), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                val invitedMe = game.status == "invited" && game.inviteeUserId == ownUserId
                Text(
                    when {
                        invitedMe -> stringResource(R.string.game_invites_you, otherUsername)
                        game.status == "invited" -> stringResource(R.string.game_wait_accept, otherUsername)
                        else -> stringResource(R.string.game_running)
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
                        ) { Text(stringResource(R.string.game_join)) }
                        TextButton(onClick = onDecline, enabled = !busy) { Text(stringResource(R.string.common_decline), color = colors.muted) }
                        if (!canPlay) DrivingHint()
                    }
                    game.status == "invited" ->
                        TextButton(onClick = onWithdraw, enabled = !busy) { Text(stringResource(R.string.game_withdraw)) }
                    else -> Button(
                        onClick = onOpen,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.game_open)) }
                }
            }
        }
    }
}

@Composable
private fun DrivingHint() {
    Text(
        stringResource(R.string.only_stopped_or_passenger),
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
    loadOwnShips: suspend (String) -> List<Int>,
    loadOwnWord: suspend (String) -> String?,
    onPlayWord: (String) -> Unit,
    onTimeUp: () -> Unit,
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
                    stringResource(type.labelRes),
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
                    Text(stringResource(R.string.common_you), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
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
                statusText(LocalContext.current.resources, game, ownUserId, otherUsername),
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
                GameType.JAM_QUIZ -> JamQuiz(game, isInviter, otherUsername, canPlay && !busy, onMove)
                GameType.BATTLESHIP -> {
                    val myTurn = active && game.currentTurnUserId == ownUserId
                    Battleship(game, isInviter, if (myTurn && canPlay && !busy) onMove else null, loadOwnShips)
                    if (myTurn && !canPlay) DrivingHint()
                }
                GameType.HANGMAN -> {
                    val myTurn = active && game.currentTurnUserId == ownUserId
                    Hangman(game, isInviter, if (myTurn && canPlay && !busy) onMove else null, loadOwnWord)
                    if (myTurn && !canPlay) DrivingHint()
                }
                GameType.WORD_CHAIN -> {
                    val myTurn = active && game.currentTurnUserId == ownUserId
                    WordChain(game, myTurn, canPlay && !busy, onPlayWord, onTimeUp)
                    if (myTurn && !canPlay) DrivingHint()
                }
            }
            if (active && !canPlay && type.simultaneous) DrivingHint()

            Spacer(Modifier.height(20.dp))
            if (active) {
                TextButton(onClick = onEnd, enabled = !busy) { Text(stringResource(R.string.game_end), color = colors.danger) }
            } else {
                Button(
                    onClick = onRematch,
                    enabled = !busy && canPlay,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) { Text(stringResource(R.string.game_rematch)) }
                TextButton(onClick = onClose) { Text(stringResource(R.string.game_back_to_chat)) }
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
    "A" to R.string.game_country_a, "D" to R.string.game_country_d, "CH" to R.string.game_country_ch,
    "I" to R.string.game_country_i, "SLO" to R.string.game_country_slo, "SK" to R.string.game_country_sk
)

private val RPS_LABELS = listOf("✊" to R.string.game_rock, "✋" to R.string.game_paper, "✌" to R.string.game_scissors)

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
            null -> stringResource(R.string.game_draw_round)
            if (isInviter) 1 else 2 -> stringResource(R.string.game_point_you)
            else -> stringResource(R.string.game_point_other, otherUsername)
        }
        Surface(color = colors.panel2, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
                Text(stringResource(R.string.game_round, rounds.size), color = colors.muted, style = MaterialTheme.typography.labelSmall)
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
            WaitingFor(otherUsername, lastPick?.let { stringResource(R.string.game_you_picked, stringResource(RPS_LABELS[it].second)) })
        } else {
            Text(stringResource(R.string.game_pick_hidden), color = colors.muted, style = MaterialTheme.typography.bodyMedium)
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
                            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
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
                    stringResource(R.string.game_solution, question.code.orEmpty(), correct?.let(question.options::getOrNull) ?: "?"),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "${stringResource(R.string.common_you)} ${if (own == correct) "✓" else "✗"}   ·   $otherUsername ${if (other == correct) "✓" else "✗"}",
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
        stringResource(R.string.game_question_of, rounds.size + 1, quiz.size),
        color = colors.muted,
        style = MaterialTheme.typography.labelMedium
    )
    Text(
        if (question.asksForCountry) stringResource(R.string.game_which_country)
        else stringResource(
            R.string.game_which_district,
            COUNTRY_NAMES[question.country]?.let { stringResource(it) } ?: question.country.orEmpty()
        ),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 6.dp)
    )
    LicencePlate(question.code.orEmpty(), question.country, Modifier.padding(vertical = 14.dp))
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

private const val BATTLESHIP_SIZE = 8

/** Schiffe versenken: the enemy water to shoot at, below it the own fleet with the enemy's shots. */
@Composable
private fun Battleship(game: Game, isInviter: Boolean, onShoot: ((Int) -> Unit)?, loadOwnShips: suspend (String) -> List<Int>) {
    val cells = BATTLESHIP_SIZE * BATTLESHIP_SIZE
    val firstShots = game.board.take(cells)
    val secondShots = game.board.drop(cells)
    val ownShots = if (isInviter) firstShots else secondShots
    val enemyShots = if (isInviter) secondShots else firstShots
    var ownShips by remember(game.id) { mutableStateOf<Set<Int>>(emptySet()) }
    LaunchedEffect(game.id) { runCatching { loadOwnShips(game.id) }.onSuccess { ownShips = it.toSet() } }

    Text(stringResource(R.string.battleship_enemy_water), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 6.dp))
    BattleshipGrid(shots = ownShots, ships = emptySet(), onCell = onShoot)
    Text(stringResource(R.string.battleship_own_fleet), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    BattleshipGrid(shots = enemyShots, ships = ownShips, onCell = null, modifier = Modifier.fillMaxWidth(0.7f))
}

@Composable
private fun BattleshipGrid(shots: String, ships: Set<Int>, onCell: ((Int) -> Unit)?, modifier: Modifier = Modifier.fillMaxWidth()) {
    val colors = TrafficJamTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = modifier) {
        for (row in 0 until BATTLESHIP_SIZE) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                for (column in 0 until BATTLESHIP_SIZE) {
                    val cell = row * BATTLESHIP_SIZE + column
                    val shot = shots.getOrNull(cell) ?: '.'
                    val background = when {
                        shot == 's' -> colors.danger
                        shot == 'h' -> colors.warning
                        cell in ships -> colors.accent
                        else -> colors.panel2
                    }
                    val clickable = onCell != null && shot == '.'
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(background)
                            .then(if (clickable) Modifier.clickable { onCell?.invoke(cell) } else Modifier)
                    ) {
                        when (shot) {
                            'm' -> Text("•", color = colors.muted)
                            'h', 's' -> Text("✕", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private const val HANGMAN_MIN_LENGTH = 3
private const val HANGMAN_MAX_LENGTH = 20

/** Galgenmännchen: the inviter chooses the word before inviting. The server checks it again. */
@Composable
fun HangmanWordDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var word by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = com.example.trafficjam.ui.components.KeyboardDialogProperties,
        modifier = Modifier.keyboardAwareDialog(),
        title = { Text(stringResource(R.string.hangman_choose_word)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.hangman_word_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = word,
                    onValueChange = { input -> word = input.filter(Char::isLetter).take(HANGMAN_MAX_LENGTH) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(word) }, enabled = word.length >= HANGMAN_MIN_LENGTH) {
                Text(stringResource(R.string.hangman_invite))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

/** Galgenmännchen: drawing, word and the letters; the player who chose the word only watches. */
@Composable
private fun Hangman(game: Game, isInviter: Boolean, onGuess: ((Int) -> Unit)?, loadOwnWord: suspend (String) -> String?) {
    val colors = TrafficJamTheme.colors
    val state = game.hangman ?: return
    val wrong = game.board.count { it == 'm' }
    var ownWord by remember(game.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(game.id, isInviter) {
        if (isInviter) runCatching { loadOwnWord(game.id) }.onSuccess { ownWord = it }
    }

    HangmanDrawing(wrong, Modifier.size(140.dp))
    Text(
        stringResource(R.string.hangman_wrong, wrong, state.maxWrong),
        color = colors.muted,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(top = 4.dp)
    )
    Text(
        state.masked.toList().joinToString(" "),
        fontFamily = OverpassMono,
        fontWeight = FontWeight.Bold,
        fontSize = if (state.masked.length > 12) 20.sp else 28.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 10.dp)
    )
    val hint = when {
        state.word != null -> stringResource(R.string.hangman_word_was, state.word)
        ownWord != null -> stringResource(R.string.hangman_own_word, ownWord.orEmpty())
        else -> null
    }
    if (hint != null) Text(hint, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 10.dp))

    ('A'..'Z').toList().chunked(7).forEach { row ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        ) {
            row.forEach { letter ->
                val cell = game.board.getOrNull(letter - 'A') ?: '.'
                val clickable = onGuess != null && cell == '.'
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when (cell) {
                                'h' -> colors.online
                                'm' -> colors.danger
                                else -> colors.panel2
                            }
                        )
                        .then(if (clickable) Modifier.clickable { onGuess?.invoke(letter.code) } else Modifier)
                ) {
                    Text(
                        letter.toString(),
                        color = if (cell == '.') colors.text else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Gets one line further with every wrong letter. */
@Composable
private fun HangmanDrawing(wrong: Int, modifier: Modifier = Modifier) {
    val color = TrafficJamTheme.colors.text
    Canvas(modifier) {
        val stroke = size.width * 0.03f
        fun line(fromX: Float, fromY: Float, toX: Float, toY: Float) = drawLine(
            color,
            Offset(size.width * fromX, size.height * fromY),
            Offset(size.width * toX, size.height * toY),
            stroke,
            StrokeCap.Round
        )
        if (wrong >= 1) line(0.1f, 0.95f, 0.6f, 0.95f)
        if (wrong >= 2) line(0.25f, 0.95f, 0.25f, 0.05f)
        if (wrong >= 3) line(0.25f, 0.05f, 0.7f, 0.05f)
        if (wrong >= 4) line(0.7f, 0.05f, 0.7f, 0.18f)
        if (wrong >= 5) drawCircle(color, size.width * 0.09f, Offset(size.width * 0.7f, size.height * 0.27f), style = Stroke(stroke))
        if (wrong >= 6) line(0.7f, 0.36f, 0.7f, 0.65f)
        if (wrong >= 7) {
            line(0.7f, 0.43f, 0.57f, 0.55f)
            line(0.7f, 0.43f, 0.83f, 0.55f)
        }
        if (wrong >= 8) {
            line(0.7f, 0.65f, 0.58f, 0.82f)
            line(0.7f, 0.65f, 0.82f, 0.82f)
        }
    }
}

private const val WORD_CHAIN_VISIBLE_WORDS = 8

/** Wörter-Kette: countdown, the input on the own turn and the last words. */
@Composable
private fun WordChain(game: Game, myTurn: Boolean, enabled: Boolean, onPlay: (String) -> Unit, onTimeUp: () -> Unit) {
    val colors = TrafficJamTheme.colors
    val state = game.wordChain ?: return
    var left by remember(game.moveCount, game.status) { mutableStateOf(state.secondsLeft ?: 0) }
    var word by remember(game.moveCount) { mutableStateOf("") }
    LaunchedEffect(game.moveCount, game.status) {
        if (game.status != "active") return@LaunchedEffect
        while (left > 0) {
            delay(1000)
            left--
        }
        // A moment later, so the server clock is surely over too.
        delay(1000)
        onTimeUp()
    }

    if (game.status == "active") {
        Text(
            left.toString(),
            fontFamily = OverpassMono,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            color = if (left <= 10) colors.danger else colors.accent
        )
        Text(
            state.requiredLetter?.let { stringResource(R.string.word_chain_next, it) } ?: stringResource(R.string.word_chain_first),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.word_chain_rules, state.secondsPerMove),
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
        )
    }
    if (myTurn) {
        OutlinedTextField(
            value = word,
            onValueChange = { input -> word = input.filter(Char::isLetter).take(24) },
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { onPlay(word) },
            enabled = enabled && word.length >= 3,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(50.dp)
        ) { Text(stringResource(R.string.word_chain_play)) }
    }
    Spacer(Modifier.height(12.dp))
    state.words.takeLast(WORD_CHAIN_VISIBLE_WORDS).asReversed().forEachIndexed { index, chainWord ->
        Text(
            chainWord,
            fontFamily = OverpassMono,
            fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
            color = if (index == 0) colors.text else colors.muted,
            modifier = Modifier.padding(vertical = 2.dp)
        )
    }
}

/** Meaning of a traffic-sign key from the Stau-Quiz in the app language. */
private val SIGN_MEANINGS = mapOf(
    "stop" to R.string.sign_stop, "no_entry" to R.string.sign_no_entry, "children" to R.string.sign_children,
    "roadworks" to R.string.sign_roadworks, "parking" to R.string.sign_parking, "no_bicycles" to R.string.sign_no_bicycles,
    "no_pedestrians" to R.string.sign_no_pedestrians, "traffic_lights" to R.string.sign_traffic_lights,
    "danger" to R.string.sign_danger, "bus_stop" to R.string.sign_bus_stop
)

@Composable
private fun quizOptionText(question: QuizQuestion, option: String): String =
    if (question.kind == "sign") SIGN_MEANINGS[option]?.let { stringResource(it) } ?: option else option

/** Stau-Quiz: car brands (answer: flag), capitals (flag → city), traffic signs (symbol → meaning). */
@Composable
private fun JamQuiz(
    game: Game,
    isInviter: Boolean,
    otherUsername: String,
    enabled: Boolean,
    onAnswer: (Int) -> Unit
) {
    val colors = TrafficJamTheme.colors
    val quiz = game.quiz.orEmpty()
    val rounds = RoundGameRules.rounds(GameType.JAM_QUIZ, game.board)
    val picked = RoundGameRules.hasPicked(game.board, isInviter)

    rounds.lastOrNull()?.let { (inviterAnswer, inviteeAnswer) ->
        val question = quiz.getOrNull(rounds.size - 1) ?: return@let
        val own = if (isInviter) inviterAnswer else inviteeAnswer
        val other = if (isInviter) inviteeAnswer else inviterAnswer
        val correct = question.answer
        Surface(color = colors.panel2, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    stringResource(
                        R.string.game_solution,
                        question.prompt.orEmpty(),
                        correct?.let(question.options::getOrNull)?.let { quizOptionText(question, it) } ?: "?"
                    ),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "${stringResource(R.string.common_you)} ${if (own == correct) "✓" else "✗"}   ·   $otherUsername ${if (other == correct) "✓" else "✗"}",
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
        stringResource(R.string.game_question_of, rounds.size + 1, quiz.size),
        color = colors.muted,
        style = MaterialTheme.typography.labelMedium
    )
    Text(
        when (question.kind) {
            "brand" -> stringResource(R.string.quiz_brand)
            "capital" -> stringResource(R.string.quiz_capital)
            else -> stringResource(R.string.quiz_sign)
        },
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 6.dp)
    )
    Text(
        question.prompt.orEmpty(),
        fontSize = if (question.kind == "brand") 26.sp else 56.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 14.dp)
    )
    if (picked) {
        WaitingFor(otherUsername, null)
    } else {
        question.options.forEachIndexed { index, option ->
            OutlinedButton(
                onClick = { onAnswer(index) },
                enabled = enabled,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(50.dp)
            ) {
                Text(
                    quizOptionText(question, option),
                    color = colors.text,
                    fontSize = if (question.kind == "brand") 24.sp else 16.sp
                )
            }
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
            Text(stringResource(R.string.game_waiting_for, otherUsername), style = MaterialTheme.typography.titleSmall)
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

private fun statusText(resources: Resources, game: Game, ownUserId: String, otherUsername: String): String = when (game.status) {
    "invited" -> if (game.inviteeUserId == ownUserId) resources.getString(R.string.game_status_invites_you, otherUsername)
    else resources.getString(R.string.game_status_wait_accept, otherUsername)
    "active" -> when {
        game.gameType?.simultaneous == true -> resources.getString(R.string.game_status_simultaneous)
        game.currentTurnUserId == ownUserId -> resources.getString(R.string.game_status_your_turn)
        else -> resources.getString(R.string.game_status_their_turn, otherUsername)
    }
    "finished" -> when (game.winnerUserId) {
        null -> resources.getString(R.string.game_status_draw)
        ownUserId -> resources.getString(R.string.game_status_you_won)
        else -> resources.getString(R.string.game_status_they_won, otherUsername)
    }
    "declined" -> if (game.inviteeUserId == ownUserId) resources.getString(R.string.game_status_you_declined)
    else resources.getString(R.string.game_status_they_declined, otherUsername)
    else -> resources.getString(R.string.game_status_ended)
}
