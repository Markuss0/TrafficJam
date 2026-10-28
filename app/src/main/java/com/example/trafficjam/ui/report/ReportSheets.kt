package com.example.trafficjam.ui.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.trafficjam.model.report.TrafficReport
import com.example.trafficjam.model.report.TrafficReportType
import com.example.trafficjam.ui.components.formatDistance
import com.example.trafficjam.ui.jam.minutesSince
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.ByteArrayOutputStream
import java.io.File

private const val MAX_TEXT_LENGTH = 140
private const val MAX_PHOTO_EDGE = 1280

/** Big type tiles, optional photo and short text. `onSend` throws when the report was not created. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateReportSheet(
    placeNote: String,
    onSend: suspend (TrafficReportType, String?, ByteArray?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by rememberSaveable { mutableStateOf<TrafficReportType?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    val preview = remember(photo) { photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    var preparingPhoto by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    fun usePhoto(uri: Uri) {
        scope.launch {
            preparingPhoto = true
            error = null
            photo = runCatching { prepareReportPhoto(context, uri) }
                .onFailure { error = "Das Foto konnte nicht verwendet werden." }
                .getOrNull() ?: photo
            preparingPhoto = false
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = cameraUri
        if (taken && uri != null) usePhoto(uri)
    }
    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) usePhoto(uri)
    }

    ModalBottomSheet(
        onDismissRequest = { if (!sending) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.panel
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Text("Was möchtest du melden?", style = MaterialTheme.typography.titleMedium)
            Text(
                placeNote,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
            TrafficReportType.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                    row.forEach { option ->
                        TypeTile(option, selected = type == option, Modifier.weight(1f)) { type = option }
                    }
                }
            }

            Text("Foto (optional)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 18.dp))
            if (preview != null) {
                Box(Modifier.padding(top = 8.dp)) {
                    Image(
                        preview.asImageBitmap(),
                        contentDescription = "Foto der Meldung",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(14.dp))
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White,
                        onClick = { photo = null },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    ) { Text("✕", modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val uri = createPhotoUri(context)
                            cameraUri = uri
                            cameraLauncher.launch(uri)
                        },
                        enabled = !preparingPhoto,
                        modifier = Modifier.weight(1f)
                    ) { Text("📷 Aufnehmen") }
                    OutlinedButton(
                        onClick = {
                            pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !preparingPhoto,
                        modifier = Modifier.weight(1f)
                    ) { Text("🖼 Galerie") }
                }
                if (preparingPhoto) {
                    CircularProgressIndicator(Modifier.padding(top = 8.dp).size(24.dp).align(Alignment.CenterHorizontally))
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(MAX_TEXT_LENGTH) },
                label = { Text("Kurze Info (optional)") },
                supportingText = { Text("${text.length}/$MAX_TEXT_LENGTH") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
            )
            error?.let { Text(it, color = colors.danger, style = MaterialTheme.typography.bodySmall) }
            val selected = type
            Button(
                onClick = {
                    if (selected == null) return@Button
                    sending = true
                    error = null
                    scope.launch {
                        try {
                            onSend(selected, text.trim().ifBlank { null }, photo)
                            onDismiss()
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            error = reportErrorMessage(failure)
                        } finally {
                            sending = false
                        }
                    }
                },
                enabled = selected != null && !sending && !preparingPhoto,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = selected?.color ?: colors.accent),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)
            ) {
                Text(if (sending) "Wird gesendet …" else selected?.let { "${it.label} melden" } ?: "Typ auswählen")
            }
        }
    }
}

/** Shown while the driver moves the map under the fixed pin to choose the report's place. */
@Composable
fun ReportPlacementPanel(
    distanceMeters: Double?,
    allowed: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TrafficJamTheme.colors
    Surface(shape = RoundedCornerShape(20.dp), color = colors.panel, shadowElevation = 6.dp, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Wo ist es?", style = MaterialTheme.typography.titleMedium)
            Text(
                "Karte verschieben, bis die Nadel an der richtigen Stelle ist (höchstens 2 km von dir).",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                when {
                    !allowed -> "Zu weit weg – bitte näher an deine Position."
                    distanceMeters == null || distanceMeters < 50 -> "📍 An deiner Position"
                    else -> "📍 ca. ${formatDistance(distanceMeters.toInt())} von dir"
                },
                color = if (allowed) MaterialTheme.colorScheme.onSurface else colors.danger,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(50.dp)) { Text("Abbrechen") }
                Button(
                    onClick = onConfirm,
                    enabled = allowed,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) { Text("Hier melden") }
            }
        }
    }
}

