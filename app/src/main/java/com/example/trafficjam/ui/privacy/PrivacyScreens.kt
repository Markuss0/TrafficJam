package com.example.trafficjam.ui.privacy

import com.example.trafficjam.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import com.example.trafficjam.ui.components.keyboardAwareDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

/** Short, plain summary shown before the first use. Keep in sync with the backend retention jobs. */
private val PRIVACY_SUMMARY = listOf(
    "📍" to R.string.privacy_summary_location,
    "💬" to R.string.privacy_summary_chats,
    "⚠️" to R.string.privacy_summary_reports,
    "🗑️" to R.string.privacy_summary_delete
)

private const val PRIVACY_POLICY_DRAFT = """ENTWURF – noch nicht rechtlich geprüft.

1. Verantwortlicher
[Name und Anschrift des Betreibers folgen]

2. Welche Daten wir verarbeiten
• Konto: E-Mail-Adresse, Benutzername, Passwort (nur verschlüsselt gespeichert), optional Profilbild, Auto, Kennzeichen-Bezirk und Status.
• Standort: deine letzte Position, Geschwindigkeit und Fahrtrichtung, solange du die App nutzt oder eine Fahrt gestartet hast. Andere Nutzer sehen nur eine gerundete Position. Es wird kein Verlauf gespeichert.
• Nachrichten: Chat-Anfragen, private Chats, Stau-Gruppen, Sprachnachrichten und Mini-Spiele.
• Meldungen: Verkehrsmeldungen mit ungefährer Position, Text und optional Foto (ohne Metadaten), Abstimmungen „Noch da“/„Weg“.
• Sicherheit: Blockierungen und Meldungen über andere Nutzer.
• Geräte: Push-Token, damit wir dich benachrichtigen können.

3. Zweck
Fahrer im selben Stau zusammenbringen, Nachrichten zustellen, vor Gefahren auf der Strecke warnen und Missbrauch verhindern.

4. Speicherdauer
• Standort: 15 Minuten nach dem letzten Update gelöscht.
• Sprachnachrichten: 30 Tage.
• Verkehrsmeldungen: 24 Stunden nach Ablauf.
• Konto, Chats und übrige Daten: bis du sie oder dein Konto löschst.

5. Deine Rechte
Du kannst deine Daten jederzeit im Tab „Ich“ herunterladen (Auskunft, Datenübertragbarkeit) und dein Konto löschen. Beim Löschen werden auch deine Chats entfernt – auch für deine Chatpartner. Für weitere Fragen: [Kontakt folgt].

6. Weitergabe
Keine Weitergabe an Werbepartner. Es gibt keine Push-Nachrichten über Dritte: Nachrichten kommen nur an, solange die App geöffnet ist. Der Server läuft bei [Hosting-Anbieter folgt]."""

@Composable
fun PrivacyConsentScreen(
    busy: Boolean,
    errorMessage: String?,
    onAccept: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    var showPolicy by rememberSaveable { mutableStateOf(false) }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.privacy_intro),
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium
            )
            PRIVACY_SUMMARY.forEach { (icon, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(icon, style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
                }
            }
            TextButton(onClick = { showPolicy = true }) { Text(stringResource(R.string.privacy_read_policy)) }
            errorMessage?.let { Text(it, color = colors.danger) }
            Button(
                onClick = onAccept,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                if (busy) CircularProgressIndicator(Modifier.padding(4.dp)) else Text(stringResource(R.string.privacy_accept))
            }
            Text(
                stringResource(R.string.privacy_required),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = onLogout, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.privacy_decline))
            }
        }
    }
    if (showPolicy) PrivacyPolicyDialog(onDismiss = { showPolicy = false })
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.privacy_policy)) },
        text = {
            Text(
                // The full policy draft is German only until it has been reviewed legally.
                listOf(stringResource(R.string.privacy_policy_german_only), PRIVACY_POLICY_DRAFT).filter { it.isNotEmpty() }
                    .joinToString("\n\n"),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) } }
    )
}

/** "Datenschutz" card in the profile tab: policy, data export and account deletion. */
@Composable
fun PrivacySection(authRepository: AuthRepository, onAccountDeleted: () -> Unit) {
    val colors = TrafficJamTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        exporting = true
        message = null
        scope.launch {
            message = try {
                val data = authRepository.exportMyData()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(data) }
                        ?: error("Cannot open export file")
                }
                context.getString(R.string.privacy_export_done)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                context.getString(R.string.privacy_export_failed)
            } finally {
                exporting = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.privacy_section), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { showPolicy = true }) { Text(stringResource(R.string.privacy_policy)) }
        OutlinedButton(
            onClick = { exportLauncher.launch("trafficjam-daten.json") },
            enabled = !exporting,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(if (exporting) R.string.privacy_preparing else R.string.privacy_download))
        }
        OutlinedButton(onClick = { showDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.privacy_delete_account), color = colors.danger)
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }

    if (showPolicy) PrivacyPolicyDialog(onDismiss = { showPolicy = false })
    if (showDelete) {
        DeleteAccountDialog(
            authRepository = authRepository,
            onDismiss = { showDelete = false },
            onDeleted = {
                showDelete = false
                onAccountDeleted()
            }
        )
    }
}

@Composable
private fun DeleteAccountDialog(
    authRepository: AuthRepository,
    onDismiss: () -> Unit,
    onDeleted: () -> Unit
) {
    val context = LocalContext.current
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        properties = com.example.trafficjam.ui.components.KeyboardDialogProperties,
        modifier = Modifier.keyboardAwareDialog(),
        title = { Text(stringResource(R.string.privacy_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.privacy_delete_text))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text(stringResource(R.string.privacy_password_confirm)) },
                    singleLine = true,
                    enabled = !deleting,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = colors.danger) }
            }
        },
        confirmButton = {
            Button(
                enabled = password.isNotEmpty() && !deleting,
                colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                onClick = {
                    deleting = true
                    scope.launch {
                        try {
                            authRepository.deleteAccount(password)
                            onDeleted()
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (failure: Exception) {
                            error = context.getString(
                                when ((failure as? HttpException)?.code()) {
                                    403 -> R.string.privacy_wrong_password
                                    429 -> R.string.privacy_too_many
                                    else -> R.string.privacy_delete_failed
                                }
                            )
                        } finally {
                            deleting = false
                        }
                    }
                }
            ) { Text(stringResource(if (deleting) R.string.privacy_deleting else R.string.privacy_delete_forever)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !deleting) { Text(stringResource(R.string.common_cancel)) } }
    )
}
