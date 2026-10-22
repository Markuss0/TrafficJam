package com.example.trafficjam.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.trafficjam.BuildConfig
import com.example.trafficjam.model.auth.LoginRequest
import com.example.trafficjam.model.auth.RegisterRequest
import com.example.trafficjam.service.auth.AuthRepository
import com.google.gson.Gson
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.util.UUID
import kotlin.random.Random

private enum class AuthMode { LOGIN, REGISTER }

private val CredentialTextColor = Color(0xFF1B1B1F)

@Composable
fun AuthScreen(
    authRepository: AuthRepository,
    noticeMessage: String? = null,
    modifier: Modifier = Modifier
) {
    var mode by rememberSaveable { mutableStateOf(AuthMode.LOGIN) }
    var email by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var isLoading by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Traffic Jam", style = MaterialTheme.typography.displaySmall)
        Text(
            text = if (mode == AuthMode.LOGIN) "Anmelden" else "Konto erstellen",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp)
        )

        noticeMessage?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }

        if (BuildConfig.DEBUG) {
            // TEST: quick start for the test phase, creates a throwaway account per device.
            Button(
                onClick = {
                    scope.launch {
                        isLoading = true
                        errorMessage = null
                        try {
                            registerQuickTestAccount(authRepository)
                        } catch (error: Exception) {
                            errorMessage = error.toUserMessage(AuthMode.REGISTER)
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text("Ohne Anmeldung starten", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Testphase: legt automatisch ein Testkonto an. Oder unten mit E-Mail anmelden:",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
            )
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it; errorMessage = null },
            label = { Text("E-Mail") },
            singleLine = true,
            colors = credentialFieldColors(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (mode == AuthMode.REGISTER) {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it; errorMessage = null },
                label = { Text("Benutzername") },
                supportingText = { Text("3–30 Zeichen") },
                singleLine = true,
                colors = credentialFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMessage = null },
            label = { Text("Passwort") },
            supportingText = if (mode == AuthMode.REGISTER) {
                { Text("Mindestens 8 Zeichen") }
            } else {
                null
            },
            visualTransformation = if (passwordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                TextButton(onClick = { passwordVisible = !passwordVisible }) {
                    Text(if (passwordVisible) "Verbergen" else "Anzeigen")
                }
            },
            singleLine = true,
            colors = credentialFieldColors(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )

        errorMessage?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 12.dp)
            )
        }

        Button(
            onClick = {
                val validationError = validate(mode, email, username, password)
                if (validationError != null) {
                    errorMessage = validationError
                    return@Button
                }
                scope.launch {
                    isLoading = true
                    errorMessage = null
                    try {
                        if (mode == AuthMode.LOGIN) {
                            authRepository.login(LoginRequest(email.trim(), password))
                        } else {
                            authRepository.register(
                                RegisterRequest(email.trim(), username.trim(), password)
                            )
                        }
                    } catch (error: Exception) {
                        errorMessage = error.toUserMessage(mode)
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
        ) {
            if (isLoading) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(24.dp),
                        strokeWidth = 2.dp
                    )
                    Text(if (mode == AuthMode.LOGIN) "Anmeldung läuft …" else "Konto wird erstellt …")
                }
            } else {
                Text(if (mode == AuthMode.LOGIN) "Anmelden" else "Registrieren")
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (mode == AuthMode.LOGIN) "Noch kein Konto?" else "Bereits registriert?")
            TextButton(
                enabled = !isLoading,
                onClick = {
                    mode = if (mode == AuthMode.LOGIN) AuthMode.REGISTER else AuthMode.LOGIN
                    password = ""
                    errorMessage = null
                }
            ) {
                Text(if (mode == AuthMode.LOGIN) "Registrieren" else "Anmelden")
            }
        }
    }
}

/**
 * Debug builds only: creates a throwaway account so testers can skip e-mail and password.
 * The session is stored like a normal login, so the app stays logged in on this device.
 */
private suspend fun registerQuickTestAccount(authRepository: AuthRepository) {
    repeat(3) { attempt ->
        val id = UUID.randomUUID().toString().replace("-", "")
        try {
            authRepository.register(
                RegisterRequest(
                    email = "test-${id.take(12)}@trafficjam.test",
                    username = "Fahrer-${Random.nextInt(1_000, 10_000)}",
                    password = id
                )
            )
            return
        } catch (error: HttpException) {
            if (error.code() != 409 || attempt == 2) throw error
        }
    }
}

private fun validate(mode: AuthMode, email: String, username: String, password: String): String? {
    if (email.isBlank() || !email.contains('@')) return "Bitte gib eine gültige E-Mail-Adresse ein."
    if (mode == AuthMode.REGISTER && username.trim().length !in 3..30) {
        return "Der Benutzername muss 3–30 Zeichen lang sein."
    }
    if (password.isBlank()) return "Bitte gib dein Passwort ein."
    if (mode == AuthMode.REGISTER && password.length !in 8..128) {
        return "Das Passwort muss mindestens 8 Zeichen lang sein."
    }
    return null
}

@Composable
private fun credentialFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = CredentialTextColor,
    unfocusedTextColor = CredentialTextColor,
    disabledTextColor = CredentialTextColor
)

private fun Exception.toUserMessage(mode: AuthMode): String = when {
    this is java.net.SocketTimeoutException ->
        "Die Anfrage dauert zu lange. Prüfe, ob das Backend auf deinem PC läuft."
    this is IOException -> "Backend nicht erreichbar. Prüfe die Serveradresse und Verbindung."
    this is HttpException && code() == 401 -> "E-Mail oder Passwort ist falsch."
    this is HttpException && code() == 409 && mode == AuthMode.REGISTER -> when (conflictField()) {
        "email" -> "Diese E-Mail-Adresse wird bereits verwendet."
        "username" -> "Dieser Benutzername wird bereits verwendet."
        else -> "E-Mail-Adresse oder Benutzername wird bereits verwendet."
    }
    this is HttpException && code() == 429 -> retryAfterMessage()
    this is HttpException && code() >= 500 -> "Der Server hat gerade ein Problem. Bitte versuche es später erneut."
    this is HttpException && code() in 400..499 -> "Die eingegebenen Daten wurden abgelehnt."
    else -> "Anmeldung derzeit nicht möglich. Bitte versuche es erneut."
}

private data class ConflictResponse(val field: String?)

private fun HttpException.conflictField(): String? =
    parseConflictField(response()?.errorBody()?.string().orEmpty())

private fun HttpException.retryAfterMessage(): String {
    val seconds = response()?.headers()?.get("Retry-After")?.toLongOrNull()
        ?: return "Zu viele Versuche. Bitte warte kurz und versuche es erneut."
    val minutes = maxOf(1, (seconds + 59) / 60)
    return "Zu viele Versuche. Bitte warte etwa $minutes ${if (minutes == 1L) "Minute" else "Minuten"}."
}

internal fun parseConflictField(responseBody: String): String? = runCatching {
    Gson().fromJson(responseBody, ConflictResponse::class.java).field
        ?.takeIf { it == "email" || it == "username" }
}.getOrNull()
