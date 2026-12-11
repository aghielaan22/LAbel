package com.aghielaan22.label

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

private data class GalleryPainting(val title: String, val artist: String, val url: String)

private object MuseumGallery {
    val artists = listOf("Vincent van Gogh", "Claude Monet", "Georges Seurat", "Pierre-Auguste Renoir", "Pablo Picasso")
    private val client = OkHttpClient()

    suspend fun paintings(artist: String): List<GalleryPainting> = withContext(Dispatchers.IO) {
        val url = "https://api.artic.edu/api/v1/artworks/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", artist)
            .addQueryParameter("query[term][is_public_domain]", "true")
            .addQueryParameter("fields", "title,artist_title,image_id,is_public_domain,classification_title")
            .addQueryParameter("limit", "50")
            .build()
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful)
            val responseJson = JSONObject(checkNotNull(response.body).string())
            val iiif = responseJson.getJSONObject("config").getString("iiif_url").toHttpUrl()
            check(iiif.isHttps && iiif.host == "www.artic.edu")
            val records = responseJson.getJSONArray("data")
            (0 until records.length()).mapNotNull { index ->
                val item = records.getJSONObject(index)
                val image = item.optString("image_id", "")
                val credited = item.optString("artist_title", "")
                if (!item.optBoolean("is_public_domain") || !image.matches(Regex("[a-f0-9-]{36}")) ||
                    !credited.contains(artist, ignoreCase = true) ||
                    !item.optString("classification_title").contains("painting", ignoreCase = true)
                ) {
                    null
                } else {
                    val imageUrl = iiif.newBuilder().addPathSegments("$image/full/843,/0/default.jpg").build()
                    GalleryPainting(item.getString("title"), credited, imageUrl.toString())
                }
            }.take(20)
        }
    }
}

@Composable
internal fun ArtworkThemeSettings() {
    val context = LocalContext.current
    var galleryOpen by remember { mutableStateOf(false) }
    var artist by remember { mutableStateOf(MuseumGallery.artists.first()) }
    var paintings by remember { mutableStateOf<List<GalleryPainting>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    fun select(url: String?) {
        val old = AppSettings.themeArtwork
        AppSettings.updateThemeArtwork(url)
        if (old != url && old?.startsWith("content://") == true) {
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
        paintings = emptyList()
        loading = true
        message = null
        try {
            paintings = MuseumGallery.paintings(artist)
            if (paintings.isEmpty()) message = "No public-domain paintings found here. Try another artist or your own image."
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
        Row {
            TextButton(onClick = { galleryOpen = !galleryOpen }) {
                Text(if (galleryOpen) "Close gallery" else "Museum gallery")
            }
            TextButton(onClick = { picker.launch(arrayOf("image/*")) }) { Text("Choose image") }
            if (AppSettings.themeArtwork != null) TextButton(onClick = { select(null) }) { Text("Clear") }
        }
        if (galleryOpen) {
            Text("Art Institute of Chicago", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MuseumGallery.artists) { name ->
                    FilterChip(selected = artist == name, onClick = { artist = name }, label = { Text(name) })
                }
            }
            if (loading) Text("Loading paintings…")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(paintings, key = { it.url }) { painting ->
                    TextButton(onClick = { select(painting.url) }, modifier = Modifier.fillParentMaxWidth(0.55f)) {
                        Column {
                            AsyncImage(
                                model = painting.url, contentDescription = "${painting.title} by ${painting.artist}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(100.dp)
                            )
                            Text(painting.title, maxLines = 2)
                        }
                    }
                }
            }
            if (message == "Couldn't load the museum gallery.") {
                TextButton(onClick = { retry++ }) { Text("Retry") }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (AppSettings.themeArtwork != null) {
            Text("Artwork intensity")
            Slider(value = AppSettings.themeArtworkStrength, onValueChange = AppSettings::updateThemeArtworkStrength)
        }
        FilterChip(
            selected = AppSettings.customThemeHue != null,
            onClick = { AppSettings.updateCustomThemeHue(if (AppSettings.customThemeHue == null) 230f else null) },
            label = { Text("Custom accent color") }
        )
        AppSettings.customThemeHue?.let { hue ->
            Slider(value = hue, valueRange = 0f..359f, onValueChange = { AppSettings.updateCustomThemeHue(it) })
        }
    }
}

@Composable
internal fun ThemePaintingBackdrop() {
    val painting = AppSettings.themeArtwork ?: return
    val strength = AppSettings.themeArtworkStrength
    if (strength == 0f) return
    val model = if (painting.startsWith("content://")) Uri.parse(painting) else painting
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = model, contentDescription = null, alpha = strength * 0.45f,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.22f)))
    }
}
