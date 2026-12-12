package com.aghielaan22.label

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.text.DateFormat
import java.util.Date

@Composable
internal fun WatchModeButton(video: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 13.dp)) {
        Icon(if (video) Icons.Default.MusicNote else Icons.Default.SmartDisplay, null, Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (video) "Music" else "Watch", maxLines = 1)
    }
}

@Composable
internal fun WatchDock(state: WatchState) {
    if (state.route != null) return
    val items = listOf(
        WatchTab.Discover to Icons.Default.Home,
        WatchTab.Search to Icons.Default.Search,
        WatchTab.Following to Icons.Default.People,
        WatchTab.Library to Icons.Default.Bookmark
    )
    Row(
        Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(30.dp)).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (tab, icon) ->
            val selected = tab == state.tab
            Surface(
                onClick = { state.select(tab) },
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier.weight(if (selected) 1.55f else 1f)
            ) {
                Column(
                    Modifier.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(icon, if (selected) null else tab.label, Modifier.size(20.dp))
                    if (selected) Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun WatchScreen(state: WatchState, onMusic: () -> Unit, modifier: Modifier = Modifier) {
    var openLink by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val route = state.route
    val tabState = rememberSaveableStateHolder()
    BackHandler { if (!state.back()) onMusic() }
    val follows = state.store.follows
    val watching = route is WatchRoute.Player
    LaunchedEffect(state.tab, route, follows, NetworkMonitor.isOnline, AppSettings.batterySaver) {
        if (AppSettings.batterySaver || !NetworkMonitor.isOnline) {
            state.pauseFeeds()
        } else if (route == null) {
            if (state.tab == WatchTab.Discover) state.refreshDiscover()
            if (state.tab == WatchTab.Following) state.refreshFollowing()
        }
    }
    LaunchedEffect(watching, StudioController.active, PlayerController.musicWantsPlayback) {
        if (watching && (StudioController.active || PlayerController.musicWantsPlayback)) state.closeVideo()
    }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (route != null) {
                IconButton(onClick = { state.back() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                }
            }
            Text(
                when (route) {
                    is WatchRoute.Player -> "Now watching"
                    is WatchRoute.Channel -> "Channel"
                    is WatchRoute.Playlist -> "Playlist"
                    null -> if (state.tab == WatchTab.Discover) "Watch" else state.tab.label
                },
                modifier = Modifier.weight(1f),
                style = if (route == null) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (route == null) {
                IconButton(onClick = { openLink = true }) { Icon(Icons.Default.Link, "Open YouTube link") }
                IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Watch settings") }
            }
            WatchModeButton(video = true, onClick = onMusic)
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.detailError?.let {
            WatchNotice(it, Modifier.padding(horizontal = 14.dp),
                "Dismiss", { state.back() })
        }
        if (!NetworkMonitor.isOnline) WatchNotice(
            "You’re offline. Your Watch library is still available.",
            Modifier.padding(horizontal = 14.dp)
        )

        when (route) {
            is WatchRoute.Player -> key(route.video.id) { WatchVideoPage(route, state) }
            is WatchRoute.Channel -> key(route.channel.url) { WatchChannelScreen(route, state) }
            is WatchRoute.Playlist -> key(route.playlist.id) { WatchPlaylistScreen(route.playlist, state) }
            null -> tabState.SaveableStateProvider(state.tab.name) {
                when (state.tab) {
                    WatchTab.Discover -> WatchDiscover(state)
                    WatchTab.Search -> WatchSearch(state)
                    WatchTab.Following -> WatchFollowing(state)
                    WatchTab.Library -> WatchLibrary(state)
                }
            }
        }
    }
    if (settings) AlertDialog(
        onDismissRequest = { settings = false },
        title = { Text("Watch settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Battery Saver", modifier = Modifier.weight(1f))
                    Switch(checked = AppSettings.batterySaver, onCheckedChange = AppSettings::updateBatterySaver)
                }
                Text("Battery Saver turns off Liquid Glass and automatic feed refreshes.")
                Text("Use the gear in the video player to choose quality or captions when YouTube offers them.")
            }
        },
        confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } }
    )
    if (openLink) WatchLinkDialog(
        onDismiss = { openLink = false },
        onOpen = {
            openLink = false
            state.openLink(it)
        }
    )
}

