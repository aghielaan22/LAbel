package com.aghielaan22.label

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

internal enum class WatchTab(val label: String) {
    Discover("Home"), Search("Search"), Following("Following"), Asmr("ASMR")
}

internal enum class WatchTopic(val label: String, val kinds: Set<WatchKind>) {
    ForYou("For you", setOf(WatchKind.Music, WatchKind.Podcast)),
    Music("Music videos", setOf(WatchKind.Music)),
    Podcasts("Podcasts", setOf(WatchKind.Podcast)),
    Asmr("ASMR", setOf(WatchKind.Asmr))
}

internal sealed interface WatchRoute {
    data class Player(
        val video: WatchVideo,
        val start: Int,
        val queue: List<WatchVideo>,
        val sourcePlaylistId: String?,
        val playbackId: Long
    ) : WatchRoute
    data class Channel(
        val channel: WatchChannel,
        val videos: List<WatchVideo>,
        val cursors: List<WatchUploadCursor>,
        val seenCursors: Set<String>,
        val asmrOnly: Boolean
    ) : WatchRoute
    data class Artist(val song: Song, val sections: List<ArtistWatchSection> = emptyList()) : WatchRoute
    data class Playlist(val playlist: WatchPlaylist) : WatchRoute
}

internal class WatchViewModel(application: Application) : AndroidViewModel(application) {
    val watch = WatchState(WatchStore(application), viewModelScope)
}

internal class WatchState(val store: WatchStore, private val scope: CoroutineScope) {
    var tab by mutableStateOf(store.lastTab())
        private set
    var settingsOpen by mutableStateOf(false)
        private set
    private val routes = mutableStateListOf<WatchRoute>()
    var player by mutableStateOf<WatchRoute.Player?>(null)
        private set
    var minimized by mutableStateOf(false)
        private set
    val route get() = player?.takeUnless { minimized } ?: routes.lastOrNull()
    var homeTopRequest by mutableStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var detailError by mutableStateOf<String?>(null)
        private set
    private var detailJob: Job? = null
    private var playbackId = 0L

    var query by mutableStateOf("")
        private set
    var topic by mutableStateOf(WatchTopic.ForYou)
        private set
    private var pendingQueue by mutableStateOf(emptyList<WatchVideo>())
    val queued: List<WatchVideo> get() = player?.queue ?: pendingQueue
    var filter by mutableStateOf(WatchFilter.Videos)
        private set
    var searchResults by mutableStateOf(emptyList<WatchResult>())
        private set
    var searched by mutableStateOf(false)
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<String?>(null)
        private set
    private var searchJob: Job? = null
    private var activeQuery = ""
    private var searchPage by mutableStateOf<Page?>(null)
    val canLoadSearch get() = searchPage != null

    var followingVideos by mutableStateOf(emptyList<WatchVideo>())
        private set
    var followingError by mutableStateOf<String?>(null)
        private set
    var refreshingFollows by mutableStateOf(false)
        private set
    var fetchedFollowCount by mutableStateOf(0)
        private set
    private var followJob: Job? = null
    private var followingScanKeys = emptySet<String>()
    var followingRefreshRequest by mutableStateOf(0)
        private set
    private val uploadsByChannel = linkedMapOf<String, List<WatchVideo>>()

    val homeFeed = WatchHomeFeed(store, scope)
    val sleepTimer = WatchSleepTimer()
    val relatedFeed = WatchRelatedFeed(store, scope)
    var positionSeconds by mutableStateOf(0)
        private set

    fun updatePosition(playbackId: Long, seconds: Int) {
        if (player?.playbackId == playbackId) positionSeconds = seconds
    }
    val asmrFeed = WatchHomeFeed(store, scope)

    fun openSettings() { settingsOpen = true }

