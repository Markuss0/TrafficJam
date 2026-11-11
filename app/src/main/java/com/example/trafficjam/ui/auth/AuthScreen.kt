package com.example.trafficjam.ui.auth

import androidx.compose.material3.Checkbox
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import com.example.trafficjam.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import android.content.res.Resources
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
    var ageConfirmed by rememberSaveable { mutableStateOf(false) }
    var vehicleType by rememberSaveable { mutableStateOf(com.example.trafficjam.ui.components.VehicleType.CAR) }
    var isLoading by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    var showPasswordReset by rememberSaveable { mutableStateOf(false) }
    var passwordWasReset by rememberSaveable { mutableStateOf(false) }

    if (showPasswordReset) {
        PasswordResetScreen(
            authRepository = authRepository,
            initialEmail = email,
            onDone = {
                showPasswordReset = false
                passwordWasReset = true
                password = ""
            },
            onBack = { showPasswordReset = false },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Traffic Jam", style = MaterialTheme.typography.displaySmall)
        Text(
            text = stringResource(if (mode == AuthMode.LOGIN) R.string.auth_login else R.string.auth_create_account),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp)
        )

        (if (passwordWasReset) stringResource(R.string.auth_reset_done) else noticeMessage)?.let { message ->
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
                            errorMessage = error.toUserMessage(AuthMode.REGISTER, resources)
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text(stringResource(R.string.auth_quick_start), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                stringResource(R.string.auth_quick_hint),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
            )
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it; errorMessage = null },
            label = { Text(stringResource(R.string.auth_email)) },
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
                label = { Text(stringResource(R.string.auth_username)) },
                supportingText = { Text(stringResource(R.string.auth_username_hint)) },
                singleLine = true,
                colors = credentialFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMessage = null },
            label = { Text(stringResource(R.string.auth_password)) },
            supportingText = if (mode == AuthMode.REGISTER) {
                { Text(stringResource(R.string.auth_password_hint)) }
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
                    Text(stringResource(if (passwordVisible) R.string.auth_hide else R.string.auth_show))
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

        if (mode == AuthMode.REGISTER) {
            Text(
                stringResource(R.string.vehicle_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)
            )
            com.example.trafficjam.ui.components.VehicleTypePicker(vehicleType, onSelect = { vehicleType = it })
        }

        if (mode == AuthMode.REGISTER) {
            // Minimum age 16 (privacy policy); required for new accounts, checked by the server too.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .toggleable(value = ageConfirmed, role = Role.Checkbox, onValueChange = { ageConfirmed = it })
            ) {
                Checkbox(checked = ageConfirmed, onCheckedChange = null)
                Text(stringResource(R.string.auth_age_confirm), modifier = Modifier.padding(start = 8.dp))
            }
        }

        errorMessage?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 12.dp)
            )
        }

        Button(
            onClick = {
                val validationError = validate(mode, email, username, password, ageConfirmed)?.let(resources::getString)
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
                                RegisterRequest(email.trim(), username.trim(), password, ageConfirmed = true, vehicleType = vehicleType.apiValue)
                            )
                        }
                    } catch (error: Exception) {
                        errorMessage = error.toUserMessage(mode, resources)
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
                    Text(stringResource(if (mode == AuthMode.LOGIN) R.string.auth_logging_in else R.string.auth_creating))
                }
            } else {
                Text(stringResource(if (mode == AuthMode.LOGIN) R.string.auth_login else R.string.auth_register))
            }
        }

        if (mode == AuthMode.LOGIN) {
            TextButton(
                enabled = !isLoading,
                onClick = { showPasswordReset = true },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.auth_forgot_password)) }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(if (mode == AuthMode.LOGIN) R.string.auth_no_account else R.string.auth_have_account))
            TextButton(
                enabled = !isLoading,
                onClick = {
                    mode = if (mode == AuthMode.LOGIN) AuthMode.REGISTER else AuthMode.LOGIN
                    password = ""
                    errorMessage = null
                }
            ) {
                Text(stringResource(if (mode == AuthMode.LOGIN) R.string.auth_register else R.string.auth_login))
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
                    password = id,
                    // Test phase only (debug builds): throwaway accounts of the testers.
                    ageConfirmed = true
                )
            )
            return
        } catch (error: HttpException) {
            if (error.code() != 409 || attempt == 2) throw error
        }
    }
}

/** The text resource of the first input problem, or null. */
private fun validate(mode: AuthMode, email: String, username: String, password: String, ageConfirmed: Boolean): Int? {
    if (email.isBlank() || !email.contains('@')) return R.string.auth_error_email_invalid
    if (mode == AuthMode.REGISTER && username.trim().length !in 3..30) return R.string.auth_error_username_length
    if (password.isBlank()) return R.string.auth_error_password_empty
    if (mode == AuthMode.REGISTER && password.length !in 8..128) return R.string.auth_error_password_length
    if (mode == AuthMode.REGISTER && !ageConfirmed) return R.string.auth_error_age
    return null
}

@Composable
private fun credentialFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = CredentialTextColor,
    unfocusedTextColor = CredentialTextColor,
    disabledTextColor = CredentialTextColor
)

private fun Exception.toUserMessage(mode: AuthMode, resources: Resources): String = when {
    this is java.net.SocketTimeoutException -> resources.getString(R.string.auth_error_timeout)
    this is IOException -> resources.getString(R.string.auth_error_offline)
    this is HttpException && code() == 401 -> resources.getString(R.string.auth_error_wrong_credentials)
    this is HttpException && code() == 403 -> resources.getString(R.string.auth_error_banned)
    this is HttpException && code() == 409 && mode == AuthMode.REGISTER -> resources.getString(
        when (conflictField()) {
            "email" -> R.string.auth_error_email_taken
            "username" -> R.string.auth_error_username_taken
            else -> R.string.auth_error_taken
        }
    )
    this is HttpException && code() == 429 -> retryAfterMessage(resources)
    this is HttpException && code() >= 500 -> resources.getString(R.string.auth_error_server)
    this is HttpException && code() in 400..499 -> resources.getString(R.string.auth_error_rejected)
    else -> resources.getString(R.string.auth_error_unknown)
}

private data class ConflictResponse(val field: String?)

private fun HttpException.conflictField(): String? =
    parseConflictField(response()?.errorBody()?.string().orEmpty())

private fun HttpException.retryAfterMessage(resources: Resources): String {
    val seconds = response()?.headers()?.get("Retry-After")?.toLongOrNull()
        ?: return resources.getString(R.string.auth_error_too_many)
    val minutes = maxOf(1, (seconds + 59) / 60).toInt()
    return resources.getQuantityString(R.plurals.auth_error_wait_minutes, minutes, minutes)
}

internal fun parseConflictField(responseBody: String): String? = runCatching {
    Gson().fromJson(responseBody, ConflictResponse::class.java).field
        ?.takeIf { it == "email" || it == "username" }
}.getOrNull()