@Composable
private fun WatchLinkDialog(onDismiss: () -> Unit, onOpen: (WatchLink) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val submit = {
        val link = watchLink(input)
        if (link == null) invalid = true else onOpen(link)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open YouTube link") },
        text = {
            OutlinedTextField(
                input, { input = it.take(8_192); invalid = false },
                label = { Text("Video, playlist or channel link") },
                isError = invalid,
                supportingText = { if (invalid) Text("Paste a valid YouTube link.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() })
            )
        },
        confirmButton = { TextButton(onClick = submit) { Text("Open") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun WatchDiscover(state: WatchState) {
    val picks = state.picks
    val resume = state.store.history.filter { !it.finished && it.seconds >= 5 }.take(12)
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        if (resume.isNotEmpty()) {
            item { WatchSection("Continue watching") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(resume, key = { it.video.id }) { entry ->
                        WatchPoster(entry.video, Modifier.width(190.dp), entry.seconds) {
                            state.play(entry.video)
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    WatchSection("Picked for you")
                    Text("Live sets, sessions and artists to discover", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { state.refreshDiscover(force = true) },
                    enabled = !state.refreshingPicks && NetworkMonitor.isOnline) {
                    Icon(Icons.Default.Refresh, "Refresh picks")
                }
            }
        }
        if (state.refreshingPicks) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.picksError?.let { message -> item { WatchNotice(message) } }
        if (picks.isEmpty() && !state.refreshingPicks && state.picksError == null) {
            item {
                if (AppSettings.batterySaver) WatchNotice("Battery Saver loads picks on request.",
                    action = "Load picks", onAction = { state.refreshDiscover(force = true) })
                else WatchNotice("Search for a video or follow a channel to shape your picks.",
                    action = "Search", onAction = { state.select(WatchTab.Search) })
            }
        }
        picks.firstOrNull()?.let { featured ->
            item(key = "featured:${featured.id}") {
                WatchFeatured(featured, onClick = { state.play(featured) },
                    onHide = { state.store.hide(featured) })
            }
        }
        watchVideos(picks.drop(1), state, onPlay = { state.play(it) }, allowHide = true)
    }
}

@Composable
private fun WatchSearch(state: WatchState) {
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val submit = {
        focus.clearFocus()
        state.search()
    }
    LaunchedEffect(state.searchResults.firstOrNull()?.key, state.filter) {
        if (state.searchResults.isNotEmpty()) listState.scrollToItem(0)
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { state.query = it.take(8_192) },
            label = { Text("Search or paste a YouTube link") },
            leadingIcon = {
                IconButton(onClick = submit, enabled = state.query.isNotBlank()) {
                    Icon(Icons.Default.Search, "Search")
                }
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) IconButton(onClick = { state.query = "" }) {
                    Icon(Icons.Default.Close, "Clear search text")
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(WatchFilter.entries) { filter ->
                FilterChip(selected = filter == state.filter,
                    onClick = {
                        focus.clearFocus()
                        state.search(filter)
                    },
                    label = { Text(filter.label) })
            }
        }
        LazyColumn(state = listState, contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(state.searchResults, key = { it.key }) { result ->
                when (result) {
                    is WatchResult.Video -> WatchVideoRow(result.item, state, { state.play(result.item) })
                    is WatchResult.Channel -> WatchChannelRow(result.item, state) { state.openChannel(result.item.url) }
                    is WatchResult.Playlist -> WatchMediaRow(
                        result.title, result.creator.ifBlank { "YouTube playlist" },
                        result.image, Icons.AutoMirrored.Filled.PlaylistPlay, { state.openPlaylist(result.id) }
                    )
                }
            }
            if (state.searching) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.searchError?.let { message ->
                item { WatchNotice(message, action = "Retry", onAction = {
                    if (state.canLoadSearch) state.moreSearch() else submit()
                }) }
            }
            if (state.searched && state.searchResults.isEmpty() && !state.searching && state.searchError == null) {
                item { WatchNotice("No public results for this search.") }
            }
            if (state.canLoadSearch && !state.searching && state.searchError == null) {
                item { TextButton(onClick = state::moreSearch) { Text("Load more results") } }
            }
        }
    }
}

@Composable
private fun WatchFollowing(state: WatchState) {
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.store.follows.isEmpty()) {
            item {
                WatchNotice("Follow artists and channels to see their new uploads here.",
                    action = "Find channels", onAction = {
                        state.select(WatchTab.Search)
                        state.search(WatchFilter.Channels)
                    })
            }
        } else {
            item { WatchSection("Your channels") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    items(state.store.follows, key = { it.url }) { channel ->
                        Column(Modifier.width(78.dp).clip(RoundedCornerShape(12.dp))
                            .clickable { state.openChannel(channel.url) }.padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            WatchAvatar(channel.image)
                            Spacer(Modifier.height(5.dp))
                            Text(channel.name, style = MaterialTheme.typography.labelSmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Latest uploads", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = { state.refreshFollowing(force = true) },
                        enabled = !state.refreshingFollows && NetworkMonitor.isOnline) {
                        Icon(Icons.Default.Refresh, "Refresh following")
                    }
                }
            }
            if (state.refreshingFollows) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.followingError?.let { message ->
                item { WatchNotice(message, action = "Retry", onAction = { state.refreshFollowing(force = true) }) }
            }
            if (AppSettings.batterySaver && state.followingVideos.isEmpty() && !state.refreshingFollows) {
                item { WatchNotice("Battery Saver refreshes uploads on request.", action = "Load uploads",
                    onAction = { state.refreshFollowing(force = true) }) }
            }
            watchVideos(state.followingVideos, state, onPlay = { state.play(it) })
            if (!state.refreshingFollows && state.fetchedFollowCount in 1 until state.store.follows.size) {
                item { TextButton(onClick = { state.refreshFollowing(more = true) }) { Text("Load more channels") } }
            }
            if (!state.refreshingFollows && state.fetchedFollowCount > 0 &&
                state.followingVideos.isEmpty() && state.followingError == null) {
                item { WatchNotice("No recent public uploads.") }
            }
        }
    }
}

private enum class LibraryShelf(val label: String) { Saved("Watch later"), Playlists("Playlists"), History("History") }

@Composable
private fun WatchLibrary(state: WatchState) {
    var shelf by rememberSaveable { mutableStateOf(LibraryShelf.Saved) }
    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LibraryShelf.entries) { item ->
                FilterChip(shelf == item, { shelf = item }, label = { Text(item.label) })
            }
        }
        key(shelf) {
            LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (shelf) {
                    LibraryShelf.Saved -> {
                        if (state.store.saved.isEmpty()) item { WatchNotice("Save a video to watch it later.") }
                        watchVideos(state.store.saved, state, { state.play(it) })
                    }
                    LibraryShelf.Playlists -> {
                        if (state.store.playlists.isEmpty()) item {
                            WatchNotice("Open a public playlist link, then save it to this library.")
                        }
                        items(state.store.playlists, key = { it.id }) {
                            WatchMediaRow(it.title, "${it.videos.size} videos", it.videos.firstOrNull()?.thumbnail,
                                Icons.AutoMirrored.Filled.PlaylistPlay, { state.openPlaylist(it.id) })
                        }
                    }
                    LibraryShelf.History -> {
                        if (state.store.history.isEmpty()) item { WatchNotice("Videos you play appear here.") }
                        items(state.store.history, key = { it.video.id }) { entry ->
                            WatchVideoRow(entry.video, state, { state.play(entry.video) }, history = entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchChannelScreen(route: WatchRoute.Channel, state: WatchState) {
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item {
            WatchChannelRow(route.channel, state, onClick = null)
        }
        item { WatchSection("Uploads") }
        if (route.videos.isEmpty()) item { WatchNotice("No public uploads found.") }
        watchVideos(route.videos, state, { state.play(it) })
        if (route.next != null) item {
            TextButton(onClick = { state.moreChannel(route) }, enabled = !state.busy) {
                Text("Load more uploads")
            }
        }
    }
}

@Composable
private fun WatchPlaylistScreen(playlist: WatchPlaylist, state: WatchState) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val saved = state.store.playlists.any { it.id == playlist.id }
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(24.dp)).padding(16.dp)) {
                Text(playlist.title, style = MaterialTheme.typography.headlineSmall)
                Text(listOf(playlist.creator, "${playlist.videos.size} videos")
                    .filter(String::isNotBlank).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (playlist.incomplete) {
                    Text("Showing the videos LAbel could load, up to $WATCH_PLAYLIST_LIMIT.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 5.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 9.dp)) {
                    Button(onClick = { state.play(playlist.videos.first(), playlist.videos) },
                        enabled = playlist.videos.isNotEmpty()) { Text("Play") }
                    FilledTonalButton(onClick = {
                        if (saved) confirmRemove = true else state.store.savePlaylist(playlist)
                    }) {
                        Icon(if (saved) Icons.Default.Check else Icons.Default.Add, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (saved) "Saved" else "Save playlist")
                    }
                }
            }
        }
        watchVideos(playlist.videos, state, { state.play(it, playlist.videos) })
    }
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text("Remove saved playlist?") },
        text = { Text(playlist.title) },
        confirmButton = {
            TextButton(onClick = { state.store.removePlaylist(playlist.id); confirmRemove = false }) {
                Text("Remove")
            }
        },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } }
    )
}

@Composable
private fun WatchVideoPage(route: WatchRoute.Player, state: WatchState) {
    val video = route.video
    val context = LocalContext.current
    var externalError by remember { mutableStateOf(false) }
    val index = route.queue.indexOfFirst { it.id == video.id }
    val next = route.queue.getOrNull(index + 1)?.takeIf { index >= 0 }
    val previous = route.queue.getOrNull(index - 1)
    Column(Modifier.fillMaxSize()) {
        WatchPlayer(route, state.store)
        LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(video.title, style = MaterialTheme.typography.headlineSmall)
                if (video.creator.isNotBlank()) Text(video.creator, modifier = Modifier.padding(top = 3.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                val saved = state.store.saved.any { it.id == video.id }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    item {
                        FilledTonalButton(onClick = { state.store.toggleSaved(video) }) {
                            Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null,
                                Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (saved) "Saved" else "Watch later")
                        }
                    }
                    video.channelUrl?.let { url ->
                        item { FilledTonalButton(onClick = { state.openChannel(url) }) { Text("Channel") } }
                    }
                    route.sourcePlaylistId?.let { id ->
                        item { FilledTonalButton(onClick = { state.openPlaylist(id) }) { Text("Playlist") } }
                    }
                    item {
                        IconButton(onClick = {
                            externalError = !openWatchExternal(context, video.url)
                        }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in YouTube") }
                    }
                    item {
                        IconButton(onClick = {
                            context.startActivity(Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, video.url),
                                null
                            ))
                        }) { Icon(Icons.Default.Share, "Share video") }
                    }
                }
            }
            if (externalError) item { WatchNotice("No browser or YouTube app is available.") }
            if (previous != null || next != null) {
                item {
                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (previous != null) {
                            TextButton(onClick = { state.play(previous, route.queue) }) { Text("Previous video") }
                        }
                        if (next != null) {
                            TextButton(onClick = { state.play(next, route.queue) }) { Text("Next video") }
                        }
                    }
                }
            }
            if (next != null) {
                item { WatchSection("Up next") }
                watchVideos(route.queue.drop(index + 1).take(25), state, { state.play(it, route.queue) })
            }
        }
    }
}