@Composable
private fun TypeTile(type: TrafficReportType, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = TrafficJamTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) type.color else type.color.copy(alpha = 0.12f),
        contentColor = if (selected) Color.White else colors.text,
        border = BorderStroke(2.dp, if (selected) type.color else Color.Transparent),
        onClick = onClick,
        modifier = modifier.height(92.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(6.dp)
        ) {
            Text(type.emoji, fontSize = 30.sp)
            Text(type.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/**
 * Details of a report. Voting needs the car to stand still (or a passenger), like typing in chats.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportDetailSheet(
    report: TrafficReport,
    canInteract: Boolean,
    onLoadPhoto: (suspend (String) -> ByteArray)?,
    onVote: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onReportAbuse: () -> Unit,
    onPassenger: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    val type = report.reportType
    var photo by remember(report.id) { mutableStateOf<Bitmap?>(null) }
    var photoFailed by remember(report.id) { mutableStateOf(false) }
    LaunchedEffect(report.id, report.hasPhoto) {
        if (!report.hasPhoto || onLoadPhoto == null || photo != null) return@LaunchedEffect
        try {
            val bytes = onLoadPhoto(report.id)
            photo = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            photoFailed = true
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.panel) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(type.color)
                ) { Text(type.emoji, fontSize = 26.sp) }
                Column(Modifier.padding(start = 12.dp)) {
                    Text(type.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(
                            "vor ${minutesSince(report.createdAt)} Min.",
                            report.distanceMeters?.let { "ca. ${formatDistance(it.coerceAtLeast(100))}" },
                            if (report.mine) "von dir" else "von ${report.reporterUsername}",
                            "Gegenrichtung".takeIf { !report.sameDirection }
                        ).joinToString(" · "),
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            report.text?.let {
                Text("„$it“", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 14.dp))
            }
            if (report.hasPhoto) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.panel2)
                ) {
                    val bitmap = photo
                    when {
                        bitmap != null -> Image(
                            bitmap.asImageBitmap(),
                            contentDescription = "Foto der Meldung",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                        photoFailed -> Text("Foto konnte nicht geladen werden.", color = colors.muted)
                        else -> CircularProgressIndicator(Modifier.size(28.dp))
                    }
                }
            }
            Text(
                "👍 ${report.confirmations} noch da · 👋 ${report.goneVotes} weg",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 14.dp)
            )

            when {
                report.mine -> OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, colors.danger),
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(50.dp)
                ) { Text("Meldung löschen", color = colors.danger) }
                canInteract -> Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 14.dp)
                ) {
                    VoteButton("👍 Noch da", report.myVote == "still_there", colors.online, Modifier.weight(1f)) {
                        onVote(true)
                    }
                    VoteButton("👋 Weg", report.myVote == "gone", colors.muted, Modifier.weight(1f)) { onVote(false) }
                }
                else -> Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.warning.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Du fährst gerade. Bestätigen geht nur im Stillstand.", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onPassenger) { Text("Ich bin Beifahrer", color = colors.warning) }
                    }
                }
            }
            if (!report.mine) {
                TextButton(onClick = onReportAbuse, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Meldung als Missbrauch melden", color = colors.muted)
                }
            }
        }
    }
}

@Composable
private fun VoteButton(label: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) color else color.copy(alpha = 0.12f),
        contentColor = if (selected) Color.White else TrafficJamTheme.colors.text,
        onClick = onClick,
        modifier = modifier.height(56.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
    }
}

fun reportErrorMessage(error: Exception): String = when ((error as? HttpException)?.code()) {
    409 -> "Dein Standort ist noch nicht bekannt. Warte kurz, bis er übertragen wurde."
    429 -> "Du hast gerade viele Meldungen gesendet. Bitte versuche es später wieder."
    else -> "Meldung konnte nicht gesendet werden."
}

private fun createPhotoUri(context: Context): Uri {
    val directory = File(context.cacheDir, "report-photos").apply { mkdirs() }
    val file = File(directory, "photo.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.reportphotos", file)
}

/**
 * Scales the photo to at most 1280 px, applies the camera rotation and re-encodes it as JPEG,
 * which also drops all metadata such as the GPS position.
 */
private suspend fun prepareReportPhoto(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Selected file is not an image" }
    var sampleSize = 1
    while (bounds.outWidth / (sampleSize * 2) >= MAX_PHOTO_EDGE || bounds.outHeight / (sampleSize * 2) >= MAX_PHOTO_EDGE) {
        sampleSize *= 2
    }
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
    } ?: error("Selected image cannot be decoded")
    val rotation = context.contentResolver.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    val scale = minOf(1f, MAX_PHOTO_EDGE.toFloat() / maxOf(decoded.width, decoded.height))
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postRotate(rotation)
    }
    val result = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    ByteArrayOutputStream().use { output ->
        check(result.compress(Bitmap.CompressFormat.JPEG, 82, output))
        output.toByteArray()
    }.also {
        if (result !== decoded) result.recycle()
        decoded.recycle()
        require(it.size <= 2 * 1024 * 1024) { "Compressed photo is too large" }
    }
}
