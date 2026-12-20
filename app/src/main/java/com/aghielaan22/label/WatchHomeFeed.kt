package com.aghielaan22.label

import android.os.SystemClock
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler

internal sealed interface WatchFeedSource {
    data class Related(val video: WatchVideo) : WatchFeedSource
    data class Search(val term: String, val cursor: Page? = null, val artist: String? = null) : WatchFeedSource
    data class Channel(val channel: WatchChannel, val tab: ListLinkHandler? = null, val cursor: Page? = null) : WatchFeedSource
}

private data class FeedPage(val items: List<WatchVideo>, val next: WatchFeedSource? = null)
private data class FeedRequest(val source: WatchFeedSource, val failures: Int = 0)

internal class WatchHomeFeed(private val store: WatchStore, private val scope: CoroutineScope) {
    private var entries by mutableStateOf(emptyList<WatchVideo>())
    private var queue by mutableStateOf(emptyList<FeedRequest>())
    private var seenCursors = emptySet<String>()
    private var job: Job? = null
    private var requestId = 0
    private var rotation = 0
    private var topic = WatchTopic.ForYou
    private var refreshedAt = -1L
    private var sourcesUsed = emptyList<WatchFeedSource>()

    var refreshing by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var needsMoreRetry by mutableStateOf(false)
        private set

    val hasMore get() = queue.isNotEmpty()
    val videos: List<WatchVideo> by derivedStateOf { entries.filter(exclusions()::allows) }

    fun pause() {
        requestId++
        job?.cancel()
        job = null
        refreshing = false
        loadingMore = false
    }

    fun reset() {
        pause()
        entries = emptyList()
        queue = emptyList()
        seenCursors = emptySet()
        refreshedAt = -1L
        sourcesUsed = emptyList()
        error = null
        needsMoreRetry = false
    }

    fun refresh(topic: WatchTopic, manual: Boolean) {
        if (!NetworkMonitor.isOnline) {
            if (manual) error = "Connect to the internet to refresh recommendations."
            return
        }
        if (!manual && AppSettings.appearance.batterySaver) return
        if (!manual && job?.isActive == true) return
        val nextRotation = if (manual && entries.isNotEmpty()) rotation + 1 else rotation
        val planned = sources(topic, nextRotation)
        val now = SystemClock.elapsedRealtime()
        if (!manual && planned == sourcesUsed && refreshedAt >= 0L && now - refreshedAt < 15 * 60_000L) return
        val resume = if (manual) queue.firstOrNull {
            it.source.continuationKey() != null && it.source.firstPage() in planned
        } else null
        pause()
        this.topic = topic
        rotation = nextRotation
        val firstRequests = planned.map(::FeedRequest)
        val requests = if (resume != null) firstRequests.take(2) + resume + firstRequests.drop(2) else firstRequests
        request(requests, fresh = true, plan = planned)
    }

    fun loadMore(retry: Boolean = false) {
        if (!NetworkMonitor.isOnline || !hasMore || job?.isActive == true || (needsMoreRetry && !retry)) return
        request(if (retry) queue.map { it.copy(failures = 0) } else queue, fresh = false)
    }

    private fun sources(topic: WatchTopic, rotation: Int): List<WatchFeedSource> {
        val hidden = exclusions()
        val channels = if (topic == WatchTopic.Asmr) store.asmrFollows else store.follows
        val followed = channels.filter { watchChannelKey(it.url, it.name) !in store.hiddenCreators }
            .takeIf { WatchPreferences.showFollowing }.orEmpty()
        val artists = if (topic == WatchTopic.Asmr) emptyList() else {
            (HistoryRepository.recentSongs + LibraryRepository.likedSongs).map(Song::artist)
        }
        return watchFeedSources(topic, store.history, store.liked, store.saved, followed, hidden, rotation, artists)
    }

    private fun exclusions() = WatchFeedExclusions(
        watched = store.history.asSequence().filter { it.finished || it.seconds >= 15 }.map { it.video.id }.toSet(),
        hiddenVideos = store.hidden.toSet(),
        hiddenCreators = store.hiddenCreators.toSet(),
        allowLive = WatchPreferences.showLive
    )