    fun select(tab: WatchTab) {
        if (this.tab != tab) {
            homeFeed.pause()
            asmrFeed.pause()
        } else if (route == null) {
            if (tab == WatchTab.Discover) homeTopRequest++
            if (tab == WatchTab.Following) followingRefreshRequest++
        }
        settingsOpen = false
        cancelDetail()
        minimizeVideo()
        routes.clear()
        this.tab = tab
        store.saveTab(tab)
    }

    fun back(): Boolean {
        if (settingsOpen) { settingsOpen = false; return true }
        if (busy || detailError != null) {
            cancelDetail()
            return true
        }
        if (route is WatchRoute.Player) {
            minimizeVideo()
            return true
        }
        if (routes.isEmpty()) return false
        cancelDetail()
        routes.removeAt(routes.lastIndex)
        return true
    }

    fun minimizeVideo() {
        if (player != null) minimized = true
    }

    fun expandVideo() {
        if (player == null) return
        settingsOpen = false
        cancelDetail()
        minimized = false
    }

    fun closeVideo() {
        sleepTimer.choose(WatchSleepChoice.Off)
        relatedFeed.clear()
        player = null
        minimized = false
    }

    fun closeRoutes() {
        settingsOpen = false
        cancelDetail()
        closeVideo()
        routes.clear()
    }

    private fun cancelDetail() {
        detailJob?.cancel()
        busy = false
        detailError = null
    }

    fun updateQuery(value: String) {
        query = value.take(8192)
        search(typing = true)
    }

    fun selectTopic(value: WatchTopic) {
        if (topic == value) return
        topic = value
        homeFeed.reset()
        refreshDiscover(force = true)
    }

    fun enqueue(video: WatchVideo) {
        if (video.contentKind() == null) return
        val active = player
        val current = queued
        if (current.size >= WATCH_PLAYLIST_LIMIT || current.any { it.id == video.id }) return
        if (pendingQueue.size < WATCH_PLAYLIST_LIMIT && pendingQueue.none { it.id == video.id }) {
            pendingQueue = pendingQueue + video
        }
        if (active != null) player = active.copy(queue = current + video)
    }

    fun removeFromQueue(id: String) {
        val active = player
        if (active?.video?.id == id) return
        pendingQueue = pendingQueue.filterNot { it.id == id }
        if (active != null) {
            player = active.copy(queue = active.queue.filterNot { it.id == id })
        }
    }

    fun search(kind: WatchFilter = filter, typing: Boolean = false, rememberSearch: Boolean = false) {
        filter = kind
        val input = query.trim()
        if (input.isEmpty() || (typing && (input.length < 2 || watchLink(input) != null))) {
            searchJob?.cancel()
            searching = false
            searched = false
            searchError = null
            searchResults = emptyList()
            searchPage = null
            return
        }
        val link = watchLink(input)
        if (link != null) {
            searchJob?.cancel()
            searching = false
            openLink(link)
            return
        }
        activeQuery = input.take(200)
        if (rememberSearch && WatchPreferences.recentSearchHistory) store.recordSearch(activeQuery)
        searchResults = localResults(activeQuery, kind)
        searchPage = null
        searched = true
        loadSearch(false, typing)
    }

    fun rememberCurrentSearch() {
        if (WatchPreferences.recentSearchHistory) store.recordSearch(query)
    }

    fun useRecentSearch(term: String) {
        select(WatchTab.Search)
        query = term
        search(WatchFilter.Videos, rememberSearch = true)
    }

    private fun localResults(term: String, filter: WatchFilter): List<WatchResult> {
        if (filter == WatchFilter.Channels) {
            return (store.follows + store.asmrFollows).distinctBy(WatchChannel::url)
                .filter { it.name.contains(term, ignoreCase = true) }.take(8)
                .map { channel -> WatchResult.Channel(channel, store.asmrFollows.any { it.url == channel.url }) }
        }
        val allowed = filter.topic?.kinds ?: WatchKind.entries.toSet()
        return (store.liked + store.saved + store.history.map(WatchProgress::video))
            .filter { it.contentKind() in allowed }
            .filter { it.title.contains(term, ignoreCase = true) || it.creator.contains(term, ignoreCase = true) }
            .distinctBy(WatchVideo::id).take(8).map { WatchResult.Video(it) }
    }

