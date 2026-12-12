package com.aghielaan22.label

import android.app.Application
import android.os.SystemClock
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
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler

internal enum class WatchTab(val label: String) {
    Discover("Home"), Search("Search"), Following("Following"), Library("Library")
}

internal sealed interface WatchRoute {
    data class Player(
        val video: WatchVideo,
        val start: Int,
        val queue: List<WatchVideo>,
        val sourcePlaylistId: String?
    ) : WatchRoute
    data class Channel(
        val channel: WatchChannel,
        val videos: List<WatchVideo>,
        val next: Page?,
        val tab: ListLinkHandler?
    ) : WatchRoute
    data class Playlist(val playlist: WatchPlaylist) : WatchRoute
}

internal class WatchViewModel(application: Application) : AndroidViewModel(application) {
    val watch = WatchState(WatchStore(application), viewModelScope)
}

internal class WatchState(val store: WatchStore, private val scope: CoroutineScope) {
    var tab by mutableStateOf(WatchTab.Discover)
        private set
    private val routes = mutableStateListOf<WatchRoute>()
    val route get() = routes.lastOrNull()
    var busy by mutableStateOf(false)
        private set
    var detailError by mutableStateOf<String?>(null)
        private set
    private var detailJob: Job? = null

    var query by mutableStateOf("")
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
    private var followKey = emptyList<String>()
    private var followPageSucceeded = false

    private var rawPicks by mutableStateOf(emptyList<List<WatchVideo>>())
    val picks: List<WatchVideo> get() = watchPicks(
        rawPicks, store.history.mapTo(HashSet()) { it.video.id }, store.hidden.toSet()
    )
    var refreshingPicks by mutableStateOf(false)
        private set
    var picksError by mutableStateOf<String?>(null)
        private set
    private var picksJob: Job? = null
    private var lastPicks = -1L
    private var lastSeeds = emptyList<String>()

    fun select(tab: WatchTab) {
        closeRoutes()
        this.tab = tab
    }

    fun back(): Boolean {
        if (busy || detailError != null) {
            cancelDetail()
            return true
        }
        if (routes.isEmpty()) return false
        cancelDetail()
        routes.removeAt(routes.lastIndex)
        return true
    }

    fun closeVideo() {
        if (route is WatchRoute.Player) {
            cancelDetail()
            routes.removeAt(routes.lastIndex)
        }
    }

    fun closeRoutes() {
        cancelDetail()
        routes.clear()
    }

    private fun cancelDetail() {
        detailJob?.cancel()
        busy = false
        detailError = null
    }

    fun search(kind: WatchFilter = filter) {
        filter = kind
        val input = query.trim()
        if (input.isEmpty()) {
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
            openLink(link)
            return
        }
        activeQuery = input.take(200)
        searchResults = emptyList()
        searchPage = null
        searched = true
        loadSearch(false)
    }

    fun moreSearch() {
        if (searchPage != null && !searching) loadSearch(true)
    }

