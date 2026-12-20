package com.aghielaan22.label

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

internal enum class WatchKind { Music, Podcast, Asmr }

private fun contentPattern(pattern: String) = Regex("\\b(?:$pattern)\\b", RegexOption.IGNORE_CASE)

private val asmr = contentPattern("asmr|autonomous sensory meridian response")
private val podcasts = contentPattern("podcasts?|joe rogan experience|powerfuljre|jre")
private val musicVideo = contentPattern(
    "music video|official lyrics? video|official visuali[sz]er|lyric video|live performance"
)
private val unrelatedFormat = contentPattern(
    "gameplay|walkthrough|unboxing|trailer|tutorial|reaction|how to|music video analysis|behind the scenes"
)
private val ambiguousTitle = contentPattern("review|news")
private val audioOnly = contentPattern("official audio|provided to youtube|full album|audio only")

internal fun watchKind(title: String, creator: String, category: String? = null, duration: Long = 0): WatchKind? {
    if (unrelatedFormat.containsMatchIn(title)) return null
    if (ambiguousTitle.containsMatchIn(title) && !asmr.containsMatchIn(creator) && !podcasts.containsMatchIn(creator)) {
        return null
    }
    if (asmr.containsMatchIn(title) || asmr.containsMatchIn(creator)) return WatchKind.Asmr
    if (podcasts.containsMatchIn(title) || podcasts.containsMatchIn(creator)) return WatchKind.Podcast
    if (audioOnly.containsMatchIn(title) || creator.endsWith(" - Topic", ignoreCase = true)) return null
    if (musicVideo.containsMatchIn(title) || creator.endsWith("VEVO", ignoreCase = true)) return WatchKind.Music
    if (category == null && " - " in title && title.contains("official video", ignoreCase = true)) {
        return WatchKind.Music
    }
    return WatchKind.Music.takeIf { category.equals("Music", ignoreCase = true) && duration in 31..1800 }
}

internal fun WatchVideo.contentKind(): WatchKind? =
    if (deviceUri == null) kind ?: watchKind(title, creator) else null

/** Shortlist from listing metadata and probe a few ambiguous uploads using full stream metadata. */
internal suspend fun eligibleWatchVideos(
    videos: List<WatchVideo>,
    kinds: Set<WatchKind> = WatchKind.entries.toSet(),
    probeLimit: Int = 0
): List<WatchVideo> {
    val candidates = videos.filter { it.deviceUri == null }.distinctBy(WatchVideo::id)
    val known = candidates.count { it.contentKind() in kinds }
    val toProbe = candidates.filter { it.contentKind() == null }.take(probeLimit.coerceAtMost((6 - known).coerceAtLeast(0)))
    val verified = coroutineScope {
        toProbe.map { video ->
            async {
                video.id to withTimeoutOrNull(8_000L) {
                    watchRequest { WatchStreams.kind(video) }.getOrNull()
                }
            }
        }.awaitAll().toMap()
    }
    return candidates.mapNotNull { video ->
        val kind = verified[video.id] ?: video.contentKind()
        video.copy(kind = kind).takeIf { kind in kinds }
    }
}
