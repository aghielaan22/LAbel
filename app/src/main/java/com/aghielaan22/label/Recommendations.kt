package com.aghielaan22.label

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

internal val Song.playbackKey: String
    get() = YouTubeArtworkKey.fromUrl(id) ?: id

private val spaces = Regex("""\s+""")

private fun Song.recordingCredit(): Pair<String, String>? {
    val name = title.trim().lowercase().replace(spaces, " ")
    val credit = artist.removeSuffix(" - Topic").trim().lowercase().replace(spaces, " ")
    return if (name.isBlank() || credit.isBlank()) null else name to credit
}

internal fun uniqueSuggestions(
    songs: List<Song>, alreadyQueued: List<Song> = emptyList(), preferred: Song? = null
): List<Song> {
    val ids = alreadyQueued.map { it.playbackKey }.toMutableSet()
    val credits = alreadyQueued.mapNotNull { it.recordingCredit() }.toMutableSet()
    val preferredCredit = preferred?.recordingCredit()
    return songs.map { song ->
        if (preferred != null && (song.playbackKey == preferred.playbackKey ||
                (preferredCredit != null && song.recordingCredit() == preferredCredit))
        ) preferred else song
    }.filter { song ->
        val credit = song.recordingCredit()
        val key = song.playbackKey
        if (key in ids || (credit != null && credit in credits)) return@filter false
        ids.add(key)
        if (credit != null) credits.add(credit)
        true
    }
}

internal object Recommendations {
    suspend fun radio(seed: Song, discovery: Float, limit: Int): List<Song> {
        val mainKey = seed.playbackKey
        val taste = (StatsRepository.topSeeds(5) + LibraryRepository.likedSongs.take(6))
            .distinctBy { it.playbackKey }
        val recent = HistoryRepository.recentSongs.take(20).map { it.playbackKey }.toSet()
        val favoriteArtists = taste.map { primaryArtistName(it.artist).lowercase() }.toSet()
        val extra = taste.firstOrNull {
            it.playbackKey != mainKey && primaryArtistName(it.artist) != primaryArtistName(seed.artist)
        }
        val seeds = listOfNotNull(seed, extra)
        val pools = coroutineScope {
            seeds.map { source ->
                async(Dispatchers.IO) {
                    try {
                        MusicRepository.getRadio(source)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll()
        }
        val discoveryWeight = discovery.toDouble()
        val candidates = pools.flatMapIndexed { source, songs ->
            songs.mapIndexed { rank, song ->
                val familiar = primaryArtistName(song.artist).lowercase() in favoriteArtists
                val sourceScore = if (source == 0) 25.0 else 16.0
                val artistScore = if (familiar) (0.65 - discoveryWeight) * 23.0 else discoveryWeight * 8.0
                val recentPenalty = if (song.playbackKey in recent) 24.0 else 0.0
                val score = sourceScore - rank * 0.45 + artistScore - recentPenalty
                song to score
            }
        }.sortedByDescending { it.second }
        val counts = mutableMapOf<String, Int>()
        val eligible = uniqueSuggestions(
            candidates.map { it.first }.filterNot { StatsRepository.isDisliked(it.id) },
            alreadyQueued = listOf(seed)
        )
        val diverse = eligible.filter { song ->
            val artist = primaryArtistName(song.artist).lowercase()
            val count = counts.getOrDefault(artist, 0)
            counts[artist] = count + 1
            count < 2
        }
        return (diverse + eligible).distinctBy { it.playbackKey }.take(limit)
    }
}
