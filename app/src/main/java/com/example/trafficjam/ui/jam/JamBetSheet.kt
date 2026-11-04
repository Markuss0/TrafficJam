package com.example.trafficjam.ui.jam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.jam.JamBets
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.launch

private val BET_MINUTES = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120)

enum class JamGame { BET, SLF }

/** The games of a jam group. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamGamePicker(onPick: (JamGame) -> Unit, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(stringResource(R.string.jam_games_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
            listOf(
                Triple(JamGame.BET, R.string.jam_bet_title, R.string.jam_bet_tagline),
                Triple(JamGame.SLF, R.string.game_slf, R.string.game_slf_tagline)
            ).forEach { (game, title, tagline) ->
                Surface(
                    color = colors.panel2,
                    shape = RoundedCornerShape(16.dp),
                    onClick = { onPick(game) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(tagline), color = colors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Stau-Tipp: one guess per jam by tapping a time, so it stays possible without typing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamBetSheet(authRepository: AuthRepository, groupId: String, onFailed: () -> Unit, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    var bets by remember(groupId) { mutableStateOf<JamBets?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(groupId) {
        runCatching { authRepository.getJamBets(groupId) }
            .onSuccess { bets = it }
            .onFailure {
                onFailed()
                onDismiss()
            }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(stringResource(R.string.jam_bet_title), style = MaterialTheme.typography.titleLarge)
            val current = bets
            if (current == null) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                return@Column
            }
            val own = current.ownMinutes
            Text(
                when {
                    !current.open -> stringResource(R.string.jam_bet_closed)
                    own != null -> stringResource(R.string.jam_bet_own, own)
                    else -> stringResource(R.string.jam_bet_question)
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                stringResource(R.string.jam_bet_rule),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
            )
            if (current.open && own == null) {
                BET_MINUTES.chunked(3).forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        row.forEach { minutes ->
                            Surface(
                                color = colors.panel2,
                                shape = RoundedCornerShape(14.dp),
                                enabled = !busy,
                                onClick = {
                                    busy = true
                                    scope.launch {
                                        runCatching { authRepository.placeJamBet(groupId, minutes) }
                                            .onSuccess { bets = it }
                                            .onFailure { onFailed() }
                                        busy = false
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    stringResource(R.string.jam_bet_minutes, minutes),
                                    style = MaterialTheme.typography.titleSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 14.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (current.bets.isNotEmpty()) {
                Text(
                    stringResource(R.string.jam_bet_group),
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
                current.bets.forEach { bet ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(bet.username, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.jam_bet_minutes, bet.minutes), color = colors.muted)
                    }
                }
            }
        }
    }
}