    fun moreSearch() {
        if (searchPage != null && !searching) loadSearch(true)
    }

    private fun loadSearch(more: Boolean, debounce: Boolean = false) {
        searchJob?.cancel()
        searching = true
        searchError = null
        val cursor = if (more) searchPage else null
        val term = activeQuery
        val kind = filter
        searchJob = scope.launch {
            if (debounce) delay(340)
            watchRequest {
                val page = WatchCatalog.search(term, kind, cursor)
                val items = if (kind == WatchFilter.Channels) {
                    coroutineScope {
                        page.items.filterIsInstance<WatchResult.Channel>().take(4).map { result ->
                            async {
                                kotlinx.coroutines.withTimeoutOrNull(12_000L) {
                                    watchRequest {
                                        val channel = WatchCatalog.channel(result.item.url)
                                        val uploads = eligibleWatchVideos(channel.videos.items, probeLimit = 1)
                                        result.copy(item = channel.channel, asmr = uploads.all {
                                            it.contentKind() == WatchKind.Asmr
                                        }).takeIf { uploads.isNotEmpty() }
                                    }.getOrNull()
                                }
                            }
                        }.awaitAll().filterNotNull()
                    }
                } else {
                    val videos = page.items.filterIsInstance<WatchResult.Video>()
                    val allowed = kind.topic?.kinds ?: WatchKind.entries.toSet()
                    val immediate = videos.filter { it.item.contentKind() in allowed }
                    searchResults = (searchResults + immediate).distinctBy(WatchResult::key)
                    eligibleWatchVideos(videos.map(WatchResult.Video::item), allowed, probeLimit = 4)
                        .map { WatchResult.Video(it) }
                }
                page.copy(items = items)
            }.onSuccess { page ->
                searchResults = (searchResults + page.items).distinctBy { it.key }
                searchPage = page.next?.takeUnless { it == cursor }
            }.onFailure {
                searchError = "Search couldn’t load. Check your connection or try again."
            }
            searching = false
        }
    }

    fun openLink(link: WatchLink) {
        when (link) {
            is WatchLink.Channel -> openChannel(link.url)
            is WatchLink.Playlist -> openPlaylist(link.id)
            is WatchLink.Video -> loadDetail("This video couldn’t load.") {
                val initial = WatchVideo(link.id, "YouTube video")
                val result = kotlinx.coroutines.withTimeoutOrNull(18_000L) {
                    watchRequest { WatchStreams.verifiedVideo(initial) }
                } ?: Result.failure(java.io.IOException("Source timed out"))
                if (result.isFailure) {
                    detailError = result.exceptionOrNull()?.message?.takeIf {
                        result.exceptionOrNull() is WatchOutOfScopeException ||
                            result.exceptionOrNull() is WatchShortsException ||
                            result.exceptionOrNull() is WatchRestrictedException
                    } ?: "This video couldn’t load. Check your connection or try again."
                    return@loadDetail
                }
                // The current detail request owns this transition and must survive play().
                busy = false
                detailJob = null
                play(result.getOrThrow(), start = link.start.takeIf { it > 0 },
                    sourcePlaylistId = link.playlistId)
            }
        }
    }

