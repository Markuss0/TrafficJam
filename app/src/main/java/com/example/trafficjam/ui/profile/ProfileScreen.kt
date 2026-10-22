package com.example.trafficjam.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.trafficjam.model.auth.UpdateProfileRequest
import com.example.trafficjam.model.auth.UserProfile
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.model.chat.ChatUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun ProfileScreen(
    profile: UserProfile,
    authRepository: AuthRepository,
    onProfileUpdated: (UserProfile) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isSaving by rememberSaveable { mutableStateOf(false) }
    var isImageLoading by rememberSaveable { mutableStateOf(true) }
    var profileImage by remember { mutableStateOf<Bitmap?>(null) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                isImageLoading = true
                errorMessage = null
                try {
                    val imageBytes = prepareProfileImage(context, uri)
                    authRepository.updateProfileImage(imageBytes)
                    profileImage = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                } catch (_: Exception) {
                    errorMessage = "Das Profilbild konnte nicht gespeichert werden."
                } finally {
                    isImageLoading = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            profileImage = authRepository.getProfileImage()?.let {
                BitmapFactory.decodeByteArray(it, 0, it.size)
            }
        } catch (_: Exception) {
            errorMessage = "Das Profilbild konnte nicht geladen werden."
        } finally {
            isImageLoading = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("Zurück zur Karte")
        }
        Text("Profil", style = MaterialTheme.typography.headlineMedium)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                isImageLoading -> CircularProgressIndicator(modifier = Modifier.size(48.dp))
                profileImage != null -> Image(
                    bitmap = profileImage!!.asImageBitmap(),
                    contentDescription = "Profilbild",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(120.dp).clip(CircleShape)
                )
                else -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Text(profile.username.take(1).uppercase(), style = MaterialTheme.typography.displaySmall)
                }
            }
            Button(
                enabled = !isImageLoading,
                onClick = { imagePicker.launch("image/*") }
            ) {
                Text(if (profileImage == null) "Profilbild auswählen" else "Profilbild ändern")
            }
            if (profileImage != null) {
                TextButton(
                    enabled = !isImageLoading,
                    onClick = {
                        scope.launch {
                            isImageLoading = true
                            errorMessage = null
                            try {
                                authRepository.deleteProfileImage()
                                profileImage = null
                            } catch (_: Exception) {
                                errorMessage = "Das Profilbild konnte nicht gelöscht werden."
                            } finally {
                                isImageLoading = false
                            }
                        }
                    }
                ) { Text("Profilbild entfernen") }
            }
            Text("Das Bild wird verkleinert; EXIF-Metadaten werden nicht hochgeladen.", style = MaterialTheme.typography.bodySmall)
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Benutzername", style = MaterialTheme.typography.labelMedium)
            Text(profile.username, style = MaterialTheme.typography.bodyLarge)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("E-Mail-Adresse", style = MaterialTheme.typography.labelMedium)
            Text(profile.email, style = MaterialTheme.typography.bodyLarge)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nearby-Radius", style = MaterialTheme.typography.titleMedium)
            Text(
                "In diesem Umkreis werden später aktive Fahrer gesucht.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(250 to "250 m", 500 to "500 m", 1000 to "1 km").forEach { (radius, label) ->
                    FilterChip(
                        selected = profile.nearbyRadiusMeters == radius,
                        enabled = !isSaving,
                        onClick = {
                            if (profile.nearbyRadiusMeters != radius) {
                                scope.launch {
                                    isSaving = true
                                    errorMessage = null
                                    try {
                                        val updated = authRepository.updateProfile(
                                            UpdateProfileRequest(nearbyRadiusMeters = radius)
                                        )
                                        onProfileUpdated(updated.user)
                                    } catch (_: Exception) {
                                        errorMessage = "Der Nearby-Radius konnte nicht gespeichert werden."
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Auf der Karte sichtbar", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Andere aktive Fahrer können deine ungefähre Position sehen.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (isSaving) {
                CircularProgressIndicator()
            } else {
                Switch(
                    checked = profile.visibilityEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            isSaving = true
                            errorMessage = null
                            try {
                                val updated = authRepository.updateProfile(
                                    UpdateProfileRequest(visibilityEnabled = enabled)
                                )
                                onProfileUpdated(updated.user)
                            } catch (_: Exception) {
                                errorMessage = "Die Sichtbarkeit konnte nicht gespeichert werden."
                            } finally {
                                isSaving = false
                            }
                        }
                    }
                )
            }
        }

        errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        BlockedUsersSection(authRepository)
    }
}

@Composable
private fun BlockedUsersSection(authRepository: AuthRepository) {
    val scope = rememberCoroutineScope()
    var blockedUsers by remember { mutableStateOf<List<ChatUser>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var unblockingId by remember { mutableStateOf<String?>(null) }
    var unblockError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            blockedUsers = authRepository.getBlockedUsers()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            loadFailed = true
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Blockierte Nutzer", style = MaterialTheme.typography.titleMedium)
        val users = blockedUsers
        when {
            users == null && loadFailed -> Text(
                "Die Liste konnte nicht geladen werden.",
                style = MaterialTheme.typography.bodySmall
            )
            users == null -> CircularProgressIndicator()
            users.isEmpty() -> Text("Du hast niemanden blockiert.", style = MaterialTheme.typography.bodySmall)
            else -> users.forEach { user ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(user.username)
                    TextButton(
                        enabled = unblockingId == null,
                        onClick = {
                            unblockingId = user.id
                            unblockError = null
                            scope.launch {
                                try {
                                    authRepository.unblockUser(user.id)
                                    blockedUsers = blockedUsers.orEmpty().filterNot { it.id == user.id }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (_: Exception) {
                                    unblockError = "${user.username} konnte nicht entblockt werden."
                                } finally {
                                    unblockingId = null
                                }
                            }
                        }
                    ) { Text("Entblocken") }
                }
            }
        }
        unblockError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

private suspend fun prepareProfileImage(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsStream = context.contentResolver.openInputStream(uri)
        ?: error("Selected image cannot be opened")
    boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Selected file is not an image" }

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 1024 || bounds.outHeight / sampleSize > 1024) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    } ?: error("Selected image cannot be decoded")

    val scale = minOf(1f, 512f / maxOf(decoded.width, decoded.height))
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
    } else decoded
    ByteArrayOutputStream().use { output ->
        check(scaled.compress(Bitmap.CompressFormat.JPEG, 85, output))
        output.toByteArray()
    }.also {
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        require(it.size <= 2 * 1024 * 1024) { "Compressed image is too large" }
    }
}
