package com.aghielaan22.label

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AlbumScreen(album: Album, onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    var tracks by remember(album.id) { mutableStateOf<List<Song>?>(null) }
    var error by remember(album.id) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 260 }
    }

    LaunchedEffect(album.id) {
        try {
            tracks = withContext(Dispatchers.IO) { MusicRepository.getAlbumTracks(album.id) }
                .map { it.copy(thumbnailUrl = it.thumbnailUrl ?: album.thumbnailUrl) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyMessage(e)
        }
    }

    val loadedTracks = tracks
    val loadError = error
    val bg = MaterialTheme.colorScheme.background

    Box(modifier = Modifier.fillMaxSize().background(bg)) {
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Full-bleed blurred album hero backdrop with vertical scrim into background
                    if (!album.thumbnailUrl.isNullOrBlank() && !AppSettings.batterySaver) {
                        AsyncImage(
                            model = album.artworkUrl(512),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(390.dp)
                                .blur(36.dp)
                                .graphicsLayer { alpha = 0.48f }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(390.dp)
                            .background(
                                Brush.verticalGradient(
                                    0f to bg.copy(alpha = 0.20f),
                                    0.58f to bg.copy(alpha = 0.78f),
                                    1f to bg
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp, start = 20.dp, end = 20.dp, bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Artwork(
                            url = album.artworkUrl(600),
                            fallbackUrl = album.thumbnailUrl,
                            fallbackKey = album.id,
                            fallbackTitle = album.title,
                            fallbackArtist = album.artist,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .size(228.dp)
                                .shadow(
                                    elevation = 22.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = Color.Black.copy(alpha = 0.55f),
                                    spotColor = Color.Black.copy(alpha = 0.6f)
                                )
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = album.title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp
                            ),
                            textAlign = TextAlign.Center
                        )
                        if (album.artist.isNotBlank()) {
                            Text(
                                text = album.artist,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable {
                                        Navigator.open(
                                            DetailPage.ArtistPage(
                                                Artist(name = primaryArtistName(album.artist))
                                            )
                                        )
                                    }
                            )
                        }
                    }
                }
            }

            when {
                loadError != null -> item {
                    Text(
                        text = loadError,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }

                loadedTracks == null -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                else -> {
                    item { PlayButtons(loadedTracks) }
                    itemsIndexed(loadedTracks, key = { _, s -> s.id }) { index, song ->
                        NumberedSongRow(
                            index = index + 1,
                            song = song,
                            isCurrent = PlayerController.currentSong?.id == song.id,
                            isPlaying = PlayerController.isPlaying,
                            onClick = { PlayerController.playQueue(loadedTracks, index) }
                        )
                    }
                }
            }
        }

        StickyHeroTopBar(title = album.title, visible = scrolled, onBack = onBack)
    }
}

@Composable
fun ArtistScreen(artist: Artist, onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    var details by remember(artist.name) { mutableStateOf<ArtistDetails?>(null) }
    var error by remember(artist.name) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220 }
    }

    LaunchedEffect(artist.name) {
        try {
            details = withContext(Dispatchers.IO) { MusicRepository.getArtistDetails(artist.name) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = friendlyMessage(e)
        }
    }

    val loaded = details
    val loadError = error
    val bg = MaterialTheme.colorScheme.background
    val heroArt = loaded?.songs?.firstOrNull()?.thumbnailUrl ?: loaded?.albums?.firstOrNull()?.thumbnailUrl

    Box(modifier = Modifier.fillMaxSize().background(bg)) {
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (!heroArt.isNullOrBlank() && !AppSettings.batterySaver) {
                        AsyncImage(
                            model = heroArt,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                                .blur(32.dp)
                                .graphicsLayer { alpha = 0.42f }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .background(
                                Brush.verticalGradient(
                                    0f to bg.copy(alpha = 0.18f),
                                    0.65f to bg.copy(alpha = 0.80f),
                                    1f to bg
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp, start = 20.dp, end = 20.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ArtistAvatar(artist, 132.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.5).sp
                            ),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Artist",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            when {
                loadError != null -> item {
                    Text(
                        text = loadError,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }

                loaded == null -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                loaded.songs.isEmpty() && loaded.albums.isEmpty() -> item {
                    Text(
                        text = "Nothing found for this artist.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }

                else -> {
                    if (loaded.songs.isNotEmpty()) {
                        val songs = loaded.songs.take(15)
                        item { PlayButtons(songs) }
                        item { SectionHeader("Top songs") }
                        itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                            NumberedSongRow(
                                index = index + 1,
                                song = song,
                                isCurrent = PlayerController.currentSong?.id == song.id,
                                isPlaying = PlayerController.isPlaying,
                                onClick = { PlayerController.playQueue(songs, index) }
                            )
                        }
                    }
                    if (loaded.albums.isNotEmpty()) {
                        item { SectionHeader("Albums") }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(loaded.albums, key = { it.id }) { album ->
                                    AlbumCard(album)
                                }
                            }
                        }
                    }
                }
            }
        }

        StickyHeroTopBar(title = artist.name, visible = scrolled, onBack = onBack)
    }
}

@Composable
private fun StickyHeroTopBar(title: String, visible: Boolean, onBack: () -> Unit) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(220),
        label = "stickyTopBar"
    )
    val bg = MaterialTheme.colorScheme.background
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg.copy(alpha = 0.88f * alpha))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (visible) Color.Transparent else bg.copy(alpha = 0.42f))
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .graphicsLayer { this.alpha = alpha }
        )
    }
}

@Composable
private fun NumberedSongRow(
    index: Int,
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .padding(start = 14.dp)
                .width(26.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isCurrent) {
                EqualizerIndicator(playing = isPlaying && !AppSettings.batterySaver)
            } else {
                Text(
                    text = index.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            SongRow(song, onClick = onClick)
        }
    }
}

@Composable
private fun EqualizerIndicator(playing: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val pulse = if (playing) {
        val transition = rememberInfiniteTransition(label = "eq")
        val value by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eqBar"
        )
        value
    } else {
        0.55f
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(14.dp)
    ) {
        val heights = listOf(0.55f + (1f - pulse) * 0.4f, pulse, 0.45f + pulse * 0.45f)
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((14f * frac.coerceIn(0.28f, 1f)).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(accent)
            )
        }
    }
}