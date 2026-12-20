package com.aghielaan22.label

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArtworkThemeSettings() {
    val appearance = LocalAppearance.current
    val context = LocalContext.current
    val browser = LocalUriHandler.current
    var preview by remember { mutableStateOf<String?>(null) }
    var previewWork by remember { mutableStateOf<GalleryPainting?>(null) }
    var imageReady by remember(preview) { mutableStateOf(false) }
    var imageFailed by remember(preview) { mutableStateOf(false) }
    var galleryOpen by remember { mutableStateOf(false) }
    var artist by remember { mutableStateOf(MuseumGallery.artists.first()) }
    var paintings by remember(artist) { mutableStateOf<List<GalleryPainting>>(emptyList()) }
    var loading by remember(artist) { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    fun select(url: String?) {
        val old = appearance.themeArtwork
        appearance.updateThemeArtwork(url)
        if (old != url && old?.startsWith("content://") == true &&
            old != AppSettings.appearance.themeArtwork && old != AppSettings.appearance.themeArtwork) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                select(uri.toString())
            }.onFailure { message = "Couldn't keep access to this image. Choose another file." }
        }
    }

    LaunchedEffect(galleryOpen, artist, retry) {
        if (!galleryOpen) return@LaunchedEffect
        loading = true
        message = null
        try {
            paintings = MuseumGallery.cached(context, artist)
            val fresh = MuseumGallery.paintings(context, artist)
            if (fresh.isNotEmpty()) paintings = fresh
            if (paintings.isEmpty() && MuseumGallery.featured(artist).isEmpty()) {
                message = "No open-access backdrops available. Browse the museum collection below."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = "Couldn't load the museum gallery."
        } finally {
            loading = false
        }
    }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Artwork backdrop", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { galleryOpen = !galleryOpen }) {
                Text(if (galleryOpen) "Close gallery" else "Museum gallery")
            }
            TextButton(onClick = { picker.launch(arrayOf("image/*")) }) { Text("Choose image") }
            if (appearance.themeArtwork != null) TextButton(onClick = { select(null) }) { Text("Clear", maxLines = 1, softWrap = false) }
        }
        if (galleryOpen) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MuseumGallery.artists) { name ->
                    FilterChip(selected = artist == name, onClick = { artist = name }, label = { Text(name) })
                }
            }
            if (loading && paintings.isEmpty()) Text("Finding open-access artwork…")
            if (paintings.isNotEmpty()) {
                Text("Open-access backdrops", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(paintings, key = { it.page }) { painting ->
                        Column(
                            Modifier.width(158.dp).clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { previewWork = painting; preview = painting.url }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            var broken by remember(painting.url) { mutableStateOf(false) }
                            if (broken) {
                                Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                                    Text("Open museum preview", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                AsyncImage(
                                    model = painting.url, contentDescription = "${painting.title} by ${painting.artist}",
                                    onError = { broken = true },
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(100.dp)
                                )
                            }
                            Text(painting.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(painting.museum, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            val featured = MuseumGallery.featured(artist)
            if (featured.isNotEmpty()) {
                Text("View at the museum", style = MaterialTheme.typography.titleSmall)
                featured.forEach { work ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable {
                                runCatching { browser.openUri(work.page) }
                                    .onFailure { message = "Couldn't open the museum page." }
                            }.padding(12.dp)
                    ) {
                        Text(work.title, style = MaterialTheme.typography.titleSmall)
                        Text(work.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                TextButton(onClick = { runCatching { browser.openUri(MuseumGallery.artistPage(artist)) } }) {
                    Text("Browse museum collection")
                }
            }
            if (message == "Couldn't load the museum gallery.") {
                TextButton(onClick = { retry++ }) { Text("Retry") }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        appearance.themeArtwork?.let { selected ->
            TextButton(onClick = { previewWork = null; preview = selected }) { Text("View full artwork") }
            SwitchRow(
                title = "Fill screen",
                description = "Crop the sides to fill the backdrop.",
                checked = appearance.fillArtworkBackdrop,
                onCheckedChange = appearance::updateFillArtworkBackdrop
            )
            Text("Artwork intensity")
            Slider(value = appearance.themeArtworkStrength, onValueChange = appearance::updateThemeArtworkStrength)
        }
        FilterChip(
            selected = appearance.customThemeHue != null,
            onClick = { appearance.updateCustomThemeHue(if (appearance.customThemeHue == null) 230f else null) },
            label = { Text("Custom accent color") }
        )
        appearance.customThemeHue?.let { hue ->
            Slider(value = hue, valueRange = 0f..359f, onValueChange = { appearance.updateCustomThemeHue(it) })
        }
    }

    preview?.let { art ->
        Dialog(onDismissRequest = { preview = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp)
            ) {
                previewWork?.let { Text(it.title, style = MaterialTheme.typography.titleMedium) }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (imageFailed) Text("This image couldn't load. Try opening the museum page.")
                    AsyncImage(
                        model = artworkModel(art),
                        contentDescription = "Full artwork",
                        contentScale = ContentScale.Fit,
                        onSuccess = { imageReady = true; imageFailed = false },
                        onError = { imageReady = false; imageFailed = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                FlowRow(Modifier.align(Alignment.End)) {
                    previewWork?.let { work ->
                        TextButton(onClick = { runCatching { browser.openUri(work.page) } }) { Text("Open museum") }
                    }
                    TextButton(onClick = { preview = null }) { Text("Close") }
                    TextButton(enabled = imageReady, onClick = { select(art); preview = null }) { Text("Set as backdrop") }
                }
            }
        }
    }
}

private fun artworkModel(art: String): Any = if (art.startsWith("content://")) Uri.parse(art) else art

@Composable
internal fun ThemePaintingBackdrop() {
    val appearance = LocalAppearance.current
    val painting = appearance.themeArtwork ?: return
    val strength = appearance.themeArtworkStrength
    if (strength == 0f) return
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = artworkModel(painting), contentDescription = null, alpha = strength * 0.45f,
            contentScale = if (appearance.fillArtworkBackdrop) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.22f)))
    }
}
