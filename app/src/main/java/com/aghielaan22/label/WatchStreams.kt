package com.aghielaan22.label

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.ContentAvailability
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo

internal class WatchShortsException : Exception("Shorts are hidden in LAbel Watch.")
internal class WatchRestrictedException : Exception("This video requires access from YouTube.")

internal class WatchOutOfScopeException : Exception("This upload is outside Watch’s music video, podcast and ASMR catalog.")

internal data class WatchStream(
    val url: String,
    val id: String,
    val height: Int,
    val audioUrl: String? = null,
    val audioId: String? = null,
    val adaptive: Boolean = false,
    val languageTracks: List<MediaItem.SubtitleConfiguration> = emptyList()
) {
    val label get() = if (height > 0) "${height}p" else "Auto"
}

internal object WatchStreams {
    private data class Media(val streams: List<WatchStream>, val details: WatchVideoDetails?, val video: WatchVideo)
    private data class Cached(val expires: Long, val media: Media)
    private val requests = Semaphore(2)
    private val mutex = Mutex()
    private val videoLocks = List(16) { Mutex() }
    private val cache = LinkedHashMap<String, Cached>(16, 0.75f, true)

    suspend fun resolve(video: WatchVideo, refresh: Boolean = false): List<WatchStream> {
        if (video.deviceUri != null) throw WatchOutOfScopeException()
        return load(video.id, video.url, refresh).streams
    }

    suspend fun verifiedVideo(video: WatchVideo): WatchVideo = load(video.id, video.url, refresh = false).video

    suspend fun kind(video: WatchVideo): WatchKind = checkNotNull(verifiedVideo(video).kind)

    suspend fun resolveWithKind(video: WatchVideo, refresh: Boolean): Pair<WatchKind, List<WatchStream>> {
        if (video.deviceUri != null) throw WatchOutOfScopeException()
        val result = load(video.id, video.url, refresh)
        return checkNotNull(result.video.kind) to result.streams
    }

    suspend fun details(video: WatchVideo): WatchVideoDetails? {
        if (video.deviceUri != null) return null
        return load(video.id, video.url, refresh = false).details
    }

    private suspend fun load(id: String, url: String, refresh: Boolean): Media {
        suspend fun cached(): Media? = mutex.withLock {
            cache[id]?.takeIf { !refresh && it.expires > SystemClock.elapsedRealtime() }?.media
        }
        cached()?.let { return it }
        val lock = videoLocks[Math.floorMod(id.hashCode(), videoLocks.size)]
        return lock.withLock {
            cached()?.let { return@withLock it }
            val media = requests.withPermit { runInterruptible(Dispatchers.IO) { extract(url) } }
            val urls = media.streams.flatMap { listOfNotNull(it.url, it.audioUrl) }
            val remaining = urls.mapNotNull {
                Uri.parse(it).getQueryParameter("expire")?.toLongOrNull()?.let { expiry ->
                    (expiry - System.currentTimeMillis() / 1000 - 90) * 1000
                }
            }.minOrNull()?.coerceIn(0L, 10 * 60_000L) ?: if (urls.isEmpty()) 20_000L else 4 * 60_000L
            mutex.withLock {
                cache[id] = Cached(SystemClock.elapsedRealtime() + remaining, media)
                if (cache.size > 16) cache.remove(cache.keys.first())
            }
            media
        }
    }

    private fun extract(url: String): Media {
        val info = StreamInfo.getInfo(MusicRepository.catalogService, url)
        if (info.isShortFormContent) throw WatchShortsException()
        if (info.contentAvailability in setOf(ContentAvailability.PAID, ContentAvailability.MEMBERSHIP, ContentAvailability.UPCOMING)) {
            throw WatchRestrictedException()
        }
        val kind = watchKind(info.name.orEmpty(), info.uploaderName.orEmpty(), info.category.orEmpty(), info.duration)
            ?: throw WatchOutOfScopeException()
        val details = runCatching { WatchCatalog.details(info, kind) }.getOrNull()
        val video = WatchVideo(
            info.id, info.name.orEmpty().ifBlank { "YouTube video" }, info.uploaderName.orEmpty(),
            (info.uploaderUrl?.let(::watchLink) as? WatchLink.Channel)?.url,
            info.thumbnails.orEmpty().lastOrNull()?.url, info.duration,
            info.uploadDate?.instant?.toEpochMilli() ?: 0,
            live = info.streamType == org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM,
            kind = kind
        )
        val captions = info.subtitles.orEmpty().filter { it.isUrl && it.content.startsWith("https://") }
            .mapNotNull {
                val mime = when (it.format) {
                    MediaFormat.VTT -> MimeTypes.TEXT_VTT
                    MediaFormat.TTML -> MimeTypes.APPLICATION_TTML
                    MediaFormat.SRT -> MimeTypes.APPLICATION_SUBRIP
                    else -> return@mapNotNull null
                }
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.content)).setMimeType(mime)
                    .setLanguage(it.languageTag).build()
            }
        val hls = info.hlsUrl?.takeIf { it.startsWith("https://") }?.let {
            WatchStream(it, "hls", 0, adaptive = true, languageTracks = captions)
        }
        if (hls != null && info.streamType == org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM) {
            return Media(listOf(hls), details, video)
        }
        val audio = info.audioStreams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.startsWith("https://")
        }.maxWithOrNull(compareBy<AudioStream> {
            when (it.audioTrackType) {
                AudioTrackType.ORIGINAL -> 2
                null -> 1
                else -> 0
            }
        }.thenBy { it.averageBitrate })
        val direct = info.videoStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .filter { it.content.startsWith("https://") }.map { WatchStream(it.content, it.id, it.height, languageTracks = captions) }
        val paired = if (audio == null) emptyList() else info.videoOnlyStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.startsWith("https://") }
            .sortedBy { if (it.format == MediaFormat.MPEG_4) 0 else 1 }
            .map { WatchStream(it.content, it.id, it.height, audio.content, "${audio.id}:${audio.audioTrackId.orEmpty()}", languageTracks = captions) }
        val progressive = (direct + paired).filter { it.height > 0 }.distinctBy { it.height }.sortedBy { it.height }
        return Media(progressive + listOfNotNull(hls), details, video)
    }
}

