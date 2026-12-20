package com.aghielaan22.label

import androidx.core.text.HtmlCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.ContentAvailability
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException

internal enum class WatchFilter(val label: String, val topic: WatchTopic? = null) {
    Videos("All"),
    Music("Music videos", WatchTopic.Music),
    Podcasts("Podcasts", WatchTopic.Podcasts),
    Asmr("ASMR", WatchTopic.Asmr),
    Channels("Channels");

    val filter get() = if (this == Channels) YoutubeSearchQueryHandlerFactory.CHANNELS
        else YoutubeSearchQueryHandlerFactory.VIDEOS

    fun searchTerm(query: String) = when (this) {
        Music -> "$query official music video"
        Podcasts -> "$query podcast"
        Asmr -> "$query ASMR"
        else -> query
    }
}

internal sealed interface WatchResult {
    val key: String
    data class Video(val item: WatchVideo) : WatchResult { override val key get() = item.id }
    data class Channel(val item: WatchChannel, val asmr: Boolean = false) : WatchResult {
        override val key get() = item.url
    }
}

internal data class WatchPage<T>(val items: List<T>, val next: Page? = null)
internal data class WatchChannelPage(
    val channel: WatchChannel,
    val videos: WatchPage<WatchVideo>,
    val tab: ListLinkHandler?
)

internal data class WatchUploadCursor(val tab: ListLinkHandler, val page: Page)
internal data class WatchUploadPage(
    val channel: WatchChannel,
    val videos: List<WatchVideo>,
    val cursors: List<WatchUploadCursor>,
    val partial: Boolean
)

internal data class WatchVideoDetails(
    val description: String,
    val views: Long,
    val channel: WatchChannel?,
    val related: List<WatchVideo>,
    val musicTrack: WatchMusicTrack?,
    val kind: WatchKind
)

internal data class WatchComment(val id: String, val author: String, val text: String, val date: String, val likes: String)
internal data class WatchComments(
    val items: List<WatchComment>,
    val next: Page?,
    val disabled: Boolean = false
)

internal object WatchCatalog {
    private val requests = Semaphore(4)

    private val service get() = MusicRepository.catalogService

    suspend fun search(query: String, filter: WatchFilter, page: Page? = null): WatchPage<WatchResult> =
        request {
            val handler = service.searchQHFactory.fromQuery(filter.searchTerm(query), listOf(filter.filter), "")
            if (page == null) {
                val info = SearchInfo.getInfo(service, handler)
                if (info.relatedItems.isEmpty() && info.errors.isNotEmpty()) throw IOException("Search unavailable")
                WatchPage(info.relatedItems.mapNotNull(::result).distinctBy { it.key }, info.nextPage)
            } else {
                val info = SearchInfo.getMoreItems(service, handler, page)
                WatchPage(info.items.mapNotNull(::result).distinctBy { it.key }, info.nextPage)
            }
        }

    fun details(info: StreamInfo, kind: WatchKind): WatchVideoDetails {
        val channel = (info.uploaderUrl?.let(::watchLink) as? WatchLink.Channel)?.let {
            WatchChannel(it.url, info.uploaderName.orEmpty().ifBlank { "YouTube channel" }, info.uploaderAvatars.orEmpty().lastOrNull()?.url)
        }
        return WatchVideoDetails(
            plainText(info.description, 16_000), info.viewCount, channel,
            videos(info.relatedItems.orEmpty()).filterNot { it.id == info.id }.take(24), musicTrack(info).takeIf { kind == WatchKind.Music }, kind
        )
    }

    private fun musicTrack(info: StreamInfo): WatchMusicTrack? {
        if (info.streamType != StreamType.VIDEO_STREAM || info.duration !in 31L..900L) return null
        val uploader = info.uploaderName.orEmpty().trim()
        val topicChannel = uploader.endsWith(" - Topic")
        if (!topicChannel && !info.category.equals("Music", ignoreCase = true)) return null
        val title = info.name.orEmpty().trim()
        val split = if (topicChannel) emptyList() else title.split(Regex("\\s+[-–—]\\s+"), limit = 2)
        val artist = if (split.size == 2) split.first().trim() else uploader.removeSuffix(" - Topic")
        val track = trackTitleForMatch(if (split.size == 2) split.last() else title)
        if (artist.isBlank() || track.isBlank()) return null
        return WatchMusicTrack(Song(info.url, track, artist), info.duration * 1_000L)
    }