private fun LazyListScope.watchVideos(
    videos: List<WatchVideo>,
    state: WatchState,
    onPlay: (WatchVideo) -> Unit,
    allowHide: Boolean = false
) {
    items(videos, key = { it.id }) { video ->
        WatchVideoRow(video, state, { onPlay(video) }, allowHide = allowHide)
    }
}

@Composable
private fun WatchVideoRow(
    video: WatchVideo,
    state: WatchState,
    onClick: () -> Unit,
    allowHide: Boolean = false,
    history: WatchProgress? = null
) {
    var menu by remember { mutableStateOf(false) }
    val saved = state.store.saved.any { it.id == video.id }
    val date = remember(video.publishedAt) {
        if (video.publishedAt > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(video.publishedAt)) else ""
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WatchThumbnail(video, Modifier.width(132.dp).aspectRatio(16f / 9f))
            Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                val details = listOf(video.creator, when {
                    history?.finished == true -> "Watched"
                    history != null -> "At ${watchTime(history.seconds.toLong())}"
                    else -> date
                }).filter(String::isNotBlank).joinToString(" · ")
                if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Options for ${video.title}") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(if (saved) "Remove from Watch later" else "Save to Watch later") },
                    onClick = { menu = false; state.store.toggleSaved(video) })
                if (video.channelUrl != null) DropdownMenuItem(text = { Text("View channel") },
                    onClick = { menu = false; state.openChannel(video.channelUrl) })
                if (allowHide) DropdownMenuItem(text = { Text("Not interested") },
                    onClick = { menu = false; state.store.hide(video) })
                if (history != null) DropdownMenuItem(text = { Text("Remove from history") },
                    onClick = { menu = false; state.store.removeProgress(video.id) })
            }
        }
    }
}