internal fun selectWatchHeight(heights: List<Int>, target: Int): Int? =
    heights.filter { it in 1..target }.maxOrNull() ?: heights.filter { it > 0 }.minOrNull()

internal fun selectWatchStream(
    streams: List<WatchStream>,
    target: Int,
    unavailable: Set<String> = emptySet()
): WatchStream? {
    val available = streams.filterNot { it.id in unavailable }
    val adaptive = available.firstOrNull { it.adaptive }
    if (target == Int.MAX_VALUE && adaptive != null) return adaptive

    val height = selectWatchHeight(available.map(WatchStream::height), target)
    // If every fixed stream exceeds a manual cap, an adaptive manifest may have lower variants.
    if (adaptive != null && (height == null || height > target)) return adaptive
    return available.firstOrNull { it.height == height } ?: available.firstOrNull()
}

@OptIn(UnstableApi::class)
internal object WatchVideoCache {
    private var cache: SimpleCache? = null
    private var size = -1

    @Synchronized
    private fun get(context: Context, limitMiB: Int): SimpleCache? {
        if (cache != null && size == limitMiB) return cache
        cache?.release()
        cache = null
        size = limitMiB
        if (limitMiB <= 0) return null
        return try {
            SimpleCache(
                context.cacheDir.resolve("watch_video"),
                LeastRecentlyUsedCacheEvictor(limitMiB.toLong() * 1024 * 1024),
                StandaloneDatabaseProvider(context)
            ).also { cache = it }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun factory(context: Context): DataSource.Factory = withContext(Dispatchers.IO) {
        val upstream = DefaultDataSource.Factory(context, DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(10_000).setReadTimeoutMs(15_000))
        val disk = get(context, WatchPreferences.cacheMiB) ?: return@withContext upstream
        CacheDataSource.Factory().setCache(disk).setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        synchronized(this@WatchVideoCache) {
            val folder = context.cacheDir.resolve("watch_video")
            val disk = cache
            if (disk != null) disk.keys.toList().forEach { disk.removeResource(it) }
            else SimpleCache.delete(folder, StandaloneDatabaseProvider(context))
        }
    }

    suspend fun bytes(context: Context): Long = withContext(Dispatchers.IO) {
        synchronized(this@WatchVideoCache) {
            cache?.cacheSpace ?: context.cacheDir.resolve("watch_video").walkTopDown()
                .filter { it.extension == "exo" }.sumOf { it.length() }
        }
    }
}

@OptIn(UnstableApi::class)
internal fun watchMediaSource(context: Context, video: WatchVideo, stream: WatchStream, upstream: DataSource.Factory): MediaSource {
    val factory = if (stream.adaptive || video.deviceUri != null) DefaultMediaSourceFactory(context)
        else DefaultMediaSourceFactory(upstream)
    factory.setLoadErrorHandlingPolicy(object : DefaultLoadErrorHandlingPolicy(2) {
        override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val status = (info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode
            return if (status == 401 || status == 403 || status == 410) C.TIME_UNSET
            else super.getRetryDelayMsFor(info)
        }
    })
    val visual = MediaItem.Builder().setMediaId(video.id).setUri(stream.url)
        .setSubtitleConfigurations(stream.languageTracks)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(video.title).setArtist(video.creator)
            .setArtworkUri(video.thumbnail?.let(Uri::parse)).build())
    if (stream.adaptive) visual.setMimeType(MimeTypes.APPLICATION_M3U8)
    else if (video.deviceUri == null) visual.setCustomCacheKey("${video.id}:video:${stream.id}")
    val source = factory.createMediaSource(visual.build())
    val audio = stream.audioUrl ?: return source
    val audioItem = MediaItem.Builder().setUri(audio).setCustomCacheKey("${video.id}:audio:${stream.audioId}").build()
    return MergingMediaSource(source, factory.createMediaSource(audioItem))
}
