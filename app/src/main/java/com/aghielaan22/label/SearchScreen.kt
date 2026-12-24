package com.aghielaan22.label

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.Color

enum class SearchFilter(val label: String) {
    All("All"),
    Songs("Songs"),
    Artists("Artists"),
    Albums("Albums"),
    Videos("Videos")
}

@Composable
internal fun SearchScreen(state: SearchTabState, modifier: Modifier = Modifier) {
    val query = state.query
    val filter = state.filter
    val result = state.request
    val trimmedQuery = result.query
    var retry by remember(result) { mutableStateOf(0) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(result, retry) {
        if (result.pending.isEmpty()) return@LaunchedEffect
        if (retry == 0) delay(325)
        result.loadPending()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp
            ),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = state::updateQuery,
            placeholder = { Text("Songs, artists, or albums") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { state.updateQuery("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    SearchHistoryRepository.add(query)
                    focusManager.clearFocus()
                }
            ),
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .glassPanel(RoundedCornerShape(28.dp))
        )

        if (query.isNotBlank()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { state.filter = option },
                        label = { Text(option.label) }
                    )
                }
            }
        }

        val loading = if (filter == SearchFilter.All) result.pending.isNotEmpty() else filter in result.pending
        val failures = if (filter == SearchFilter.All) result.failed else result.failed.filterKeys { it == filter }

        if (trimmedQuery.isBlank()) {
            RecentSearches(onPick = state::updateQuery)
        } else {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp).size(24.dp), strokeWidth = 2.dp)
            }
            if (failures.isNotEmpty()) {
                val failure = if (filter == SearchFilter.All && (result.hasResults(filter) || loading)) {
                    "Couldn't load ${failures.keys.joinToString { it.label.lowercase() }}."
                } else failures.values.first()
                Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(failure, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            result.prepareRetry()
                            retry++
                        },
                        enabled = result.pending.isEmpty()
                    ) { Text("Retry") }
                }
            }
            PlayerController.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
            }
            val nothingFound = !loading && failures.isEmpty() && !result.hasResults(filter)
            if (filter != SearchFilter.All || SearchFilter.Songs !in result.pending) SearchResults(
                query = trimmedQuery,
                filter = filter,
                songs = result.songs,
                videos = result.videos,
                albums = result.albums,
                artists = result.artists,
                nothingFound = nothingFound,
                onShowAll = { state.filter = it }
            )
        }
    }
}

@Composable
private fun SearchResults(
    query: String,
    filter: SearchFilter,
    songs: List<Song>,
    videos: List<Song>,
    albums: List<Album>,
    artists: List<Artist>,
    nothingFound: Boolean,
    onShowAll: (SearchFilter) -> Unit
) {
    if (nothingFound) {
        Text(
            text = "No results for \"$query\".",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    fun play(list: List<Song>, index: Int) {
        SearchHistoryRepository.add(query)
        if (AppSettings.autoplay) {
            // Start with just this song, and let autoplay add similar ones
            PlayerController.playQueue(listOf(list[index]), 0)
        } else {
            PlayerController.playDiscoveryQueue(list, index)
        }
    }

    val listState = remember(query, filter) { LazyListState() }
    LazyColumn(state = listState) {
        when (filter) {
            SearchFilter.All -> {
                // If the search exactly matches an artist, that artist is the top result
                val topArtist = artists.firstOrNull()
                    ?.takeIf { it.name.equals(query.trim(), ignoreCase = true) }
                val topSong = songs.firstOrNull() ?: videos.firstOrNull()

                if (topArtist != null && (topSong == null || songs.none { it.title.equals(query, ignoreCase = true) })) {
                    item(key = "top-header") { SectionHeader("Top result") }
                    item(key = "top") { TopArtistCard(topArtist) }
                } else if (topSong != null) {
                    val topIsSong = songs.isNotEmpty()
                    item(key = "top-header") { SectionHeader("Top result") }
                    item(key = "top") {
                        TopSongCard(song = topSong, kind = if (topIsSong) "Song" else "Video") {
                            if (topIsSong) play(songs, 0) else play(videos, 0)
                        }
                    }
                }

                if (songs.isNotEmpty()) {
                    item(key = "songs-header") { SectionHeader("Songs") }
                    itemsIndexed(songs.take(5), key = { _, s -> "song:${s.id}" }) { index, song ->
                        SongRow(song) { play(songs, index) }
                    }
                    if (songs.size > 5) {
                        item(key = "songs-more") {
                            TextButton(
                                onClick = { onShowAll(SearchFilter.Songs) },
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) { Text("Show all songs") }
                        }
                    }
                }

                if (artists.isNotEmpty()) {
                    item(key = "artists-header") { SectionHeader("Artists") }
                    items(artists.take(3), key = { "artist:${it.name}" }) { ArtistRow(it) }
                    if (artists.size > 3) {
                        item(key = "artists-more") {
                            TextButton(
                                onClick = { onShowAll(SearchFilter.Artists) },
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) { Text("Show all artists") }
                        }
                    }
                }

                if (albums.isNotEmpty()) {
                    item(key = "albums-header") { SectionHeader("Albums") }
                    item(key = "albums-row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(albums.take(10), key = { it.id }) { AlbumCard(it) }
                        }
                    }
                }

                if (videos.isNotEmpty()) {
                    item(key = "videos-header") { SectionHeader("Videos") }
                    itemsIndexed(videos.take(4), key = { _, v -> "video:${v.id}" }) { index, video ->
                        SongRow(video, wideArtwork = true) { play(videos, index) }
                    }
                    if (videos.size > 4) {
                        item(key = "videos-more") {
                            TextButton(
                                onClick = { onShowAll(SearchFilter.Videos) },
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) { Text("Show all videos") }
                        }
                    }
                }
            }

            SearchFilter.Songs -> {
                itemsIndexed(songs, key = { _, s -> "song:${s.id}" }) { index, song ->
                    SongRow(song) { play(songs, index) }
                }
            }

            SearchFilter.Artists -> {
                items(artists, key = { "artist:${it.name}" }) { ArtistRow(it) }
            }

            SearchFilter.Albums -> {
                items(albums, key = { "album:${it.id}" }) { AlbumRow(it) }
            }

            SearchFilter.Videos -> {
                itemsIndexed(videos, key = { _, v -> "video:${v.id}" }) { index, video ->
                    SongRow(video, wideArtwork = true) { play(videos, index) }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun TopSongCard(song: Song, kind: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .glassPanel(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = song.artworkUrl(400),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(
                text = "$kind · ${song.artist}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Icon(Icons.Default.PlayArrow, contentDescription = "Play")
    }
}

@Composable
private fun TopArtistCard(artist: Artist) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .glassPanel(RoundedCornerShape(20.dp))
            .clickable { Navigator.open(DetailPage.ArtistPage(artist)) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtistAvatar(artist, 88.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(artist.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(
                text = "Artist",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecentSearches(onPick: (String) -> Unit) {
    val recent = SearchHistoryRepository.recent

    if (recent.isEmpty()) {
        Text(
            text = "Search for songs or artists.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Recent searches", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { SearchHistoryRepository.clear() }) { Text("Clear") }
    }

    LazyColumn {
        items(recent.toList(), key = { it }) { item ->
            ListItem(
                modifier = Modifier.clickable { onPick(item) },
                leadingContent = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                headlineContent = { Text(item, maxLines = 1) },
                trailingContent = {
                    IconButton(onClick = { SearchHistoryRepository.remove(item) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove from history")
                    }
                }
            )
        }
    }
}