    fun exploreArtist(song: Song) {
        val artist = primaryArtistName(song.artist).trim().take(90)
        if (artist.isBlank()) return
        cancelDetail()
        minimizeVideo()
        val exploration = WatchRoute.Artist(song)
        if (routes.lastOrNull() is WatchRoute.Artist) routes.removeAt(routes.lastIndex)
        routes.add(exploration)
        loadDetail("Couldn’t find videos for this artist. Try again from Music.") {
            val title = trackTitleForMatch(song.title).take(100)
            val sections = coroutineScope {
                listOf(
                    Triple("Music videos", "$artist $title official music video", WatchTopic.Music),
                    Triple("Live performances", "$artist live performance concert", WatchTopic.Music),
                    Triple("Interviews", "$artist interview podcast", WatchTopic.Podcasts)
                ).map { (heading, query, kind) ->
                    async {
                        kotlinx.coroutines.withTimeoutOrNull(16_000L) {
                            watchRequest {
                                val page = WatchCatalog.search(query, WatchFilter.Videos)
                                val entries = page.items.filterIsInstance<WatchResult.Video>().map(WatchResult.Video::item)
                                    .filter { matchesWatchArtist(artist, it) }
                                val videos = eligibleWatchVideos(entries, kind.kinds, probeLimit = 3)
                                ArtistWatchSection(heading, videos.take(10))
                            }.getOrNull()
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            if (routes.lastOrNull() == exploration) routes[routes.lastIndex] = exploration.copy(sections = sections)
        }
    }

    fun openChannel(url: String, asmrOnly: Boolean = false) = loadDetail("This channel couldn’t load.") {
        val data = WatchCatalog.browseChannel(url)
        val videos = if (asmrOnly) eligibleWatchVideos(data.videos, WatchTopic.Asmr.kinds, probeLimit = 4)
            else data.videos
        minimizeVideo()
        routes.add(WatchRoute.Channel(data.channel, videos, data.cursors, emptySet(), asmrOnly))
    }

    fun moreChannel(current: WatchRoute.Channel) {
        if (busy || detailError != null || route != current) return
        val cursor = current.cursors.firstOrNull() ?: return
        loadDetail("More uploads couldn’t load.") {
            val (items, next) = WatchCatalog.browseMore(current.channel, cursor)
            val videos = if (current.asmrOnly) eligibleWatchVideos(items, WatchTopic.Asmr.kinds, probeLimit = 4)
                else items
            if (route == current) {
                val seen = current.seenCursors + uploadCursorKey(cursor)
                val remaining = current.cursors.drop(1) + listOfNotNull(next)
                routes[routes.lastIndex] = current.copy(
                    videos = sortWatchUploads(current.videos + videos),
                    cursors = remaining.filterNot { uploadCursorKey(it) in seen },
                    seenCursors = seen
                )
            }
        }
    }

    fun openPlaylist(id: String) {
        cancelDetail()
        val local = store.playlists.firstOrNull { it.id == id }
        if (local != null) {
            minimizeVideo()
            routes.add(WatchRoute.Playlist(local.copy(videos = local.videos.filter { it.contentKind() != null })))
        } else loadDetail("This playlist has no available videos or couldn’t load.") {
            val playlist = kotlinx.coroutines.withTimeoutOrNull(25_000L) { WatchCatalog.playlist(id) }
                ?: throw java.io.IOException("Playlist timed out")
            minimizeVideo()
            routes.add(WatchRoute.Playlist(playlist.copy(videos = eligibleWatchVideos(playlist.videos, probeLimit = 4))))
        }
    }

    private fun loadDetail(error: String, action: suspend () -> Unit) {
        cancelDetail()
        busy = true
        detailJob = scope.launch {
            watchRequest { action() }.onFailure { detailError = error }
            busy = false
        }
    }

    fun play(
        video: WatchVideo,
        queue: List<WatchVideo> = listOf(video),
        start: Int? = null,
        sourcePlaylistId: String? = null,
        stayMinimized: Boolean = false
    ): Boolean {
        cancelDetail()
        if (!PlayerController.pauseForWatch()) {
            detailError = "Leave the active Studio session to start video playback."
            return false
        }
        val resume = store.history.firstOrNull { it.video.id == video.id && !it.finished }?.seconds ?: 0
        pendingQueue = pendingQueue.filterNot { it.id == video.id }
        val playbackQueue = watchPlaybackQueue(video, queue.filter { it.contentKind() != null }, pendingQueue)
        positionSeconds = start ?: resume
        player = WatchRoute.Player(video, positionSeconds, playbackQueue, sourcePlaylistId, ++playbackId)
        relatedFeed.clear()
        minimized = stayMinimized
        return true
    }

    fun playFromQueue(video: WatchVideo, playbackId: Long) {
        val current = player ?: return
        if (current.playbackId != playbackId) return
        val queuedVideo = current.queue.firstOrNull { it.id == video.id } ?: return
        if (sleepTimer.choice == WatchSleepChoice.End) sleepTimer.choose(WatchSleepChoice.Off)
        play(queuedVideo, current.queue, sourcePlaylistId = current.sourcePlaylistId, stayMinimized = minimized)
    }

    fun refreshFollowing(force: Boolean = false) {
        if (!NetworkMonitor.isOnline) {
            followingError = "Connect to the internet to refresh uploads."
            return
        }
        val channels = store.follows.toList().distinctBy(WatchChannel::url)
        val keys = channels.mapTo(mutableSetOf(), WatchChannel::url)
        uploadsByChannel.keys.retainAll(keys)
        followingVideos = sortWatchUploads(uploadsByChannel.values.flatten())
        if (followJob?.isActive == true && keys == followingScanKeys && !force) return
        followJob?.cancel()
        followingScanKeys = keys
        fetchedFollowCount = 0
        refreshingFollows = channels.isNotEmpty()
        followingError = null
        if (channels.isEmpty()) return
        followJob = scope.launch {
            var failed = 0
            try {
                channels.chunked(if (AppSettings.appearance.batterySaver) 2 else 4).forEach { batch ->
                    val results = coroutineScope {
                        batch.map { channel ->
                            async {
                                kotlinx.coroutines.withTimeoutOrNull(23_000L) {
                                    watchRequest { WatchCatalog.browseChannel(channel.url) }.getOrNull()
                                }
                            }
                        }.awaitAll()
                    }
                    batch.zip(results).forEach { (channel, page) ->
                        if (page == null) failed++
                        else {
                            if (page.partial) {
                                failed++
                                uploadsByChannel[channel.url] = sortWatchUploads(
                                    page.videos + uploadsByChannel[channel.url].orEmpty())
                            } else {
                                uploadsByChannel[channel.url] = page.videos
                                store.recordChannelScan(channel, page.videos)
                            }
                        }
                    }
                    fetchedFollowCount += batch.size
                    followingVideos = sortWatchUploads(uploadsByChannel.values.flatten())
                }
                if (failed > 0) followingError = "$failed channel(s) couldn’t fully refresh. Showing available uploads."
            } finally {
                if (followJob == kotlin.coroutines.coroutineContext[Job]) refreshingFollows = false
            }
        }
    }

    fun pauseFeeds(cancelFollowing: Boolean = true) {
        homeFeed.pause()
        asmrFeed.pause()
        if (cancelFollowing) {
            followJob?.cancel()
            refreshingFollows = false
        }
    }

    fun refreshDiscover(force: Boolean = false) = homeFeed.refresh(topic, manual = force)

    fun refreshAsmr(force: Boolean = false) = asmrFeed.refresh(WatchTopic.Asmr, manual = force)

}

internal fun watchPlaybackQueue(
    selected: WatchVideo,
    queue: List<WatchVideo>,
    pending: List<WatchVideo>
): List<WatchVideo> {
    val ordered = (queue + pending).distinctBy { it.id }.take(WATCH_PLAYLIST_LIMIT)
    return if (ordered.any { it.id == selected.id }) {
        ordered.map { if (it.id == selected.id) selected else it }
    } else {
        listOf(selected) + ordered.take(WATCH_PLAYLIST_LIMIT - 1)
    }
}