    suspend fun comments(video: WatchVideo, page: Page? = null): WatchComments = request {
        if (page == null) {
            val info = CommentsInfo.getInfo(service, video.url)
            if (info.relatedItems.isEmpty() && info.errors.isNotEmpty() && !info.isCommentsDisabled) {
                throw IOException("Comments unavailable")
            }
            WatchComments(info.relatedItems.mapNotNull(::comment), info.nextPage, info.isCommentsDisabled)
        } else {
            val more = CommentsInfo.getMoreItems(service, video.url, page)
            WatchComments(more.items.mapNotNull(::comment), more.nextPage?.takeUnless { it == page })
        }
    }

    private fun comment(item: CommentsInfoItem): WatchComment? {
        val id = item.commentId?.takeIf(String::isNotBlank) ?: return null
        val text = plainText(item.commentText, 5_000)
        if (text.isBlank()) return null
        return WatchComment(id, item.uploaderName.orEmpty(), text, item.textualUploadDate.orEmpty(),
            item.textualLikeCount.orEmpty().takeUnless { it == "0" }.orEmpty())
    }

    private fun plainText(description: Description?, maxLength: Int): String {
        val raw = description?.content.orEmpty()
        return (if (description?.type == Description.HTML) {
            HtmlCompat.fromHtml(raw.take(maxLength * 2), HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
        } else raw).trim().take(maxLength)
    }

    suspend fun channel(url: String): WatchChannelPage = request { loadChannel(url) }

    suspend fun channelMore(tab: ListLinkHandler, page: Page): WatchPage<WatchVideo> = request {
        val next = ChannelTabInfo.getMoreItems(service, tab, page)
        WatchPage(videos(next.items), next.nextPage)
    }

    suspend fun browseChannel(url: String): WatchUploadPage = request {
        require(watchLink(url) is WatchLink.Channel)
        val info = ChannelInfo.getInfo(service, url)
        val channel = catalogChannel(info, url)
        val tabs = info.tabs.filter { tab ->
            tab.contentFilters.any { it in setOf(ChannelTabs.VIDEOS, ChannelTabs.TRACKS, ChannelTabs.LIVESTREAMS) }
        }.distinctBy { it.url to it.contentFilters }
        val pages = tabs.mapNotNull { tab ->
            try {
                val data = ChannelTabInfo.getInfo(service, tab)
                if (data.relatedItems.isEmpty() && data.errors.isNotEmpty()) null
                else videos(data.relatedItems) to data.nextPage?.takeIf(Page::isValid)?.let { WatchUploadCursor(tab, it) }
            } catch (_: IOException) {
                null
            } catch (_: org.schabi.newpipe.extractor.exceptions.ExtractionException) {
                null
            }
        }
        if (pages.isEmpty() && tabs.isNotEmpty()) throw IOException("Uploads unavailable")
        WatchUploadPage(channel, sortWatchUploads(pages.flatMap { it.first }.map { it.withChannel(channel) }),
            pages.mapNotNull { it.second }, partial = pages.size < tabs.size)
    }

    suspend fun browseMore(channel: WatchChannel, cursor: WatchUploadCursor): Pair<List<WatchVideo>, WatchUploadCursor?> {
        val more = channelMore(cursor.tab, cursor.page)
        val next = more.next?.takeIf { Page.isValid(it) && watchPageKey(it) != watchPageKey(cursor.page) }
        return more.items.map { it.withChannel(channel) } to next?.let { cursor.copy(page = it) }
    }

    private fun WatchVideo.withChannel(channel: WatchChannel) =
        copy(creator = creator.ifBlank { channel.name }, channelUrl = channel.url)


    suspend fun playlist(id: String): WatchPlaylist = request {
        val url = "https://www.youtube.com/playlist?list=$id"
        require(watchLink(url) is WatchLink.Playlist)
        val info = PlaylistInfo.getInfo(service, url)
        val list = videos(info.relatedItems).associateByTo(LinkedHashMap(), WatchVideo::id)
        var next = info.nextPage
        var pages = 0
        while (next != null && list.size < WATCH_PLAYLIST_LIMIT && pages < 20) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val previous = next
            val batch = try {
                PlaylistInfo.getMoreItems(service, url, previous)
            } catch (_: IOException) {
                break
            } catch (_: org.schabi.newpipe.extractor.exceptions.ExtractionException) {
                break
            }
            videos(batch.items).forEach { list.putIfAbsent(it.id, it) }
            next = batch.nextPage
            if (next == previous) break
            pages++
        }
        if (list.isEmpty()) throw IOException("No public videos")
        WatchPlaylist(
            id, info.name.orEmpty().ifBlank { "YouTube playlist" }, info.uploaderName.orEmpty(),
            list.values.take(WATCH_PLAYLIST_LIMIT), next != null || list.size > WATCH_PLAYLIST_LIMIT
        )
    }

