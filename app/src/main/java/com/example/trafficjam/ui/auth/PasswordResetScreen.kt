package com.example.trafficjam.ui.auth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.service.auth.AuthRepository
import kotlinx.coroutines.launch
import retrofit2.HttpException

private const val CODE_LENGTH = 6
private const val MIN_PASSWORD_LENGTH = 8

/** "Passwort vergessen": first the e-mail address, then the code from the mail and a new password. */
@Composable
fun PasswordResetScreen(
    authRepository: AuthRepository,
    initialEmail: String,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var code by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var codeSent by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }

    fun run(rejected: Int, action: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: kotlinx.coroutines.CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = when ((failure as? HttpException)?.code()) {
                    400 -> rejected
                    429 -> R.string.auth_error_too_many
                    else -> R.string.auth_reset_failed
                }
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        Text(stringResource(R.string.auth_reset_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(if (codeSent) R.string.auth_reset_sent else R.string.auth_reset_hint),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
        )
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text(stringResource(R.string.auth_email)) },
            singleLine = true,
            enabled = !codeSent,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        if (codeSent) {
            OutlinedTextField(
                value = code,
                onValueChange = { input -> code = input.filter(Char::isDigit).take(CODE_LENGTH) },
                label = { Text(stringResource(R.string.auth_reset_code)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.auth_reset_new_password)) },
                supportingText = { Text(stringResource(R.string.auth_password_hint)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
        error?.let {
            Text(
                stringResource(it),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Button(
            enabled = !busy && email.isNotBlank() && (!codeSent || (code.length == CODE_LENGTH && password.length >= MIN_PASSWORD_LENGTH)),
            onClick = {
                if (!codeSent) {
                    run(R.string.auth_error_email_invalid) {
                        authRepository.requestPasswordReset(email.trim())
                        codeSent = true
                    }
                } else {
                    run(R.string.auth_reset_invalid) {
                        authRepository.confirmPasswordReset(email.trim(), code, password)
                        onDone()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(52.dp)
        ) { Text(stringResource(if (codeSent) R.string.auth_reset_save else R.string.auth_reset_send)) }
        if (codeSent) {
            TextButton(
                enabled = !busy,
                onClick = { run(R.string.auth_error_email_invalid) { authRepository.requestPasswordReset(email.trim()) } },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.auth_reset_again)) }
        }
        TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.auth_reset_back))
        }
    }
}
