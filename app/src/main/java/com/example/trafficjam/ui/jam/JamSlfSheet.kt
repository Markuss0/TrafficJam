package com.example.trafficjam.ui.jam

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.R
import com.example.trafficjam.model.jam.SlfAnswersRequest
import com.example.trafficjam.model.jam.SlfRound
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.theme.OverpassMono
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import retrofit2.HttpException

private const val REFRESH_MILLIS = 3_000L
private const val MAX_ANSWER_LENGTH = 40

/** Stadt-Land-Fluss of a jam group; refreshes itself while it is open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamSlfSheet(authRepository: AuthRepository, groupId: String, onDismiss: () -> Unit) {
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    var round by remember(groupId) { mutableStateOf<SlfRound?>(null) }
    var loaded by remember(groupId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(groupId) {
        while (true) {
            try {
                round = authRepository.getSlfRound(groupId)
                loaded = true
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                if (!loaded) error = R.string.slf_failed
            }
            delay(REFRESH_MILLIS)
        }
    }

    fun act(rejected: Int, action: suspend () -> SlfRound?) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                round = action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = if (failure is HttpException && failure.code() == 400) rejected else R.string.slf_failed
            } finally {
                busy = false
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(stringResource(R.string.game_slf), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.slf_rule),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
            )
            val current = round
            when {
                !loaded && error == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                current?.open == true -> OpenRound(current, busy) { city, country, river ->
                    act(R.string.slf_rejected) {
                        authRepository.answerSlfRound(groupId, SlfAnswersRequest(city, country, river))
                    }
                }
                else -> {
                    if (current != null) Results(current)
                    Button(
                        onClick = { act(R.string.slf_failed) { authRepository.startSlfRound(groupId) } },
                        enabled = !busy && loaded,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(50.dp)
                    ) { Text(stringResource(R.string.slf_new_round)) }
                }
            }
            error?.let {
                Text(
                    stringResource(it),
                    color = colors.danger,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun OpenRound(round: SlfRound, busy: Boolean, onSend: (String, String, String) -> Unit) {
    val colors = TrafficJamTheme.colors
    var city by remember(round.id) { mutableStateOf("") }
    var country by remember(round.id) { mutableStateOf("") }
    var river by remember(round.id) { mutableStateOf("") }
    var left by remember(round.id) { mutableIntStateOf(round.secondsLeft) }
    LaunchedEffect(round.id, round.secondsLeft) {
        left = round.secondsLeft
        while (left > 0) {
            delay(1000)
            left--
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.slf_letter, round.letter),
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            left.toString(),
            fontFamily = OverpassMono,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            color = if (left <= 15) colors.danger else colors.accent
        )
    }
    if (round.answered) {
        Text(
            stringResource(R.string.slf_waiting, round.answeredCount, round.memberCount),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 12.dp)
        )
        return
    }
    AnswerField(R.string.slf_city, city) { city = it }
    AnswerField(R.string.slf_country, country) { country = it }
    AnswerField(R.string.slf_river, river) { river = it }
    Button(
        onClick = { onSend(city, country, river) },
        enabled = !busy && (city.isNotBlank() || country.isNotBlank() || river.isNotBlank()),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(50.dp)
    ) { Text(stringResource(R.string.slf_send)) }
}

@Composable
private fun AnswerField(label: Int, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(MAX_ANSWER_LENGTH)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
    )
}

@Composable
private fun Results(round: SlfRound) {
    val colors = TrafficJamTheme.colors
    Text(
        stringResource(R.string.slf_results, round.letter),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    if (round.results.isEmpty()) {
        Text(stringResource(R.string.slf_no_answers), color = colors.muted, style = MaterialTheme.typography.bodyMedium)
    }
    round.results.forEach { result ->
        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(result.username, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.slf_points, result.points), fontWeight = FontWeight.Bold, color = colors.accent)
            }
            Text(
                listOf(result.city, result.country, result.river).joinToString(" · ") { it ?: "–" },
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
