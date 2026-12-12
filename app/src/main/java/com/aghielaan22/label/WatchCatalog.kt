package com.aghielaan22.label

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.feed.FeedInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.ContentAvailability
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.IOException
import java.util.concurrent.TimeUnit

internal enum class WatchFilter(val label: String, val filter: String) {
    Videos("Videos", YoutubeSearchQueryHandlerFactory.VIDEOS),
    Channels("Channels", YoutubeSearchQueryHandlerFactory.CHANNELS),
    Playlists("Playlists", YoutubeSearchQueryHandlerFactory.PLAYLISTS)
}

internal sealed interface WatchResult {
    val key: String
    data class Video(val item: WatchVideo) : WatchResult { override val key get() = item.id }
    data class Channel(val item: WatchChannel) : WatchResult { override val key get() = item.url }
    data class Playlist(val id: String, val title: String, val creator: String, val image: String?) :
        WatchResult { override val key get() = id }
}

internal data class WatchPage<T>(val items: List<T>, val next: Page? = null)
internal data class WatchChannelPage(
    val channel: WatchChannel,
    val videos: WatchPage<WatchVideo>,
    val tab: ListLinkHandler?
)

internal object WatchCatalog {
    private val requests = Semaphore(4)
    private val metadata = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()

    private val service get() = MusicRepository.catalogService

    suspend fun search(query: String, filter: WatchFilter, page: Page? = null): WatchPage<WatchResult> =
        request {
            val handler = service.searchQHFactory.fromQuery(query, listOf(filter.filter), "")
            if (page == null) {
                val info = SearchInfo.getInfo(service, handler)
                if (info.relatedItems.isEmpty() && info.errors.isNotEmpty()) throw IOException("Search unavailable")
                WatchPage(info.relatedItems.mapNotNull(::result).distinctBy { it.key }, info.nextPage)
            } else {
                val info = SearchInfo.getMoreItems(service, handler, page)
                WatchPage(info.items.mapNotNull(::result).distinctBy { it.key }, info.nextPage)
            }
        }

    suspend fun video(id: String): WatchVideo = request {
        require(isWatchVideoId(id))
        val video = WatchVideo(id, "YouTube video")
        val url = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("url", video.url).addQueryParameter("format", "json").build()
        metadata.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return@use video
            val json = JSONObject(response.body.string())
            video.copy(
                title = json.optString("title").ifBlank { video.title },
                creator = json.optString("author_name"),
                channelUrl = (watchLink(json.optString("author_url")) as? WatchLink.Channel)?.url
            )
        }
    }

    suspend fun channel(url: String): WatchChannelPage = request { loadChannel(url) }

    suspend fun channelMore(tab: ListLinkHandler, page: Page): WatchPage<WatchVideo> = request {
        val next = ChannelTabInfo.getMoreItems(service, tab, page)
        WatchPage(videos(next.items), next.nextPage)
    }

    suspend fun uploads(channel: WatchChannel): List<WatchVideo> = request {
        val feed = try {
            videos(FeedInfo.getInfo(service, channel.url).relatedItems)
        } catch (_: IOException) {
            emptyList()
        } catch (_: org.schabi.newpipe.extractor.exceptions.ExtractionException) {
            emptyList()
        }
        val recent = feed.ifEmpty { loadChannel(channel.url).videos.items }
        recent.take(10).map { it.copy(creator = channel.name, channelUrl = channel.url) }
    }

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
        val canonical = (watchLink("https://www.youtube.com/channel/${info.id}") as? WatchLink.Channel)?.url
            ?: url
        val channel = WatchChannel(canonical, info.name.orEmpty().ifBlank { "YouTube channel" },
            info.avatars.lastOrNull()?.url)
        val tab = info.tabs.firstOrNull { ChannelTabs.VIDEOS in it.contentFilters }
            ?: info.tabs.firstOrNull { ChannelTabs.TRACKS in it.contentFilters }
            ?: info.tabs.firstOrNull { ChannelTabs.LIVESTREAMS in it.contentFilters }
            ?: info.tabs.firstOrNull { ChannelTabs.SHORTS in it.contentFilters }
        val page = if (tab != null) {
            val data = ChannelTabInfo.getInfo(service, tab)
            if (data.relatedItems.isEmpty() && data.errors.isNotEmpty()) throw IOException("Uploads unavailable")
            WatchPage(videos(data.relatedItems), data.nextPage)
        } else {
            WatchPage(emptyList())
        }
        return WatchChannelPage(channel, page, tab)
    }

    private fun result(item: InfoItem): WatchResult? = when (item) {
        is StreamInfoItem -> toVideo(item)?.let { WatchResult.Video(it) }
        is ChannelInfoItem -> (watchLink(item.url) as? WatchLink.Channel)?.let {
            WatchResult.Channel(WatchChannel(it.url, item.name.orEmpty(), item.thumbnails.lastOrNull()?.url))
        }
        is PlaylistInfoItem -> (watchLink(item.url) as? WatchLink.Playlist)?.let {
            WatchResult.Playlist(it.id, item.name.orEmpty(), item.uploaderName.orEmpty(),
                item.thumbnails.lastOrNull()?.url)
        }
        else -> null
    }

    private fun videos(items: List<InfoItem>): List<WatchVideo> =
        items.filterIsInstance<StreamInfoItem>().mapNotNull(::toVideo).distinctBy { it.id }

    private fun toVideo(item: StreamInfoItem): WatchVideo? {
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
