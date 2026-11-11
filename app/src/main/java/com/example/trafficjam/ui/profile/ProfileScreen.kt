package com.example.trafficjam.ui.profile

import com.example.trafficjam.service.location.JamAheadMonitor
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.auth.UpdateProfileRequest
import com.example.trafficjam.model.auth.UserProfile
import com.example.trafficjam.model.auth.displayName
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.ui.components.Avatar
import com.example.trafficjam.ui.components.PanelCard
import com.example.trafficjam.ui.privacy.PrivacySection
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private val PLATE_DISTRICT_PATTERN = Regex("^[A-ZÄÖÜ]{0,3}$")
internal const val NICKNAME_MAX_LENGTH = 20

/** Same cleaning as the server: no control characters, single spaces, trimmed. */
internal fun cleanNickname(value: String): String =
    value.replace(Regex("[\\p{Cc}\\p{Cf}]"), "").replace(Regex("\\s+"), " ").trim()

@Composable
fun ProfileScreen(
    profile: UserProfile,
    authRepository: AuthRepository,
    onProfileUpdated: (UserProfile) -> Unit,
    onLogout: () -> Unit,
    onAccountDeleted: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAdmin: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues()
) {
    val colors = TrafficJamTheme.colors
    var isSaving by rememberSaveable { mutableStateOf(false) }
    var isImageLoading by rememberSaveable { mutableStateOf(true) }
    var profileImage by remember { mutableStateOf<Bitmap?>(null) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var nickname by rememberSaveable(profile.nickname) { mutableStateOf(profile.nickname.orEmpty()) }
    var car by rememberSaveable(profile.car) { mutableStateOf(profile.car.orEmpty()) }
    var plateDistrict by rememberSaveable(profile.plateDistrict) { mutableStateOf(profile.plateDistrict.orEmpty()) }
    var statusText by rememberSaveable(profile.statusText) { mutableStateOf(profile.statusText.orEmpty()) }
    val passengerMode by DrivingModeController.passengerMode.collectAsState()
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
                    errorMessage = context.getString(R.string.profile_image_save_failed)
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
            errorMessage = context.getString(R.string.profile_image_load_failed)
        } finally {
            isImageLoading = false
        }
    }

    fun save(request: UpdateProfileRequest, failure: String) {
        scope.launch {
            isSaving = true
            errorMessage = null
            try {
                onProfileUpdated(authRepository.updateProfile(request).user)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                errorMessage = failure
            } finally {
                isSaving = false
            }
        }
    }

    val cleanNickname = cleanNickname(nickname)
    val nicknameInvalid = cleanNickname.length == 1
    val detailsChanged = cleanNickname != profile.nickname.orEmpty() ||
        car.trim() != profile.car.orEmpty() ||
        plateDistrict != profile.plateDistrict.orEmpty() ||
        statusText.trim() != profile.statusText.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(contentPadding)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineMedium)

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            ) {
                when {
                    isImageLoading -> Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(32.dp))
                    }
                    profileImage != null -> Image(
                        bitmap = profileImage!!.asImageBitmap(),
                        contentDescription = stringResource(R.string.profile_image_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp).clip(CircleShape)
                    )
                    else -> Avatar(profile.id, profile.displayName, size = 96.dp, online = profile.visibilityEnabled)
                }
                Text(profile.displayName, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 10.dp))
                if (profile.displayName != profile.username) {
                    Text(stringResource(R.string.profile_username, profile.username), color = colors.muted, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    listOfNotNull(profile.car, profile.plateDistrict?.let { stringResource(R.string.profile_district, it) })
                        .joinToString(" · ")
                        .ifEmpty { profile.email },
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
                    TextButton(enabled = !isImageLoading, onClick = { imagePicker.launch("image/*") }) {
                        Text(stringResource(if (profileImage == null) R.string.profile_choose_image else R.string.profile_change_image))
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
                                        errorMessage = context.getString(R.string.profile_image_delete_failed)
                                    } finally {
                                        isImageLoading = false
                                    }
                                }
                            }
                        ) { Text(stringResource(R.string.profile_remove), color = colors.muted) }
                    }
                }
            }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.vehicle_title), style = MaterialTheme.typography.titleMedium)
                com.example.trafficjam.ui.components.VehicleTypePicker(
                    selected = com.example.trafficjam.ui.components.VehicleType.from(profile.vehicleType),
                    onSelect = { type ->
                        save(UpdateProfileRequest(vehicleType = type.apiValue), context.getString(R.string.vehicle_save_failed))
                    },
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
                )
                Text(stringResource(R.string.profile_my_car), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.profile_optional_hint),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it.take(NICKNAME_MAX_LENGTH) },
                    label = { Text(stringResource(R.string.profile_nickname)) },
                    placeholder = { Text(stringResource(R.string.profile_nickname_placeholder, profile.username)) },
                    supportingText = {
                        Text(stringResource(if (nicknameInvalid) R.string.profile_nickname_too_short else R.string.profile_nickname_hint))
                    },
                    isError = nicknameInvalid,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = car,
                    onValueChange = { car = it.take(40) },
                    label = { Text(stringResource(R.string.profile_car)) },
                    placeholder = { Text(stringResource(R.string.profile_car_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = plateDistrict,
                    onValueChange = { value ->
                        val upper = value.uppercase().filter { !it.isWhitespace() }
                        if (PLATE_DISTRICT_PATTERN.matches(upper)) plateDistrict = upper
                    },
                    label = { Text(stringResource(R.string.profile_district_label)) },
                    placeholder = { Text(stringResource(R.string.profile_district_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = statusText,
                    onValueChange = { statusText = it.take(80) },
                    label = { Text(stringResource(R.string.profile_status)) },
                    placeholder = { Text(stringResource(R.string.profile_status_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = detailsChanged && !nicknameInvalid && !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        save(
                            // Empty strings clear the fields on the server.
                            UpdateProfileRequest(
                                nickname = cleanNickname,
                                car = car.trim(),
                                plateDistrict = plateDistrict,
                                statusText = statusText.trim()
                            ),
                            context.getString(R.string.profile_details_failed)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.common_save)) }
            }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 6.dp)) {
                SettingSwitch(
                    title = stringResource(R.string.profile_visible),
                    text = stringResource(R.string.profile_visible_text),
                    checked = profile.visibilityEnabled,
                    enabled = !isSaving,
                    onCheckedChange = {
                        save(UpdateProfileRequest(visibilityEnabled = it), context.getString(R.string.profile_visible_failed))
                    }
                )
                var jamWarningEnabled by remember { mutableStateOf(JamAheadMonitor.isEnabled(context)) }
                SettingSwitch(
                    title = stringResource(R.string.jam_ahead_setting),
                    text = stringResource(R.string.jam_ahead_setting_text),
                    checked = jamWarningEnabled,
                    enabled = true,
                    onCheckedChange = {
                        jamWarningEnabled = it
                        JamAheadMonitor.setEnabled(context, it)
                    }
                )
                SettingSwitch(
                    title = stringResource(R.string.profile_requests),
                    text = stringResource(R.string.profile_requests_text),
                    checked = profile.chatRequestsEnabled,
                    enabled = !isSaving,
                    onCheckedChange = {
                        save(UpdateProfileRequest(chatRequestsEnabled = it), context.getString(R.string.profile_setting_failed))
                    }
                )
            }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.profile_safety), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.profile_safety_text),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.panel2)
                        .padding(4.dp)
                ) {
                    SegmentButton(stringResource(R.string.profile_i_drive), selected = !passengerMode, Modifier.weight(1f)) {
                        DrivingModeController.setPassengerMode(false)
                    }
                    SegmentButton(stringResource(R.string.profile_passenger), selected = passengerMode, Modifier.weight(1f)) {
                        DrivingModeController.setPassengerMode(true)
                    }
                }
            }
        }

        errorMessage?.let { Text(it, color = colors.danger) }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) { OwnBadgesSection(authRepository) }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) { com.example.trafficjam.ui.moderation.OwnRatingSection(authRepository) }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) { RoutesSection(authRepository) }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            DisplaySection()
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            LanguageSection(
                spokenLanguages = profile.spokenLanguages.orEmpty(),
                onSpokenLanguagesChange = { languages ->
                    save(UpdateProfileRequest(spokenLanguages = languages), context.getString(R.string.spoken_save_failed))
                }
            )
        }

        if (profile.isAdmin && onOpenAdmin != null) {
            OutlinedButton(onClick = onOpenAdmin, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_admin))
            }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                BlockedUsersSection(authRepository)
            }
        }

        PanelCard(shadow = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                PrivacySection(authRepository, onAccountDeleted)
            }
        }

        TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.common_logout), color = colors.danger)
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    text: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = TrafficJamTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, color = colors.muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.online, checkedThumbColor = Color.White)
        )
    }
}