    private fun loadSearch(more: Boolean) {
        searchJob?.cancel()
        searching = true
        searchError = null
        val cursor = if (more) searchPage else null
        val term = activeQuery
        val kind = filter
        searchJob = scope.launch {
            watchRequest { WatchCatalog.search(term, kind, cursor) }.onSuccess { page ->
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
            is WatchLink.Video -> {
                val matching = store.saved.firstOrNull { it.id == link.id }
                    ?: store.history.firstOrNull { it.video.id == link.id }?.video
                val initial = WatchVideo(link.id, "YouTube video")
                play(matching ?: initial, start = link.start.takeIf { it > 0 }, sourcePlaylistId = link.playlistId)
                val player = route as? WatchRoute.Player ?: return
                if (matching != null) return
                detailJob = scope.launch {
                    watchRequest { WatchCatalog.video(link.id) }.onSuccess { video ->
                        if (routes.lastOrNull() == player) {
                            routes[routes.lastIndex] = player.copy(video = video, queue = listOf(video))
                        }
                    }
                }
            }
        }
    }

    fun openChannel(url: String) = loadDetail("This channel couldn’t load.") {
        val data = WatchCatalog.channel(url)
        routes.add(WatchRoute.Channel(data.channel, data.videos.items, data.videos.next, data.tab))
    }

    fun moreChannel(current: WatchRoute.Channel) {
        val page = current.next ?: return
        val tab = current.tab ?: return
        loadDetail("More uploads couldn’t load.") {
            val data = WatchCatalog.channelMore(tab, page)
            if (route == current) {
                routes[routes.lastIndex] = current.copy(
                    videos = (current.videos + data.items).distinctBy { it.id },
                    next = data.next?.takeUnless { it == page }
                )
            }
        }
    }

    fun openPlaylist(id: String) {
        cancelDetail()
        val local = store.playlists.firstOrNull { it.id == id }
        if (local != null) routes.add(WatchRoute.Playlist(local))
        else loadDetail("This playlist has no available videos or couldn’t load.") {
            routes.add(WatchRoute.Playlist(WatchCatalog.playlist(id)))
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
        sourcePlaylistId: String? = null
    ) {
        cancelDetail()
        if (!PlayerController.pauseForWatch()) {
            detailError = "Leave the active Studio session to start video playback."
            return
        }
        val resume = store.history.firstOrNull { it.video.id == video.id && !it.finished }?.seconds ?: 0
        if (route is WatchRoute.Player) routes.removeAt(routes.lastIndex)
        routes.add(WatchRoute.Player(video, start ?: resume, queue, sourcePlaylistId))
    }

    fun refreshFollowing(force: Boolean = false, more: Boolean = false) {
        if (!NetworkMonitor.isOnline) {
            followingError = "Connect to the internet to refresh uploads."
            return
        }
        val channels = store.follows.toList()
        val key = channels.map(WatchChannel::url)
        if (!force && !more && key == followKey && (followPageSucceeded || refreshingFollows)) return
        followJob?.cancel()
        val reset = key != followKey
        followKey = key
        if (reset) {
            followingVideos = emptyList()
            fetchedFollowCount = 0
            followPageSucceeded = false
        }
        val size = if (AppSettings.batterySaver) 4 else 10
        val start = if (more) fetchedFollowCount else 0
        val targetCount = if (more) start + size else maxOf(size, fetchedFollowCount)
        val batch = channels.drop(start).take(targetCount - start)
        refreshingFollows = batch.isNotEmpty()
        followingError = null
        if (batch.isEmpty()) return
        followJob = scope.launch {
            val results = coroutineScope {
                batch.map { channel -> async { watchRequest { WatchCatalog.uploads(channel) } } }.awaitAll()
            }
            if (results.any { it.isSuccess }) {
                val received = results.flatMap { it.getOrDefault(emptyList()) }
                val refreshed = batch.zip(results).filter { it.second.isSuccess }.mapTo(HashSet()) { it.first.url }
                followingVideos = (received + followingVideos.filterNot { it.channelUrl in refreshed })
                    .distinctBy { it.id }.sortedByDescending { it.publishedAt }
                fetchedFollowCount = minOf(channels.size, targetCount)
                followPageSucceeded = true
            }
            if (results.any { it.isFailure }) {
                followingError = "Some channels couldn’t refresh. You can retry without losing the feed."
            }
            refreshingFollows = false
        }
    }

    fun pauseFeeds() {
        picksJob?.cancel()
        followJob?.cancel()
        refreshingPicks = false
        refreshingFollows = false
    }

    fun refreshDiscover(force: Boolean = false) {
        if (!NetworkMonitor.isOnline) {
            if (force) picksError = "Connect to the internet to refresh picks."
            return
        }
        val saver = AppSettings.batterySaver
        if (!force && saver) return
        val follows = store.follows.take(if (saver) 1 else 2)
        val videos = (store.history.map { it.video } + store.saved)
            .filterNot { it.id in store.hidden }
            .distinctBy { it.id }.take(5)
        val music = (LibraryRepository.likedSongs.take(8) + HistoryRepository.recentSongs.take(8))
            .map { it.artist.removeSuffix(" - Topic").trim() }
            .firstOrNull { it.isNotEmpty() && it != "Unknown artist" }
        val subject = videos.firstOrNull()?.title?.takeUnless { it == "YouTube video" }
            ?.split(Regex("[|–—]"))?.firstOrNull()?.trim()?.take(85)
        val musicQuery = music?.let { "$it live session" } ?: "indie live studio sessions"
        val queries = listOfNotNull(subject, musicQuery).distinct().take(if (saver) 1 else 2)
        val seedKey = follows.map(WatchChannel::url) + queries
        val now = SystemClock.elapsedRealtime()
        if (!force && seedKey == lastSeeds && lastPicks >= 0 && now - lastPicks < 15 * 60_000) return
        if (picksJob?.isActive == true && !force) return
        picksJob?.cancel()
        refreshingPicks = true
        picksError = null
        picksJob = scope.launch {
            val groups = coroutineScope {
                val channelResults = follows.map { channel ->
                    async { watchRequest { WatchCatalog.uploads(channel) } }
                }
                val searchResults = queries.map { text ->
                    async {
                        watchRequest {
                            WatchCatalog.search(text, WatchFilter.Videos).items
                                .filterIsInstance<WatchResult.Video>().map { it.item }
                        }
                    }
                }
                (channelResults + searchResults).awaitAll()
            }
            if (groups.any { it.isSuccess }) {
                rawPicks = groups.mapNotNull { it.getOrNull() }
                lastSeeds = seedKey
                lastPicks = SystemClock.elapsedRealtime()
            } else {
                picksError = "Picks couldn’t refresh. Try again when you’re online."
            }
            refreshingPicks = false
        }
    }
}
