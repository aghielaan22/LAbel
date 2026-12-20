package com.aghielaan22.label

import java.text.Normalizer
import java.util.Locale

internal fun watchChannelKey(url: String?, creator: String): String =
    creator.trim().lowercase(Locale.ROOT).removeSuffix(" - topic").trim()
        .ifBlank { url.orEmpty().lowercase(Locale.ROOT) }.take(300)

internal fun WatchVideo.creatorKey() = watchChannelKey(channelUrl, creator)

private val watchNameMarks = Regex("\\p{M}+")
private val watchNameSeparators = Regex("[^\\p{L}\\p{N}]+")
private fun watchSearchName(value: String) = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(watchNameMarks, "").replace(watchNameSeparators, " ").trim()

internal fun matchesWatchArtist(artist: String, video: WatchVideo): Boolean {
    val name = watchSearchName(artist)
    return name.isNotEmpty() && listOf(video.creator, video.title).any { " $name " in " ${watchSearchName(it)} " }
}

internal data class WatchFeedExclusions(
    val watched: Set<String> = emptySet(),
    val hiddenVideos: Set<String> = emptySet(),
    val hiddenCreators: Set<String> = emptySet(),
    val allowLive: Boolean = true
) {
    fun permitsSource(video: WatchVideo): Boolean =
        video.deviceUri == null && video.id !in hiddenVideos && video.creatorKey() !in hiddenCreators &&
            (allowLive || !video.live)

    fun allows(video: WatchVideo): Boolean = video.id !in watched && permitsSource(video)
}

/** Alternates sources while delaying familiar creators when there are other candidates to show. */
internal fun mixWatchFeed(groups: List<List<WatchVideo>>, recent: List<WatchVideo>): List<WatchVideo> {
    val ranked = interleaveWatchSources(groups).distinctBy(WatchVideo::id).toMutableList()
    val latestCreators = ArrayDeque(recent.takeLast(8).map(WatchVideo::creatorKey))
    val mixed = ArrayList<WatchVideo>(ranked.size)
    while (ranked.isNotEmpty()) {
        val next = ranked.indexOfFirst { video ->
            val creator = video.creatorKey()
            creator.isBlank() || latestCreators.count { it == creator } < 2
        }.coerceAtLeast(0)
        val video = ranked.removeAt(next)
        mixed.add(video)
        latestCreators.addLast(video.creatorKey())
        if (latestCreators.size > 8) latestCreators.removeFirst()
    }
    return mixed
}

internal fun watchFeedSources(
    topic: WatchTopic,
    history: List<WatchProgress>,
    liked: List<WatchVideo>,
    saved: List<WatchVideo>,
    followed: List<WatchChannel>,
    excluded: WatchFeedExclusions,
    rotation: Int,
    musicArtists: List<String> = emptyList()
): List<WatchFeedSource> {
    val artists = musicArtists.map { it.replace(Regex("\\s+"), " ").trim().take(80) }
        .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
        .distinctBy { watchChannelKey(null, it) }.take(8).rotated(rotation)
    val music = WatchKind.Music in topic.kinds
    val podcasts = WatchKind.Podcast in topic.kinds
    val personalized = artists.flatMap { artist ->
        listOfNotNull(
            "$artist official music video".takeIf { music },
            "$artist full interview music podcast".takeIf { podcasts }
        ).let { if (podcasts && Math.floorMod(rotation, 2) == 1) it.reversed() else it }
            .map { WatchFeedSource.Search(it, artist = artist) }
    }
    val discovery = when (topic) {
        WatchTopic.ForYou -> listOf("recent official music videos", "full music artist interview podcast", "live music performances official video")
        WatchTopic.Music -> listOf("recent official music videos", "independent artist official music videos", "live music performances official video")
        WatchTopic.Podcasts -> listOf("full music artist interview podcast", "music production podcast full episode", "artist songwriting podcast full episode")
        WatchTopic.Asmr -> listOf("ASMR soft spoken sleep", "ASMR gentle tapping no talking", "ASMR personal attention relaxation")
    }.rotated(rotation).map { WatchFeedSource.Search(it) }

    val watched = history.filter { progress ->
        val duration = progress.video.duration
        val minimum = if (duration > 0) (duration / 3).coerceIn(15, 90) else 25L
        progress.finished || progress.seconds >= minimum
    }.map(WatchProgress::video)

    val seenCreators = mutableMapOf<String, Int>()
    val anchors = interleaveWatchSources(listOf(liked.take(24), watched.take(35), saved.take(10)))
        .distinctBy(WatchVideo::id)
        .filter { excluded.permitsSource(it) && it.contentKind() in topic.kinds }
        .filter { video ->
            val creator = video.creatorKey()
            if (creator.isBlank()) true else {
                val count = seenCreators.getOrDefault(creator, 0)
                if (count < 2) seenCreators[creator] = count + 1
                count < 2
            }
        }
        .rotated(rotation).take(18).map { WatchFeedSource.Related(it) }
    val subscriptions = followed.distinctBy(WatchChannel::url).rotated(rotation).take(16).map { WatchFeedSource.Channel(it) }
    val watchSearches = anchors.mapNotNull { source ->
        val video = source.video
        val channel = video.creator.trim().take(80).takeIf(String::isNotBlank) ?: return@mapNotNull null
        val suffix = when (video.contentKind()) {
            WatchKind.Music -> "official music video live performance"
            WatchKind.Podcast -> "podcast full episode"
            WatchKind.Asmr -> "ASMR sleep relaxation"
            null -> return@mapNotNull null
        }
        WatchFeedSource.Search("$channel $suffix")
    }.distinct()
    val likedIds = liked.mapTo(hashSetOf(), WatchVideo::id)
    val (likedAnchors, otherAnchors) = anchors.partition { it.video.id in likedIds }
    val matched = interleaveWatchSources(listOf(likedAnchors, personalized, otherAnchors, subscriptions, watchSearches))
    return matched.ifEmpty { discovery }
}

private fun <T> interleaveWatchSources(groups: List<List<T>>): List<T> = buildList {
    val rows = groups.maxOfOrNull { it.size } ?: 0
    repeat(rows) { index -> groups.forEach { it.getOrNull(index)?.let(::add) } }
}

private fun <T> List<T>.rotated(step: Int): List<T> {
    if (isEmpty()) return this
    val pivot = Math.floorMod(step, size)
    return drop(pivot) + take(pivot)
}
