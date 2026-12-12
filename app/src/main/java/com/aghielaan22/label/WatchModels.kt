package com.aghielaan22.label

import java.net.URI
import java.util.Locale

internal const val WATCH_PLAYLIST_LIMIT = 500
private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")
private val playlistIdPattern = Regex("[A-Za-z0-9_-]{5,80}")
private val channelIdPattern = Regex("UC[A-Za-z0-9_-]{22}")
private val aliasPattern = Regex("[\\p{L}\\p{M}\\p{N}_.-]{1,100}")
private val linkPattern = Regex("https?://[^\\s<>]+", RegexOption.IGNORE_CASE)
private val youtubeHosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")

internal data class WatchVideo(
    val id: String,
    val title: String,
    val creator: String = "",
    val channelUrl: String? = null,
    val image: String? = null,
    val duration: Long = 0,
    val publishedAt: Long = 0,
    val live: Boolean = false
) {
    val url get() = "https://www.youtube.com/watch?v=$id"
    val thumbnail get() = image ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
}

internal data class WatchChannel(val url: String, val name: String, val image: String? = null)
internal data class WatchPlaylist(
    val id: String,
    val title: String,
    val creator: String,
    val videos: List<WatchVideo>,
    val incomplete: Boolean = false
)
internal data class WatchProgress(
    val video: WatchVideo,
    val seconds: Int,
    val finished: Boolean
)

internal sealed interface WatchLink {
    data class Video(val id: String, val start: Int, val playlistId: String?) : WatchLink
    data class Playlist(val id: String) : WatchLink
    data class Channel(val url: String) : WatchLink
}

internal fun watchLink(input: String): WatchLink? {
    val text = input.trim()
    if (text.length > 8_192) return null
    return linkPattern.findAll(text).firstNotNullOfOrNull { match ->
        parseWatchUrl(match.value.trimEnd('.', ',', ')', ']', '}', '!', '"'))
    }
}

private fun parseWatchUrl(raw: String): WatchLink? {
    val uri = try { URI(raw) } catch (_: Exception) { return null }
    if (uri.port != -1 || uri.userInfo != null) return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    if (host != "youtu.be" && host !in youtubeHosts) return null
    val path = uri.path.orEmpty().split('/').filter(String::isNotEmpty)
    val params = uri.rawQuery.orEmpty().split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
    val first = path.firstOrNull()
    val videoId = when {
        host == "youtu.be" -> path.singleOrNull()
        first == "watch" && path.size == 1 -> params["v"]
        first in setOf("shorts", "live", "embed") && path.size == 2 -> path[1]
        else -> null
    }
    val playlistId = params["list"]?.takeIf(playlistIdPattern::matches)
    if (videoId != null && isWatchVideoId(videoId)) {
        val start = parseWatchTime(params["t"] ?: params["start"] ?: uri.rawFragment?.removePrefix("t="))
        return WatchLink.Video(videoId, start, playlistId)
    }
    if (host == "youtu.be") return null
    if (playlistId != null && first == "playlist" && path.size == 1) return WatchLink.Playlist(playlistId)
    val channelPath = when {
        first == "channel" && path.getOrNull(1)?.matches(channelIdPattern) == true -> "channel/${path[1]}"
        first in setOf("c", "user") && path.getOrNull(1)?.matches(aliasPattern) == true -> "$first/${path[1]}"
        first?.startsWith("@") == true && first.drop(1).matches(aliasPattern) -> first
        else -> return null
    }
    return WatchLink.Channel("https://www.youtube.com/$channelPath")
}

internal fun isWatchVideoId(id: String): Boolean = id.matches(videoIdPattern)

private fun parseWatchTime(input: String?): Int {
    if (input.isNullOrBlank()) return 0
    input.toLongOrNull()?.let { return it.coerceIn(0, 604_800).toInt() }
    val parts = Regex("(?:(\\d{1,3})h)?(?:(\\d{1,4})m)?(?:(\\d{1,5})s)?").matchEntire(input) ?: return 0
    val (_, hours, mins, secs) = parts.groupValues
    return ((hours.toIntOrNull() ?: 0) * 3600 + (mins.toIntOrNull() ?: 0) * 60 +
        (secs.toIntOrNull() ?: 0)).coerceAtMost(604_800)
}

internal fun watchPicks(
    results: List<List<WatchVideo>>,
    watched: Set<String>,
    blocked: Set<String>,
    limit: Int = 24
): List<WatchVideo> {
    if (limit <= 0) return emptyList()
    val seen = HashSet<String>()
    val counts = HashMap<String, Int>()
    val picks = mutableListOf<WatchVideo>()
    val ranks = results.maxOfOrNull { it.size } ?: 0
    for (rank in 0 until ranks) {
        for (group in results) {
            val video = group.getOrNull(rank) ?: continue
            if (video.id in watched || video.id in blocked || video.id in seen) continue
            val creator = video.channelUrl ?: video.creator.lowercase(Locale.ROOT).trim()
            val count = counts.getOrDefault(creator, 0)
            if (creator.isNotBlank() && count >= 3) continue
            counts[creator] = count + 1
            seen.add(video.id)
            picks.add(video)
            if (picks.size >= limit) return picks
        }
    }
    return picks
}