@Composable
private fun WatchChannelRow(channel: WatchChannel, state: WatchState, onClick: (() -> Unit)?) {
    val followed = state.store.follows.any { it.url == channel.url }
    Row(
        Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(20.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).then(if (onClick == null) Modifier
                else Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            WatchAvatar(channel.image)
            Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        FilledTonalButton(onClick = { state.store.toggleFollow(channel) },
            contentPadding = PaddingValues(horizontal = 12.dp)) {
            Text(if (followed) "Following" else "Follow")
        }
    }
}

@Composable
private fun WatchAvatar(image: String?) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Default.People, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (image != null) AsyncImage(model = image, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun WatchMediaRow(title: String, subtitle: String, image: String?, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.width(122.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, null)
            if (image != null) AsyncImage(model = image, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WatchPoster(video: WatchVideo, modifier: Modifier = Modifier, seconds: Int, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        WatchThumbnail(video, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        if (video.duration > 0L) {
            LinearProgressIndicator(progress = { (seconds.toFloat() / video.duration).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp))
        }
        Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
    }
}

@Composable
private fun WatchFeatured(video: WatchVideo, onClick: () -> Unit, onHide: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.BottomStart
    ) {
        WatchThumbnail(video, Modifier.fillMaxSize(), showBadge = false)
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
                .padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 15.dp)
        ) {
            Text(video.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            if (video.creator.isNotBlank()) Text(video.creator, style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, "Video options", tint = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.64f))
                        .padding(5.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Not interested") }, onClick = { menu = false; onHide() })
            }
        }
    }
}

@Composable
private fun WatchThumbnail(video: WatchVideo, modifier: Modifier, showBadge: Boolean = true) {
    Box(modifier.clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        val thumbnail = if (AppSettings.batterySaver) "https://i.ytimg.com/vi/${video.id}/mqdefault.jpg"
            else video.thumbnail
        AsyncImage(model = thumbnail, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (showBadge && (video.live || video.duration > 0)) {
            Text(if (video.live) "LIVE" else watchTime(video.duration),
                style = MaterialTheme.typography.labelSmall, color = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (video.live) Color(0xFFAB2334) else Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 4.dp, vertical = 1.dp))
        }
    }
}

@Composable
private fun WatchNotice(
    message: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().glassPanel(RoundedCornerShape(14.dp)).padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun WatchSection(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge)
}

private fun watchTime(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds / 60) % 60
    val s = (seconds % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
}