    private fun loadChannel(url: String): WatchChannelPage {
        require(watchLink(url) is WatchLink.Channel)
        val info = ChannelInfo.getInfo(service, url)
        val channel = catalogChannel(info, url)
        val tab = info.tabs.firstOrNull { ChannelTabs.VIDEOS in it.contentFilters }
            ?: info.tabs.firstOrNull { ChannelTabs.TRACKS in it.contentFilters }
            ?: info.tabs.firstOrNull { ChannelTabs.LIVESTREAMS in it.contentFilters }
        val page = if (tab != null) {
            val data = ChannelTabInfo.getInfo(service, tab)
            if (data.relatedItems.isEmpty() && data.errors.isNotEmpty()) throw IOException("Uploads unavailable")
            WatchPage(videos(data.relatedItems), data.nextPage)
        } else {
            WatchPage(emptyList())
        }
        return WatchChannelPage(channel, page, tab)
    }

    private fun catalogChannel(info: ChannelInfo, fallback: String): WatchChannel {
        val canonical = (watchLink("https://www.youtube.com/channel/${info.id}") as? WatchLink.Channel)?.url
            ?: fallback
        return WatchChannel(canonical, info.name.orEmpty().ifBlank { "YouTube channel" },
            info.avatars.lastOrNull()?.url)
    }

    private fun result(item: InfoItem): WatchResult? = when (item) {
        is StreamInfoItem -> toVideo(item)?.let { WatchResult.Video(it) }
        is ChannelInfoItem -> (watchLink(item.url) as? WatchLink.Channel)?.let {
            WatchResult.Channel(WatchChannel(it.url, item.name.orEmpty(), item.thumbnails.lastOrNull()?.url))
        }
        else -> null
    }

    private fun videos(items: List<InfoItem>): List<WatchVideo> =
        items.filterIsInstance<StreamInfoItem>().mapNotNull(::toVideo).distinctBy { it.id }

    private fun toVideo(item: StreamInfoItem): WatchVideo? {
        if (item.isShortFormContent) return null
        if (item.contentAvailability !in setOf(ContentAvailability.AVAILABLE, ContentAvailability.UNKNOWN)) return null
        val id = (watchLink(item.url) as? WatchLink.Video)?.id ?: return null
        return WatchVideo(
            id = id,
            title = item.name.orEmpty().ifBlank { "YouTube video" },
            creator = item.uploaderName.orEmpty(),
            channelUrl = item.uploaderUrl?.let { (watchLink(it) as? WatchLink.Channel)?.url },
            image = item.thumbnails.lastOrNull()?.url,
            duration = item.duration,
            publishedAt = item.uploadDate?.instant?.toEpochMilli() ?: 0,
            live = item.streamType == StreamType.LIVE_STREAM
        )
    }

    private suspend fun <T> request(block: () -> T): T =
        requests.withPermit { runInterruptible(Dispatchers.IO, block) }
}

internal suspend fun <T> watchRequest(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (failure: CancellationException) {
    throw failure
} catch (failure: Exception) {
    Result.failure(failure)
}
