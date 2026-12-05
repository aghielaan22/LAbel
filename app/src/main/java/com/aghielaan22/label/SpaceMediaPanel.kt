package com.aghielaan22.label

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

@Composable
internal fun ActiveSpaceMedia() {
    val client = rememberPrivateSpaceClient() ?: return
    var account by remember(client) { mutableStateOf<String?>(null) }
    LaunchedEffect(client) {
        account = try {
            client.savedKey()
        } catch (_: IOException) {
            null
        }
    }
    account?.let { SpaceMediaPanel(client, it) }
}

@Composable
internal fun SpaceMediaPanel(client: PrivateSpaceClient, account: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playback = rememberSpaceVoicePlayback()
    var media by remember { mutableStateOf<SpaceMedia?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<SpaceMediaItem?>(null) }
    var pendingDownload by remember { mutableStateOf<SpaceMediaItem?>(null) }

    suspend fun runAction(action: suspend () -> Unit) {
        busy = true
        error = null
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.localizedMessage ?: "Couldn't open your shared media."
        } finally {
            busy = false
        }
    }

    fun launchAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch { runAction(action) }
    }

    val lyricsSave = SpaceMediaUpdates.lyricsSave
    LaunchedEffect(client, account, lyricsSave) {
        snapshotFlow { !busy }.first { it }
        runAction { media = client.media(account) }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) launchAction {
            val bytes = withContext(Dispatchers.IO) { prepareSpacePhoto(context.contentResolver, uri) }
            media = client.uploadMedia(account, "photo", "", bytes)
        }
    }
    val saveDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { uri ->
        val item = pendingDownload
        pendingDownload = null
        if (uri != null && item != null) launchAction {
            val bytes = client.readMedia(account, item.id)
            withContext(Dispatchers.IO) {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: throw IOException("Couldn't open the download location.")
                output.use { it.write(bytes) }
            }
            StudioController.showNotice("Recording saved.")
        }
    }

    val items = media
    SettingsGroup("Photo wall") {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TextButton(enabled = !busy, onClick = {
                launchAction { media = client.media(account) }
            }) { Text(if (busy) "Working…" else "Refresh shared media") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (items != null) {
                val photos = items.photos
                Text("${photos.size}/5 photos", style = MaterialTheme.typography.labelMedium)
                photos.firstOrNull { it.id == items.cover }?.let { cover ->
                    SpacePhoto(client, account, cover, "Cover photo",
                        Modifier.fillMaxWidth().height(170.dp).clickable { SpaceGallery.open(client, account, photos, cover.id) })
                }
                photos.forEachIndexed { index, photo ->
                    androidx.compose.runtime.key(photo.id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SpacePhoto(client, account, photo, "Photo ${index + 1}",
                                Modifier.size(58.dp).clickable { SpaceGallery.open(client, account, photos, photo.id) })
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(if (photo.id == items.cover) "Photo ${index + 1} · Cover" else "Photo ${index + 1}")
                                TextButton(enabled = !busy && photo.id != items.cover, onClick = {
                                    launchAction {
                                        media = client.arrangePhotos(account, photos.map { it.id }, photo.id)
                                    }
                                }) { Text("Set cover") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(enabled = !busy && index > 0, onClick = {
                                val order = photos.map { it.id }.toMutableList()
                                order.add(index - 1, order.removeAt(index))
                                launchAction { media = client.arrangePhotos(account, order, items.cover) }
                            }) { Text("Move up") }
                            TextButton(enabled = !busy && index < photos.lastIndex, onClick = {
                                val order = photos.map { it.id }.toMutableList()
                                order.add(index + 1, order.removeAt(index))
                                launchAction { media = client.arrangePhotos(account, order, items.cover) }
                            }) { Text("Move down") }
                            TextButton(enabled = !busy, onClick = { pendingDelete = photo }) { Text("Remove") }
                        }
                    }
                }
                OutlinedButton(enabled = !busy && photos.size < 5, onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Add photo") }
            }
        }
    }

    if (items != null) SettingsGroup("Voice recordings") {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${items.voices.size}/3 recordings", style = MaterialTheme.typography.labelMedium)
            items.voices.forEach { voice ->
                Text(voice.title, style = MaterialTheme.typography.titleSmall)
                Row {
                    TextButton(enabled = playback.playing == voice.id || !busy, onClick = {
                        if (playback.playing == voice.id) playback.stop()
                        else launchAction {
                            playback.play(context, voice.id, client.readMedia(account, voice.id)) {
                                error = "Couldn't play this recording."
                            }
                        }
                    }) { Text(if (playback.playing == voice.id) "Stop" else "Play") }
                    TextButton(enabled = !busy, onClick = {
                        pendingDownload = voice
                        val filename = voice.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "_").take(60)
                        saveDocument.launch("$filename.m4a")
                    }) { Text("Download") }
                    TextButton(enabled = !busy, onClick = { pendingDelete = voice }) { Text("Remove") }
                }
            }
            if (items.voices.size < 3) {
                SpaceVoiceControls(
                    canSave = !busy,
                    title = "Voice recording",
                    onRecord = { playback.stop() }
                ) { title, bytes ->
                    media = client.uploadMedia(account, "voice", title, bytes)
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove shared media?") },
            text = { Text("This removes it from the space for both people.") },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    if (playback.playing == item.id) playback.stop()
                    launchAction { media = client.deleteMedia(account, item.id) }
                }) { Text("Remove") }
            }
        )
    }
}

@Composable
internal fun SpacePhoto(
    client: PrivateSpaceClient,
    account: String,
    item: SpaceMediaItem,
    description: String,
    modifier: Modifier,
    scale: ContentScale = ContentScale.Crop,
    clipped: Boolean = true,
    placeholderColor: Color = MaterialTheme.colorScheme.onSurface
) {
    var photo by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(client, account, item.id) {
        try {
            val bytes = client.readMedia(account, item.id)
            photo = withContext(Dispatchers.IO) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, photoSample(bounds))
            }
            failed = photo == null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val imageModifier = if (clipped) modifier.clip(RoundedCornerShape(8.dp)) else modifier
    Box(imageModifier, contentAlignment = Alignment.Center) {
        photo?.let { Image(it.asImageBitmap(), description, Modifier.matchParentSize(), contentScale = scale) }
            ?: Text(if (failed) "Unavailable" else "…", color = placeholderColor, style = MaterialTheme.typography.labelSmall)
    }
}

private fun photoSample(bounds: BitmapFactory.Options): BitmapFactory.Options {
    val largest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (largest / sample > 1600) sample *= 2
    return BitmapFactory.Options().apply { inSampleSize = sample }
}

private fun prepareSpacePhoto(resolver: ContentResolver, uri: Uri): ByteArray {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val source = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, photoSample(bounds)) }
        ?: throw IOException("Couldn't read that photo.")
    val orientation = runCatching {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull()
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(90f); matrix.postScale(1f, -1f) }
    }
    val photo = if (matrix.isIdentity) source
        else Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    try {
        for (quality in listOf(86, 72, 56, 40)) {
            val output = ByteArrayOutputStream()
            if (photo.compress(Bitmap.CompressFormat.JPEG, quality, output) && output.size() <= SPACE_MEDIA_BYTES) {
                return output.toByteArray()
            }
        }
        throw IOException("This photo is too large. Choose a smaller image.")
    } finally {
        if (photo !== source) photo.recycle()
        source.recycle()
    }
}
