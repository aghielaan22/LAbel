package com.aghielaan22.label

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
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
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat
import java.text.DateFormat
import java.util.Date

@Composable
internal fun WatchModeButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Default.SmartDisplay, contentDescription = "Switch to Watch")
    }
}

@Composable
internal fun WatchDock(state: WatchState) {
    if (state.route != null || state.settingsOpen) return
    val items = listOf(
        WatchTab.Discover to Icons.Default.Home,
        WatchTab.Search to Icons.Default.Search,
        WatchTab.Following to Icons.Default.People,
        WatchTab.Asmr to Icons.Default.Headphones
    )
    val selected = items.indexOfFirst { it.first == state.tab }.coerceAtLeast(0)
    val motion = if (WatchPreferences.dockMotion) WatchPreferences.motionDuration else 0
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(30.dp)).padding(5.dp)) {
        val slot = maxWidth / items.size
        val position by animateDpAsState(slot * selected, tween(motion), label = "Watch navigation highlight")
        Box(
            Modifier.offset(x = position).width(slot).height(52.dp)
                .padding(horizontal = 2.dp).glassPanel(RoundedCornerShape(25.dp), blur = 14.dp)
                .background(scheme.primary.copy(alpha = 0.22f))
        )
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            items.forEach { (tab, icon) ->
                val active = tab == state.tab
                val tint = if (active) scheme.onSurface else scheme.onSurfaceVariant
                Column(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(25.dp))
                        .selectable(active, role = Role.Tab, onClick = { state.select(tab) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(icon, null, Modifier.size(20.dp), tint = tint)
                    Text(tab.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun WatchScreen(
    state: WatchState, onMusic: () -> Unit, onPlayMusic: (Song) -> Unit, modifier: Modifier = Modifier
) {
    val route = state.route
    val settings = state.settingsOpen
    val tabState = rememberSaveableStateHolder()
    val active = state.player
    val videoPageState = key(active?.playbackId) { rememberSaveableStateHolder() }
    val playerSlot = remember(state) {
        movableContentOf<WatchRoute.Player, Boolean> { player, compact ->
            key(player.playbackId) {
                val index = player.queue.indexOfFirst { it.id == player.video.id }
                WatchPlayer(
                    player, state.store, player.queue.getOrNull(index - 1),
                    player.queue.getOrNull(index + 1)?.takeIf { index >= 0 },
                    compact = compact, sleepTimer = state.sleepTimer,
                    onPosition = { state.updatePosition(player.playbackId, it) },
                    onMinimize = state::minimizeVideo, onExpand = state::expandVideo,
                    onClose = state::closeVideo
                ) { state.playFromQueue(it, player.playbackId) }
            }
        }
    }
    BackHandler { if (!state.back()) onMusic() }
    val follows = state.store.follows
    val asmrFollows = state.store.asmrFollows
    val watchLikes = state.store.liked
    val recentSongs = HistoryRepository.recentSongs.toList()
    val likedSongs = LibraryRepository.likedSongs.toList()
    val watching = active != null
    LaunchedEffect(state.tab, route, settings, follows, asmrFollows, recentSongs, likedSongs, watchLikes,
        NetworkMonitor.isOnline, AppSettings.appearance.batterySaver) {
        if (!NetworkMonitor.isOnline) {
            state.pauseFeeds()
        } else if (route == null && !settings) {
            if (state.tab == WatchTab.Discover) state.refreshDiscover()
            if (state.tab == WatchTab.Asmr) state.refreshAsmr()
        } else {
            state.pauseFeeds(cancelFollowing = false)
        }
    }
    LaunchedEffect(state.tab, route == null, settings, follows, state.followingRefreshRequest, NetworkMonitor.isOnline) {
        if (state.tab == WatchTab.Following && route == null && !settings && NetworkMonitor.isOnline) {
            state.refreshFollowing()
        }
    }
    LaunchedEffect(watching, StudioController.active, PlayerController.musicWantsPlayback) {
        if (watching && (StudioController.active || PlayerController.musicWantsPlayback)) state.closeVideo()
    }

    val greeting = if (route == null && !settings && state.tab == WatchTab.Discover) homeGreeting() else null
    Column(modifier.fillMaxSize()) {
        if (!settings) Row(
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
                    is WatchRoute.Artist -> "Explore this artist"
                    null -> greeting ?: state.tab.label
                },
                modifier = Modifier.weight(1f),
                style = if (route == null) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (route == null) {
                IconButton(onClick = state::openSettings) { Icon(Icons.Default.Settings, "Settings") }
            }
            IconButton(onClick = onMusic) { Icon(Icons.Default.MusicNote, "Switch to Music") }
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.detailError?.let {
            WatchNotice(it, Modifier.padding(horizontal = 14.dp),
                "Dismiss", { state.back() })
        }
        if (!settings && !NetworkMonitor.isOnline) WatchNotice(
            "You’re offline. Connect to refresh Watch.",
            Modifier.padding(horizontal = 14.dp)
        )

        if (!settings && route is WatchRoute.Player) playerSlot(route, false)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (settings) SettingsScreen(state, openWatchControls = true, onBack = { state.back() })
            else when (route) {
                is WatchRoute.Player -> videoPageState.SaveableStateProvider(route.playbackId) { WatchVideoPage(route, state, onPlayMusic) }
                is WatchRoute.Channel -> key(route.channel.url) { WatchChannelScreen(route, state) }
                is WatchRoute.Artist -> WatchArtistScreen(route, state)
                is WatchRoute.Playlist -> key(route.playlist.id) { WatchPlaylistScreen(route.playlist, state) }
                null -> WatchTabTransition(state.tab, state::select) { tab ->
                    tabState.SaveableStateProvider(tab.name) {
                        when (tab) {
                            WatchTab.Discover -> WatchDiscover(state)
                            WatchTab.Search -> WatchSearch(state)
                            WatchTab.Following -> WatchFollowing(state, onPlayMusic)
                            WatchTab.Asmr -> WatchDiscover(state, asmr = true)
                        }
                    }
                }
            }
        }
        if (active != null && (settings || route !is WatchRoute.Player)) playerSlot(active, true)
    }
}

@Composable
private fun WatchTabTransition(current: WatchTab, onSelect: (WatchTab) -> Unit, content: @Composable (WatchTab) -> Unit) {
    val duration = WatchPreferences.motionDuration
    val transition = WatchPreferences.transition
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val swipeModifier = if (WatchPreferences.swipeTabs) {
        Modifier.pointerInput(current, rtl) {
            var distance = 0f
            val threshold = 72.dp.toPx()
            detectHorizontalDragGestures(
                onDragStart = { distance = 0f },
                onDragEnd = {
                    if (kotlin.math.abs(distance) >= threshold) {
                        val direction = if ((distance < 0f) != rtl) 1 else -1
                        WatchTab.entries.getOrNull(current.ordinal + direction)?.let(onSelect)
                    }
                }
            ) { change, drag ->
                change.consume()
                distance += drag
            }
        }
    } else Modifier
    AnimatedContent(
        targetState = current,
        modifier = Modifier.fillMaxSize().then(swipeModifier),
        label = "Watch tab transition",
        transitionSpec = {
            if (duration == 0) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val sign = if ((targetState.ordinal > initialState.ordinal) != rtl) 1 else -1
                val fadeIn = fadeIn(tween(duration))
                val fadeOut = fadeOut(tween(duration))
                when (transition) {
                    WatchTransition.Fade -> fadeIn togetherWith fadeOut
                    WatchTransition.Horizontal ->
                        (slideInHorizontally(tween(duration)) { it / 5 * sign } + fadeIn) togetherWith
                            (slideOutHorizontally(tween(duration)) { -it / 5 * sign } + fadeOut)
                    WatchTransition.Vertical ->
                        (slideInVertically(tween(duration)) { it / 7 * sign } + fadeIn) togetherWith
                            (slideOutVertically(tween(duration)) { -it / 7 * sign } + fadeOut)
                    WatchTransition.Zoom ->
                        (scaleIn(tween(duration), initialScale = .96f) + fadeIn) togetherWith
                            (scaleOut(tween(duration), targetScale = 1.025f) + fadeOut)
                }
            }
        },
        content = { content(it) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchDiscover(state: WatchState, asmr: Boolean = false) {
    val feed = if (asmr) state.asmrFeed else state.homeFeed
    val currentTab = if (asmr) WatchTab.Asmr else WatchTab.Discover
    val topic = if (asmr) WatchTopic.Asmr else state.topic
    val refresh = { if (asmr) state.refreshAsmr(force = true) else state.refreshDiscover(force = true) }
    var showAllAsmr by rememberSaveable { mutableStateOf(false) }
    val picks = feed.videos
    val resume = state.store.history.filter {
        !it.finished && it.seconds >= 5 && it.video.contentKind() in topic.kinds
    }.take(12)
    val list = rememberLazyListState()
    var handledTop by rememberSaveable { mutableIntStateOf(state.homeTopRequest) }
    LaunchedEffect(state.homeTopRequest) {
        if (handledTop != state.homeTopRequest) {
            handledTop = state.homeTopRequest
            if (WatchPreferences.motionDuration > 0) list.animateScrollToItem(0) else list.scrollToItem(0)
        }
    }
    LaunchedEffect(list, feed, NetworkMonitor.isOnline) {
        if (!NetworkMonitor.isOnline) return@LaunchedEffect
        snapshotFlow {
            val layout = list.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            val active = state.tab == currentTab && state.route == null && !state.settingsOpen
            active && feed.hasMore && !feed.refreshing && !feed.loadingMore && !feed.needsMoreRetry &&
                lastVisible >= 0 && lastVisible >= maxOf(layout.totalItemsCount, feed.videos.size) - 6
        }.collect { nearEnd -> if (nearEnd) feed.loadMore() }
    }
    PullToRefreshBox(
        isRefreshing = feed.refreshing, onRefresh = refresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)) {
            if (!asmr) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WatchTopic.entries.filterNot { it == WatchTopic.Asmr }) { topic ->
                        FilterChip(selected = state.topic == topic, onClick = { state.selectTopic(topic) },
                            label = { Text(topic.label) })
                    }
                }
            }
            if (asmr && state.store.asmrFollows.isNotEmpty()) {
                item { WatchSection("ASMR channels you follow") }
                items(if (showAllAsmr) state.store.asmrFollows else state.store.asmrFollows.take(4), key = { it.url }) { channel ->
                    WatchChannelRow(channel, state, asmr = true) { state.openChannel(channel.url, asmrOnly = true) }
                }
                if (state.store.asmrFollows.size > 4) item {
                    TextButton(onClick = { showAllAsmr = !showAllAsmr }) {
                        Text(if (showAllAsmr) "Show fewer" else "Show more")
                    }
                }
            }
            if (WatchPreferences.showContinue && resume.isNotEmpty()) {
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
            item { WatchSection(if (asmr) "ASMR picks" else if (topic == WatchTopic.ForYou) "Recommended for you" else topic.label) }
            if (!feed.needsMoreRetry) feed.error?.let { message ->
                item("refresh-error") { WatchNotice(message, action = "Refresh", onAction = refresh) }
            }
            if (picks.isEmpty() && !feed.refreshing && feed.error == null && !feed.hasMore) {
                item {
                    if (AppSettings.appearance.batterySaver) WatchNotice("Pull down to load picks in Battery Saver.")
                    else WatchNotice(if (asmr) "Search for ASMR to find creators and shape your picks."
                        else "Play music in LAbel or follow an artist or podcast to shape your picks.",
                        action = "Search", onAction = { state.select(WatchTab.Search) })
                }
            }
            picks.firstOrNull()?.takeIf { WatchPreferences.largeCards }?.let { featured ->
                item(key = "featured:${featured.id}") {
                    WatchFeatured(
                        featured, onClick = { state.play(featured) },
                        onHide = { state.store.hide(featured) },
                        onHideCreator = { state.store.hideCreator(featured) }
                    )
                }
            }
            watchVideos(if (WatchPreferences.largeCards) picks.drop(1) else picks, state, onPlay = { state.play(it) }, allowHide = true)
            if (feed.loadingMore) {
                item("loading-more") {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
                }
            } else if (feed.needsMoreRetry && NetworkMonitor.isOnline) {
                item("retry-more") {
                    WatchNotice(feed.error ?: "More sources are available.", action = "Load more") {
                        feed.loadMore(retry = true)
                    }
                }
            } else if (picks.isNotEmpty() && !feed.hasMore && !feed.refreshing && NetworkMonitor.isOnline) {
                item("feed-end") {
                    WatchNotice("You’re caught up for now.", action = "Refresh", onAction = refresh)
                }
            }

        }
    }
}

@Composable
private fun WatchSearch(state: WatchState) {
    var showBookmarks by rememberSaveable { mutableStateOf(false) }
    if (showBookmarks) WatchBookmarksDialog(state) { showBookmarks = false }
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val submit = {
        focus.clearFocus()
        state.search(rememberSearch = true)
    }
    LaunchedEffect(state.searchResults.firstOrNull()?.key, state.filter) {
        if (state.searchResults.isNotEmpty()) listState.scrollToItem(0)
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = state::updateQuery,
            label = { Text("Music videos, podcasts, ASMR or a link") },
            leadingIcon = {
                IconButton(onClick = submit, enabled = state.query.isNotBlank()) {
                    Icon(Icons.Default.Search, "Search")
                }
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) IconButton(onClick = { state.updateQuery("") }) {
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
            if (state.query.isBlank() && state.store.bookmarks.isNotEmpty()) item {
                TextButton(onClick = { showBookmarks = true }) { Text("Podcast bookmarks") }
            }
            if (state.query.isBlank() && WatchPreferences.recentSearchHistory && state.store.recentSearches.isNotEmpty()) {
                item { WatchRecentSearches(state) }
            }
            items(state.searchResults, key = { it.key }) { result ->
                when (result) {
                    is WatchResult.Video -> WatchVideoRow(result.item, state, { state.rememberCurrentSearch(); state.play(result.item) })
                    is WatchResult.Channel -> WatchChannelRow(result.item, state, asmr = result.asmr) {
                        state.rememberCurrentSearch()
                        state.openChannel(result.item.url, asmrOnly = result.asmr)
                    }
                }
            }
            if (state.searching) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.searchError?.let { message ->
                item { WatchNotice(message, action = "Retry", onAction = {
                    if (state.canLoadSearch) state.moreSearch() else submit()
                }) }
            }
            if (state.searched && state.searchResults.isEmpty() && !state.searching && state.searchError == null) {
                item { WatchNotice("No matching music videos, podcasts or ASMR found.") }
            }
            if (state.canLoadSearch && !state.searching && state.searchError == null) {
                item { TextButton(onClick = state::moreSearch) { Text("Load more results") } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchFollowing(state: WatchState, onMusic: (Song) -> Unit) {
    var grouped by rememberSaveable { mutableStateOf(false) }
    var showInbox by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val inbox = state.store.releaseInbox
    if (showInbox) WatchReleaseDialog(inbox, state, onMusic) { showInbox = false }
    PullToRefreshBox(
        isRefreshing = state.refreshingFollows, onRefresh = { state.refreshFollowing(force = true) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.store.follows.isEmpty()) {
                item {
                    WatchNotice("Follow artists and channels to see their new uploads here.",
                        action = "Search", onAction = { state.select(WatchTab.Search) })
                }
            } else {
                item { WatchSection("Your channels") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        items(state.store.follows, key = { it.url }) { channel ->
                            var channelMenu by remember { mutableStateOf(false) }
                            Box {
                                Column(Modifier.width(86.dp).clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(onClick = { state.openChannel(channel.url) },
                                        onLongClick = { channelMenu = true },
                                        onLongClickLabel = "Channel options")
                                    .padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    WatchAvatar(channel.image)
                                    Spacer(Modifier.height(5.dp))
                                    Text(channel.name, style = MaterialTheme.typography.labelSmall,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(channelMenu, { channelMenu = false }) {
                                    DropdownMenuItem(text = { Text("View uploads") }, onClick = {
                                        channelMenu = false
                                        state.openChannel(channel.url)
                                    })
                                    DropdownMenuItem(text = { Text(if (channel.url in state.store.notifyChannels)
                                        "Turn off release alerts" else "Notify me about releases") }, onClick = {
                                        channelMenu = false
                                        state.store.toggleReleaseAlerts(channel.url)
                                    })
                                    DropdownMenuItem(text = { Text("Share channel") }, onClick = {
                                        channelMenu = false
                                        val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(Intent.EXTRA_TEXT, channel.url)
                                        context.startActivity(Intent.createChooser(intent, null))
                                    })
                                    DropdownMenuItem(text = { Text("Unfollow") }, onClick = {
                                        channelMenu = false
                                        state.store.toggleFollow(channel)
                                    })
                                }
                            }
                        }
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Latest uploads", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showInbox = true }) { Text("Release inbox (${inbox.size})") }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !grouped, onClick = { grouped = false }, label = { Text("Newest") })
                        FilterChip(selected = grouped, onClick = { grouped = true }, label = { Text("By channel") })
                    }
                }
                if (state.refreshingFollows) item {
                    Text("Checked ${state.fetchedFollowCount} of ${state.store.follows.size} channels",
                        style = MaterialTheme.typography.bodySmall)
                }
                state.followingError?.let { message ->
                    item { WatchNotice(message, action = "Retry", onAction = { state.refreshFollowing(force = true) }) }
                }
                if (grouped) {
                    state.followingVideos.groupBy { it.channelUrl ?: it.creator }.values.forEach { rows ->
                        item(key = "uploads:${rows.first().id}") { WatchSection(rows.first().creator) }
                        watchVideos(rows, state, onPlay = { state.play(it) })
                    }
                } else {
                    watchVideos(state.followingVideos, state, onPlay = { state.play(it) })
                }
                if (!state.refreshingFollows && state.fetchedFollowCount > 0 &&
                    state.followingVideos.isEmpty() && state.followingError == null) {
                    item { WatchNotice("No recent public uploads.") }
                }
            }
        }
    }
}

@Composable
private fun WatchRecentSearches(state: WatchState) {
    Column(Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(20.dp)).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent searches", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = state.store::clearSearches) { Text("Clear") }
        }
        state.store.recentSearches.take(8).forEach { term ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable { state.useRecentSearch(term) }.padding(horizontal = 6.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.History, null, Modifier.size(18.dp))
                Text(term, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun WatchChannelScreen(route: WatchRoute.Channel, state: WatchState) {
    val list = rememberLazyListState()
    LaunchedEffect(list, route.channel.url) {
        snapshotFlow {
            val current = state.route as? WatchRoute.Channel
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            current?.takeIf { it.channel.url == route.channel.url && it.cursors.isNotEmpty() &&
                !state.busy && state.detailError == null &&
                last >= 0 && last >= list.layoutInfo.totalItemsCount - 5 }
        }.collect { current -> if (current != null) state.moreChannel(current) }
    }
    LazyColumn(state = list, contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item {
            val asmr = route.asmrOnly || watchKind("", route.channel.name) == WatchKind.Asmr
            WatchChannelRow(route.channel, state, asmr = asmr, onClick = null)
        }
        item { WatchSection("Uploads") }
        if (route.videos.isEmpty()) item { WatchNotice("No matching uploads on this page.") }
        watchVideos(route.videos, state, { state.play(it) })
        if (route.cursors.isNotEmpty()) item {
            TextButton(onClick = { state.moreChannel(route) }, enabled = !state.busy) {
                Text("Load more uploads")
            }
        }
    }
}

@Composable
private fun WatchArtistScreen(route: WatchRoute.Artist, state: WatchState) {
    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { WatchSection(route.song.artist) }
        val displayed = mutableSetOf<String>()
        route.sections.forEach { section ->
            val videos = section.videos.filter { displayed.add(it.id) }
            if (videos.isNotEmpty()) {
                item(key = section.title) { WatchSection(section.title) }
                watchVideos(videos, state, { state.play(it, videos) })
            }
        }
        if (!state.busy && displayed.isEmpty()) item {
            WatchNotice("No matching videos or interviews turned up.", action = "Retry") {
                state.exploreArtist(route.song)
            }
        }
    }
}

@Composable
private fun WatchPlaylistScreen(initialPlaylist: WatchPlaylist, state: WatchState) {
    val source = state.store.playlists.firstOrNull { it.id == initialPlaylist.id } ?: initialPlaylist
    val playlist = source.copy(videos = source.videos.filter { it.contentKind() != null })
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
        items(playlist.videos, key = { it.id }) { video ->
            WatchVideoRow(video, state, { state.play(video, playlist.videos) },
                onRemove = if (saved) ({ state.store.removeFromPlaylist(playlist, video) }) else null)
        }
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
private fun WatchVideoPage(route: WatchRoute.Player, state: WatchState, onMusic: (Song) -> Unit) {
    val video = route.video
    val store = state.store
    val online = NetworkMonitor.isOnline
    val context = LocalContext.current
    val index = route.queue.indexOfFirst { it.id == video.id }
    val upNext = if (index >= 0) route.queue.drop(index + 1).take(25) else emptyList()
    var details by remember { mutableStateOf<WatchVideoDetails?>(null) }
    var detailsLoading by remember { mutableStateOf(false) }
    var commentsOpen by rememberSaveable { mutableStateOf(false) }
    var descriptionOpen by rememberSaveable { mutableStateOf(false) }
    var comments by remember { mutableStateOf<WatchComments?>(null) }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentError by remember { mutableStateOf(false) }
    var commentsRequest by remember { mutableIntStateOf(0) }
    var loadedRequest by remember { mutableIntStateOf(-1) }
    var moreMenu by remember { mutableStateOf(false) }
    val remote = video.deviceUri == null

    LaunchedEffect(video.id, online) {
        detailsLoading = false
        if (!remote || !online || details != null) return@LaunchedEffect
        detailsLoading = true
        details = withTimeoutOrNull(22_000L) {
            watchRequest { WatchStreams.details(video) }.getOrNull()
        }
        detailsLoading = false
    }
    LaunchedEffect(video.id, online, commentsOpen, commentsRequest, WatchPreferences.showComments) {
        commentsLoading = false
        if (!remote || !online || !commentsOpen || !WatchPreferences.showComments ||
            loadedRequest == commentsRequest) return@LaunchedEffect
        commentsLoading = true
        commentError = false
        val previous = comments
        val cursor = previous?.next
        val page = withTimeoutOrNull(18_000L) {
            watchRequest { WatchCatalog.comments(video, cursor) }.getOrNull()
        }
        if (page == null) commentError = true else {
            val combined = (previous?.items.orEmpty() + page.items).distinctBy { it.id }
            val next = page.next.takeIf { combined.size < 120 }
            comments = page.copy(items = combined.take(120), next = next)
            loadedRequest = commentsRequest
        }
        commentsLoading = false
    }

    val feed = state.relatedFeed
    val list = rememberLazyListState()
    val detailsForRelated = details
    LaunchedEffect(route.playbackId, detailsForRelated, online, WatchPreferences.showRelated) {
        if (online && WatchPreferences.showRelated && detailsForRelated != null) {
            feed.start(route.playbackId, video, detailsForRelated)
        }
    }
    LaunchedEffect(list, route.playbackId, online, WatchPreferences.showRelated) {
        if (!online || !WatchPreferences.showRelated) return@LaunchedEffect
        snapshotFlow {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            feed.hasMore && !feed.loading && !feed.error && feed.videos.isNotEmpty() &&
                last >= list.layoutInfo.totalItemsCount - 5
        }.collect { if (it) feed.more() }
    }
    val blocked = remember(upNext, store.hidden) { (upNext.map { it.id } + store.hidden + video.id).toHashSet() }
    val related = feed.videosFor(route.playbackId).filter {
        it.id !in blocked && it.creatorKey() !in store.hiddenCreators && (WatchPreferences.showLive || !it.live)
    }
    val channel = details?.channel ?: video.channelUrl?.let { WatchChannel(it, video.creator.ifBlank { "YouTube channel" }) }
    LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("video-header") {
            Column(Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(22.dp)).padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(video.title, style = MaterialTheme.typography.headlineSmall)
                channel?.takeIf { details != null }?.let { author ->
                    val asmr = details?.kind == WatchKind.Asmr
                    WatchChannelRow(author, state, asmr = asmr) { state.openChannel(author.url, asmrOnly = asmr) }
                }
                if (channel == null && video.creator.isNotBlank()) {
                    Text(video.creator, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val fetched = details
                if (fetched != null && fetched.views >= 0) {
                    Text("${NumberFormat.getIntegerInstance().format(fetched.views)} views",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val liked = store.liked.any { it.id == video.id }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WatchVideoAction(if (liked) "Liked" else "Like",
                        if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, Modifier.weight(1f), liked) {
                        store.toggleLiked(video.copy(kind = details?.kind ?: video.contentKind()))
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(Icons.Default.MoreVert, "More video actions") }
                        DropdownMenu(moreMenu, { moreMenu = false }) {
                            if (remote) {
                                DropdownMenuItem(text = { Text("Share video") }, leadingIcon = {
                                    Icon(Icons.Default.Share, null)
                                }, onClick = {
                                    moreMenu = false
                                    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, video.url)
                                    context.startActivity(Intent.createChooser(intent, null))
                                })

                            }
                            route.sourcePlaylistId?.let { id ->
                                DropdownMenuItem(text = { Text("View source playlist") }, onClick = {
                                    moreMenu = false
                                    state.openPlaylist(id)
                                })
                            }
                            DropdownMenuItem(text = { Text("Minimize video") }, onClick = {
                                moreMenu = false
                                state.minimizeVideo()
                            })
                        }
                    }
                }
                WatchTrackTools(route, details, state, onMusic)
                if (!details?.description.isNullOrBlank()) {
                    TextButton(onClick = { descriptionOpen = !descriptionOpen }) {
                        Text(if (descriptionOpen) "Hide description" else "Description")
                    }
                    if (descriptionOpen) Text(details?.description.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (remote && WatchPreferences.showComments) {
            item("comments-heading") {
                Row(Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(18.dp)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Comments", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { commentsOpen = !commentsOpen }) {
                        Text(if (commentsOpen) "Hide" else "Show")
                    }
                }
            }
            if (commentsOpen) {
                val page = comments
                when {
                    commentsLoading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    !online && page == null -> item { WatchNotice("Connect to the internet to read comments.") }
                    commentError -> item { WatchNotice("Comments couldn’t load.", action = "Retry") { commentsRequest++ } }
                    page?.disabled == true -> item { WatchNotice("Comments are turned off for this video.") }
                    page != null && page.items.isEmpty() -> item { WatchNotice("No public comments yet.") }
                }
                items(page?.items.orEmpty(), key = { "comment:${it.id}" }) { comment ->
                    Column(Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(16.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(comment.author.ifBlank { "YouTube viewer" }, style = MaterialTheme.typography.titleSmall)
                        Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                        val byline = listOf(comment.date, comment.likes.takeIf(String::isNotBlank)?.let { "$it likes" }.orEmpty())
                            .filter(String::isNotBlank).joinToString(" · ")
                        if (byline.isNotBlank()) {
                            Text(byline, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (page?.next != null && online && !commentsLoading && !commentError) {
                    item { TextButton(onClick = { commentsRequest++ }) { Text("Load more comments") } }
                }
            }
        }
        if (upNext.isNotEmpty()) {
            item("up-next") { WatchSection("Up next") }
            watchVideos(upNext, state, { state.playFromQueue(it, route.playbackId) })
        }
        if (remote && WatchPreferences.showRelated) {
            item("related") { WatchSection("Related videos") }
            watchVideos(related, state, { state.play(it, related) }, allowHide = true, keyPrefix = "related:")
            if (detailsLoading || feed.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (online && feed.hasMore) item {
                TextButton(onClick = feed::more) { Text(if (feed.error) "Retry suggestions" else "Load more suggestions") }
            }
            else if (related.isEmpty()) item { WatchNotice(if (online) "No matching suggestions are available." else "Connect to load related videos.") }
        }
    }
}

@Composable
private fun WatchVideoAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier.heightIn(min = 58.dp).glassPanel(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 3.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2)
    }
}

private fun LazyListScope.watchVideos(
    videos: List<WatchVideo>,
    state: WatchState,
    onPlay: (WatchVideo) -> Unit,
    allowHide: Boolean = false,
    keyPrefix: String = ""
) {
    items(videos, key = { keyPrefix + it.id }) { video ->
        WatchVideoRow(video, state, { onPlay(video) }, allowHide = allowHide)
    }
}

@Composable
private fun WatchVideoRow(
    video: WatchVideo,
    state: WatchState,
    onClick: () -> Unit,
    allowHide: Boolean = false,
    history: WatchProgress? = null,
    onRemove: (() -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }
    val date = remember(video.publishedAt) {
        if (video.publishedAt > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(video.publishedAt)) else ""
    }
    val tile = WatchPreferences.tile
    val shape = RoundedCornerShape(if (WatchPreferences.tileCorners) 14.dp else 3.dp)
    val showDetails = WatchPreferences.tileDetails
    val description: @Composable () -> Unit = {
        Column(Modifier.padding(vertical = 5.dp)) {
            Text(video.title, style = if (tile == WatchTile.Cinema) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (showDetails || history != null) {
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
    }
    val options: @Composable () -> Unit = {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Options for ${video.title}") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val liked = state.store.liked.any { it.id == video.id }
                DropdownMenuItem(text = { Text(if (liked) "Remove like" else "Like video") },
                    onClick = { menu = false; state.store.toggleLiked(video) })
                if (state.queued.none { it.id == video.id }) {
                    DropdownMenuItem(text = { Text("Add to queue") }, onClick = { menu = false; state.enqueue(video) })
                }
                if (onRemove != null) DropdownMenuItem(text = { Text("Remove from this list") },
                    onClick = { menu = false; onRemove() })
                if (video.channelUrl != null) DropdownMenuItem(text = { Text("View channel") },
                    onClick = { menu = false; state.openChannel(video.channelUrl, asmrOnly = video.contentKind() == WatchKind.Asmr) })
                if (allowHide) {
                    DropdownMenuItem(text = { Text("Not interested") },
                        onClick = { menu = false; state.store.hide(video) })
                    if (video.creatorKey().isNotBlank()) {
                        DropdownMenuItem(text = { Text("Don’t recommend this channel") },
                            onClick = { menu = false; state.store.hideCreator(video) })
                    }
                }
                if (history != null) DropdownMenuItem(text = { Text("Remove from history") },
                    onClick = { menu = false; state.store.removeProgress(video.id) })
            }
        }
    }
    if (tile == WatchTile.Cinema) {
        Column(Modifier.fillMaxWidth().glassPanel(shape)) {
            WatchThumbnail(video, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clickable(onClick = onClick))
            Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).clip(shape).clickable(onClick = onClick)) { description() }
                options()
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(shape).clickable(onClick = onClick),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WatchThumbnail(video, Modifier.width(if (tile == WatchTile.Compact) 96.dp else 132.dp).aspectRatio(16f / 9f))
                Box(Modifier.weight(1f)) { description() }
            }
            options()
        }
    }
}

@Composable
private fun WatchChannelRow(channel: WatchChannel, state: WatchState, asmr: Boolean = false, onClick: (() -> Unit)?) {
    val followed = (if (asmr) state.store.asmrFollows else state.store.follows).any { it.url == channel.url }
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
        FilledTonalButton(onClick = { if (asmr) state.store.toggleAsmrFollow(channel) else state.store.toggleFollow(channel) },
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
private fun WatchFeatured(
    video: WatchVideo,
    onClick: () -> Unit,
    onHide: () -> Unit,
    onHideCreator: () -> Unit
) {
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
            if (WatchPreferences.tileDetails && video.creator.isNotBlank()) Text(video.creator, style = MaterialTheme.typography.bodySmall,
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
                if (video.creatorKey().isNotBlank()) {
                    DropdownMenuItem(text = { Text("Don’t recommend this channel") },
                        onClick = { menu = false; onHideCreator() })
                }
            }
        }
    }
}

@Composable
private fun WatchThumbnail(video: WatchVideo, modifier: Modifier, showBadge: Boolean = true) {
    Box(modifier.clip(RoundedCornerShape(if (WatchPreferences.tileCorners) 11.dp else 3.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        val thumbnail = if (video.deviceUri == null && AppSettings.appearance.batterySaver) "https://i.ytimg.com/vi/${video.id}/mqdefault.jpg"
            else video.thumbnail
        AsyncImage(model = thumbnail, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (showBadge && (video.live || (WatchPreferences.tileDuration && video.duration > 0))) {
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