@Composable
private fun SegmentButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = TrafficJamTheme.colors
    Surface(
        color = if (selected) colors.panel else Color.Transparent,
        contentColor = if (selected) colors.accent else colors.muted,
        shape = RoundedCornerShape(11.dp),
        shadowElevation = if (selected) 2.dp else 0.dp,
        onClick = onClick,
        modifier = modifier.height(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun OwnBadgesSection(authRepository: AuthRepository) {
    var stats by remember { mutableStateOf<com.example.trafficjam.model.report.DriverStats?>(null) }
    LaunchedEffect(Unit) { runCatching { authRepository.getDriverStats() }.onSuccess { stats = it } }
    Text(stringResource(R.string.badges_title), style = MaterialTheme.typography.titleMedium)
    val current = stats
    if (current == null || current.points == 0) {
        Text(
            stringResource(R.string.badges_none),
            color = TrafficJamTheme.colors.muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp)
        )
    } else {
        com.example.trafficjam.ui.components.DriverBadges(current, Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun BlockedUsersSection(authRepository: AuthRepository) {
    val context = LocalContext.current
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
        Text(stringResource(R.string.profile_blocked_title), style = MaterialTheme.typography.titleMedium)
        val users = blockedUsers
        when {
            users == null && loadFailed -> Text(
                stringResource(R.string.profile_blocked_load_failed),
                style = MaterialTheme.typography.bodySmall
            )
            users == null -> CircularProgressIndicator()
            users.isEmpty() -> Text(stringResource(R.string.profile_blocked_none), style = MaterialTheme.typography.bodySmall)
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
                                    unblockError = context.getString(R.string.profile_unblock_failed, user.username)
                                } finally {
                                    unblockingId = null
                                }
                            }
                        }
                    ) { Text(stringResource(R.string.profile_unblock)) }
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
