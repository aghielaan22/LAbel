package com.aghielaan22.label

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.Page

internal fun watchPageKey(page: Page) = "${page.url}:${page.id}:${page.ids}:${page.body?.contentHashCode()}"

internal fun uploadCursorKey(cursor: WatchUploadCursor) = "${cursor.tab.url}:${watchPageKey(cursor.page)}"

internal fun sortWatchUploads(videos: List<WatchVideo>) = videos
    .sortedByDescending(WatchVideo::publishedAt).distinctBy(WatchVideo::id)

internal fun rankRelatedWatchVideos(
    videos: List<WatchVideo>, current: WatchVideo, liked: List<WatchVideo>
): List<WatchVideo> {
    val affinity = liked.asSequence().filter { it.contentKind() == current.contentKind() }
        .map(WatchVideo::creatorKey).filter(String::isNotBlank).take(40).groupingBy { it }.eachCount()
    return videos.sortedByDescending { video ->
        val creator = video.creatorKey()
        (affinity[creator] ?: 0).coerceAtMost(3) +
            if (creator.isNotBlank() && creator == current.creatorKey()) 3 else 0
    }
}

internal class WatchRelatedFeed(private val store: WatchStore, private val scope: CoroutineScope) {
    private data class Search(val term: String, val cursor: Page? = null)
    private var id: Long? = null
    private var job: Job? = null
    private var pending = emptyList<Search>()
    private var seen = emptySet<String>()
    private var current: WatchVideo? = null
    private var allowed = emptySet<WatchKind>()
    private var initial = emptyList<WatchVideo>()
    private var initialLoaded = false
    var videos by mutableStateOf(emptyList<WatchVideo>())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set

    fun videosFor(playbackId: Long) = videos.takeIf { id == playbackId }.orEmpty()

    fun pause() {
        job?.cancel()
        job = null
        loading = false
    }

    fun clear() {
        pause()
        id = null
        current = null
        pending = emptyList()
        seen = emptySet()
        initial = emptyList()
        initialLoaded = false
        hasMore = false
        error = false
        videos = emptyList()
    }

    fun start(playbackId: Long, video: WatchVideo, details: WatchVideoDetails) {
        if (id == playbackId) {
            if (!initialLoaded || videos.isEmpty() && hasMore) more()
            return
        }
        pause()
        id = playbackId
        current = video.copy(kind = details.kind)
        allowed = setOf(details.kind)
        initial = details.related
        initialLoaded = false
        val creator = details.musicTrack?.song?.artist ?: details.channel?.name ?: video.creator
        val subject = video.title.substringBefore(" (").substringBefore(" [").take(96)
        val suffix = when (details.kind) {
            WatchKind.Music -> "official music video live session"
            WatchKind.Podcast -> "podcast full episode"
            WatchKind.Asmr -> "ASMR sleep relaxation"
        }
        val likedCreators = store.liked.filter { it.contentKind() == details.kind }
            .map(WatchVideo::creator).filter(String::isNotBlank).distinct().take(3)
        val terms = (listOf(creator, subject) + likedCreators).filter(String::isNotBlank).distinct()
        pending = terms.map { Search("${it.take(96)} $suffix") }
        seen = emptySet()
        videos = emptyList()
        hasMore = true
        more()
    }

    private fun allowedVideo(video: WatchVideo): Boolean =
        video.id != current?.id && video.id !in store.hidden &&
            store.history.none { it.video.id == video.id && it.finished } &&
            video.creatorKey() !in store.hiddenCreators && (WatchPreferences.showLive || !video.live)

    fun more() {
        val anchor = current ?: return
        if (!hasMore || job?.isActive == true) return
        error = false
        loading = true
        job = scope.launch {
            try {
                val existingIds = videos.mapTo(HashSet(), WatchVideo::id)
                val found = mutableListOf<WatchVideo>()
                fun collect(rows: List<WatchVideo>) {
                    found.addAll(rows.filter { existingIds.add(it.id) })
                }
                if (!initialLoaded) {
                    collect(eligibleWatchVideos(initial.filter(::allowedVideo), allowed, probeLimit = 5))
                    initialLoaded = true
                    initial = emptyList()
                }
                // Empty and duplicate-only pages are common. Yield after a few pages so the UI can retry.
                val requests = pending.toMutableList()
                var failures = 0
                var steps = 0
                while (requests.isNotEmpty() && found.size < 8 && steps++ < 3) {
                    val request = requests.removeAt(0)
                    val page = withTimeoutOrNull(15_000L) {
                        watchRequest { WatchCatalog.search(request.term, WatchFilter.Videos, request.cursor) }.getOrNull()
                    }
                    if (page == null) {
                        requests.add(request)
                        failures++
                    } else {
                        val items = page.items.filterIsInstance<WatchResult.Video>().map(WatchResult.Video::item)
                        collect(eligibleWatchVideos(items.filter(::allowedVideo), allowed, probeLimit = 2))
                        page.next?.takeIf(Page::isValid)?.let { next ->
                            val key = "${request.term}:${watchPageKey(next)}"
                            if (key !in seen) {
                                seen += key
                                requests.add(request.copy(cursor = next))
                            }
                        }
                    }
                    pending = requests.toList()
                }
                videos = videos + mixWatchFeed(listOf(rankRelatedWatchVideos(found, anchor, store.liked)), videos)
                hasMore = pending.isNotEmpty()
                error = hasMore && found.isEmpty() && failures > 0
            } finally {
                if (job == kotlin.coroutines.coroutineContext[Job]) loading = false
            }
        }
    }
}
