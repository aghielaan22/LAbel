package com.aghielaan22.label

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.time.LocalTime

@Composable
internal fun homeGreeting(): String {
    var hour by remember { mutableStateOf(LocalTime.now().hour) }
    LaunchedEffect(Unit) {
        while (true) {
            hour = LocalTime.now().hour
            kotlinx.coroutines.delay(30_000)
        }
    }
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(modifier: Modifier = Modifier, onWatch: (() -> Unit)? = null) {
    var started by remember { mutableStateOf(false) }

    val greeting = homeGreeting()

    LaunchedEffect(Unit) {
        started = true
        HomeRepository.requestLoad()
    }

    PullToRefreshBox(
        isRefreshing = HomeRepository.isLoading,
        onRefresh = { HomeRepository.requestLoad(force = true) },
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = { Navigator.open(DetailPage.SettingsPage) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                    if (onWatch != null) WatchModeButton(onClick = onWatch)
                }
            }

            item(key = "moods") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(HomeMood.entries, key = { it.name }) { mood ->
                        FilterChip(
                            selected = HomeRepository.mood == mood,
                            onClick = { HomeRepository.selectMood(mood) },
                            label = { Text(mood.label) }
                        )
                    }
                }
            }

            item(key = "station") {
                StationButton(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
            }

            if (HomeRepository.mood == HomeMood.All && HistoryRepository.recentSongs.isNotEmpty()) {
                val recents = HistoryRepository.recentSongs.toList()
                if (recents.size >= 4) {
                    item(key = "recentHero") {
                        RecentMosaicHero(
                            songs = recents,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)
                        )
                    }
                }
                item(key = "recent") {
                    SongShelf("Recently played", recents, cardWidth = 152.dp)
                }
            }

            items(HomeRepository.sections, key = { it.title }) { section ->
                val isLeadMoodShelf = HomeRepository.mood != HomeMood.All && section.title == HomeRepository.mood.shelf
                if (section.title == "Indie discovery") {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IndieDiscoveryMode.entries.forEach { mode ->
                            FilterChip(selected = HomeRepository.indieMode == mode,
                                onClick = { HomeRepository.selectIndieMode(mode) }, label = { Text(mode.label) })
                        }
                    }
                }
                val isFeatured = section.title.contains("rotation", ignoreCase = true) || isLeadMoodShelf
                SongShelf(
                    title = section.title,
                    songs = section.songs,
                    modifier = Modifier.animateItem(),
                    detail = section.detail,
                    showPlay = isLeadMoodShelf,
                    tuneIndie = section.title == "Indie discovery",
                    indieReasons = section.reasons,
                    cardWidth = if (isFeatured) 158.dp else 140.dp
                )
            }

            if (HomeRepository.isLoading && HomeRepository.sections.isEmpty()) {
                items(2) { SkeletonShelf() }
            } else if (started && !HomeRepository.isLoading && HomeRepository.sections.isEmpty()) {
                item {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Couldn't load recommendations. Pull down to try again.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            HomeRepository.requestLoad(force = true)
                        }) {
                            Text("Try again")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentMosaicHero(songs: List<Song>, modifier: Modifier = Modifier) {
    val lead = songs.first()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
            .bouncyClickable(onClick = { PlayerController.playQueue(songs, 0) })
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        MosaicCover(
            songs = songs,
            playlistTitle = "Jump back in",
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(72.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "JUMP BACK IN",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = lead.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = lead.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Resume recent",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun SongShelf(
    title: String, songs: List<Song>, modifier: Modifier = Modifier, detail: String? = null,
    showPlay: Boolean = false, tuneIndie: Boolean = false, indieReasons: Map<String, String> = emptyMap(),
    cardWidth: Dp = 140.dp
) {
    Column(modifier = modifier.padding(top = 24.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = if (detail == null) 12.dp else 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (showPlay && songs.isNotEmpty()) {
                TextButton(onClick = { PlayerController.playDiscoveryQueue(songs, 0) }) { Text("Play mix") }
            }
        }
        detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                Column {
                    SongCard(song, cardWidth) { PlayerController.playDiscoveryQueue(songs, index) }
                    if (tuneIndie) IndieFeedback(song, indieReasons[song.id] ?: detail)
                }
            }
        }
    }
}

@Composable
private fun IndieFeedback(song: Song, detail: String?) {
    var menu by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }) { Text("Tune this pick") }
        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
            detail?.let { androidx.compose.material3.DropdownMenuItem(text = { Text(it) }, onClick = { menu = false }) }
            androidx.compose.material3.DropdownMenuItem(text = { Text("More like this") }, onClick = {
                menu = false
                HomeRepository.tuneIndie(song, hide = false)
            })
            androidx.compose.material3.DropdownMenuItem(text = { Text("Hide artist") }, onClick = {
                menu = false
                HomeRepository.tuneIndie(song, hide = true)
            })
        }
    }
}

@Composable
fun SongCard(song: Song, cardWidth: Dp = 140.dp, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var sheetOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(cardWidth)
            .bouncyClickable(
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    sheetOpen = true
                },
                onClick = onClick
            )
    ) {
        Artwork(
            url = song.artworkUrl(512),
            fallbackUrl = song.thumbnailUrl,
            fallbackKey = song.id,
            fallbackTitle = song.title,
            fallbackArtist = song.artist,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(cardWidth)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (sheetOpen) {
        SongOptionsSheet(song = song, onDismiss = { sheetOpen = false })
    }
}

@Composable
private fun SkeletonShelf() {
    Column(modifier = Modifier.padding(top = 24.dp)) {
        Box(
            modifier = Modifier
                .padding(start = 16.dp, bottom = 12.dp)
                .size(width = 160.dp, height = 22.dp)
                .shimmer(RoundedCornerShape(6.dp))
        )
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            repeat(3) {
                Column(modifier = Modifier.width(140.dp)) {
                    Box(modifier = Modifier.size(140.dp).shimmer())
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 110.dp, height = 14.dp)
                            .shimmer(RoundedCornerShape(4.dp))
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 70.dp, height = 12.dp)
                            .shimmer(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}