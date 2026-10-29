package com.example.trafficjam.ui.moderation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.moderation.ReportedCase
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val REASON_LABELS = mapOf(
    "spam" to "Spam",
    "harassment" to "Belästigung",
    "inappropriate" to "Unangemessen",
    "other" to "Sonstiges"
)
private val CONTEXT_LABELS = mapOf(
    "chat" to "Chat",
    "map" to "Karte",
    "radio" to "Funk",
    "jam" to "Stau-Gruppe",
    "traffic_report" to "Verkehrsmeldung"
)

/**
 * Admin review of reported drivers: each case lists the open reports. "Verwerfen" closes them,
 * "Verwarnen/Stummschalten" adds a strike (warning → 1 h → 24 h), "Sperren" locks the account.
 */
@Composable
fun AdminReportsScreen(authRepository: AuthRepository, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    var cases by remember { mutableStateOf<List<ReportedCase>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        cases = try {
            authRepository.getReportedCases()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            message = "Meldungen konnten nicht geladen werden."
            emptyList()
        }
    }

    fun act(case: ReportedCase, label: String, block: suspend () -> Unit) {
        scope.launch {
            message = try {
                block()
                reloadKey++
                "${case.username}: $label"
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                "Das hat nicht funktioniert."
            }
        }
    }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                Surface(shape = CircleShape, color = Color.Transparent, onClick = onBack) {
                    TjIcon(R.drawable.ic_back, colors.text, modifier = Modifier.padding(10.dp))
                }
                Text("Meldungen prüfen", style = MaterialTheme.typography.titleLarge)
            }
            message?.let { Text(it, color = colors.muted, modifier = Modifier.padding(horizontal = 16.dp)) }
            val loaded = cases
            when {
                loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                loaded.isEmpty() -> Text(
                    "Keine offenen Meldungen. 👍",
                    color = colors.muted,
                    modifier = Modifier.padding(16.dp)
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
                ) {
                    items(loaded, key = { it.userId }) { case ->
                        CaseCard(
                            case = case,
                            onDismiss = { act(case, "Meldungen verworfen") { authRepository.resolveCase(case.userId, "dismissed") } },
                            onStrike = { act(case, "Strike vergeben") { authRepository.resolveCase(case.userId, "strike") } },
                            onBan = { act(case, "gesperrt") { authRepository.resolveCase(case.userId, "ban") } },
                            onUnban = { act(case, "entsperrt") { authRepository.unbanUser(case.userId) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CaseCard(
    case: ReportedCase,
    onDismiss: () -> Unit,
    onStrike: () -> Unit,
    onBan: () -> Unit,
    onUnban: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    var confirmBan by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(16.dp), color = colors.panel, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(case.username, style = MaterialTheme.typography.titleMedium)
            Text(
                buildString {
                    append("${case.openReports} offene Meldung(en) · ${case.strikes} Strike(s)")
                    case.mutedUntil?.let { append(" · stumm bis ${formatTime(it)}") }
                    if (case.bannedAt != null) append(" · gesperrt")
                },
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
            case.reports.take(5).forEach { report ->
                Text(
                    "• ${REASON_LABELS[report.reason] ?: report.reason}" +
                        (report.context?.let { " (${CONTEXT_LABELS[it] ?: it})" } ?: "") +
                        " – von ${report.reporterName}, ${formatTime(report.createdAt)}" +
                        (report.details?.let { ": „$it“" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Verwerfen") }
                Button(
                    onClick = onStrike,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                    modifier = Modifier.weight(1f)
                ) { Text("Strike") }
            }
            if (case.bannedAt != null) {
                TextButton(onClick = onUnban) { Text("Entsperren") }
            } else if (confirmBan) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Wirklich sperren?", color = colors.danger, modifier = Modifier.weight(1f))
                    TextButton(onClick = { confirmBan = false }) { Text("Nein") }
                    TextButton(onClick = onBan) { Text("Ja, sperren", color = colors.danger) }
                }
            } else {
                TextButton(onClick = { confirmBan = true }) { Text("Konto sperren", color = colors.danger) }
            }
        }
    }
}

private fun formatTime(iso: String): String = runCatching {
    DateTimeFormatter.ofPattern("dd.MM. HH:mm").format(Instant.parse(iso).atZone(ZoneId.systemDefault()))
}.getOrDefault(iso)

/** Text for a live strike notice. */
fun moderationNoticeText(step: String, mutedUntil: String?): String = when (step) {
    "warning" -> "Verwarnung: Deine Nachricht wurde nicht zugestellt. Bitte bleib freundlich."
    "review" -> "Du bist bis ${mutedUntil?.let(::formatTime) ?: "später"} stummgeschaltet. Dein Konto wird geprüft."
    else -> "Du bist bis ${mutedUntil?.let(::formatTime) ?: "später"} stummgeschaltet."
}