    private fun request(initial: List<FeedRequest>, fresh: Boolean, plan: List<WatchFeedSource> = emptyList()) {
        val id = ++requestId
        refreshing = fresh
        loadingMore = !fresh
        needsMoreRetry = false
        error = null
        val previous = entries
        val alreadySeen = previous.mapTo(mutableSetOf()) { it.id }
        val cursorKeys = (if (fresh) emptySet() else seenCursors).toMutableSet()
        val pending = ArrayDeque(initial)
        val found = mutableListOf<WatchVideo>()
        val repeats = mutableListOf<WatchVideo>()
        val filter = exclusions()
        val kinds = topic.kinds
        val batchSize = if (AppSettings.appearance.batterySaver) 2 else 3
        job = scope.launch {
            try {
                // A page may contain only Shorts, watched clips or duplicates. Try the next few sources.
                var successfulPages = 0
                var failures = 0
                var rounds = 0
                val retryLater = mutableListOf<FeedRequest>()
                while (pending.isNotEmpty() && found.size < 8 && rounds < 3) {
                    val batch = List(minOf(batchSize, pending.size)) { pending.removeFirst() }
                    val results = coroutineScope {
                        batch.map { request ->
                            async {
                                withTimeoutOrNull(16_000L) {
                                    watchRequest {
                                        val page = loadWatchFeedSource(request.source)
                                        page.copy(items = eligibleWatchVideos(page.items.filter(filter::allows), kinds,
                                            probeLimit = if (request.source is WatchFeedSource.Search) 2 else 1))
                                    }.getOrNull()
                                }
                            }
                        }.awaitAll()
                    }
                    ensureActive()
                    val groups = mutableListOf<List<WatchVideo>>()
                    batch.zip(results).forEach { (request, result) ->
                        if (result == null) {
                            failures++
                            retryLater.add(request.copy(failures = request.failures + 1))
                        } else {
                            successfulPages++
                            groups.add(result.items.filter(filter::allows))
                            request.source.continuationKey()?.let(cursorKeys::add)
                            result.next?.takeUnless { it.continuationKey() in cursorKeys }
                                ?.let { pending.addLast(FeedRequest(it)) }
                        }
                    }
                    val mixed = mixWatchFeed(groups, (if (fresh) found else previous.takeLast(8) + found))
                    mixed.forEach { video ->
                        if (alreadySeen.add(video.id)) found.add(video)
                        else if (fresh) repeats.add(video)
                    }
                    rounds++
                }
                ensureActive()
                if (id != requestId) return@launch
                if (successfulPages == 0 && fresh) {
                    error = "Recommendations couldn’t refresh. Pull down to try again."
                    if (previous.isEmpty()) queue = initial
                    needsMoreRetry = previous.isEmpty() && queue.isNotEmpty()
                    return@launch
                }
                // Retry a flaky source once across successful batches, but retain it if all requests failed.
                pending.addAll(retryLater.filter { it.failures < 2 || successfulPages == 0 })
                queue = pending.toList()
                seenCursors = cursorKeys
                if (fresh) {
                    val refreshed = found + repeats
                    entries = if (refreshed.isEmpty()) previous else (refreshed + previous).distinctBy { it.id }
                    sourcesUsed = plan
                    refreshedAt = SystemClock.elapsedRealtime()
                    if (found.isEmpty() && previous.isNotEmpty() && queue.isEmpty()) {
                        error = "You’re caught up. Pull down later for more picks."
                    }
                } else {
                    entries = previous + found
                }
                needsMoreRetry = queue.isNotEmpty() && found.isEmpty() && (!fresh || entries.isEmpty())
                if (needsMoreRetry && failures > 0) error = "Some sources couldn’t load."
            } finally {
                if (id == requestId) {
                    job = null
                    refreshing = false
                    loadingMore = false
                }
            }
        }
    }
}

private suspend fun loadWatchFeedSource(source: WatchFeedSource): FeedPage = when (source) {
    is WatchFeedSource.Related -> FeedPage(WatchStreams.details(source.video)?.related.orEmpty())
    is WatchFeedSource.Search -> {
        val page = WatchCatalog.search(source.term, WatchFilter.Videos, source.cursor)
        val videos = page.items.filterIsInstance<WatchResult.Video>().map { it.item }
        FeedPage(videos.filter { source.artist == null || matchesWatchArtist(source.artist, it) },
            page.next?.takeIf(Page::isValid)?.let { source.copy(cursor = it) })
    }
    is WatchFeedSource.Channel -> {
        val tab = source.tab
        val cursor = source.cursor
        if (tab != null && cursor != null) {
            val page = WatchCatalog.channelMore(tab, cursor)
            FeedPage(page.items, page.next?.takeIf(Page::isValid)?.let { source.copy(cursor = it) })
        } else {
            val channel = WatchCatalog.channel(source.channel.url)
            val next = channel.videos.next?.takeIf { channel.tab != null && Page.isValid(it) }
            FeedPage(channel.videos.items, next?.let { source.copy(tab = channel.tab, cursor = it) })
        }
    }
}

internal fun WatchFeedSource.continuationKey(): String? {
    val (source, page) = when (this) {
        is WatchFeedSource.Search -> "search:$term" to cursor
        is WatchFeedSource.Channel -> "channel:${channel.url}" to cursor
        is WatchFeedSource.Related -> return null
    }
    return page?.let { "$source:${it.url}:${it.id}:${it.ids}:${it.body?.contentHashCode()}" }
}

private fun WatchFeedSource.firstPage(): WatchFeedSource = when (this) {
    is WatchFeedSource.Search -> copy(cursor = null)
    is WatchFeedSource.Channel -> copy(tab = null, cursor = null)
    is WatchFeedSource.Related -> this
}
