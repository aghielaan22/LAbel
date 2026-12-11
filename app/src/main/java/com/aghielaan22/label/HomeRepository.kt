package com.aghielaan22.label

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeSection(val title: String, val songs: List<Song>)

internal enum class HomeMood(val label: String, val searches: List<Pair<String, String>>) {
    All("For you", emptyList()),
    Relax("Relax", listOf("Wind down" to "soft chill acoustic songs", "Soft instrumentals" to "calm instrumental music")),
    Energize("Energize", listOf("Get moving" to "high energy workout music", "Turn it up" to "upbeat dance hits")),
    Focus("Focus", listOf("Deep focus" to "lofi focus instrumentals", "Piano for focus" to "minimal instrumental piano")),
    FeelGood("Feel good", listOf("Good moods" to "uplifting feel good songs", "Sunny sounds" to "happy upbeat indie pop")),
    Night("Late night", listOf("After hours" to "late night mellow r&b", "Night drive" to "night drive synthwave"))
}


object HomeRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Shelf title to search query. Add your own favorites here!
    private val shelfPool = listOf(
        "Trending now" to "trending songs",
        "Chill vibes" to "chill songs",
        "Workout" to "workout songs",
        "Throwback hits" to "throwback hits",
        "Focus" to "focus music",
        "Feel-good" to "feel good songs",
        "Late night" to "late night songs",
        "Road trip" to "road trip songs",
        "Acoustic" to "acoustic songs",
        "Party" to "party songs",
        "Hip-hop" to "hip hop hits",
        "Pop hits" to "pop hits",
        "R&B" to "r&b songs",
        "Rock classics" to "rock classics",
        "Indie" to "indie songs",
        "Dance" to "dance hits"
    )

    val sections = mutableStateListOf<HomeSection>()

    var isLoading by mutableStateOf(false)
        private set

    internal var mood by mutableStateOf(HomeMood.All)
        private set

    private var loadJob: Job? = null
    private var loadGeneration = 0
    private val shelvesByMood = mutableMapOf<HomeMood, List<HomeSection>>()

    internal fun selectMood(value: HomeMood) {
        if (mood == value) return
        mood = value
        requestLoad()
    }

    fun requestLoad(force: Boolean = false) {
        val selected = mood
        val generation = ++loadGeneration
        loadJob?.cancel()
        val cached = shelvesByMood[selected]
        sections.clear()
        if (!force && cached != null) {
            sections.addAll(cached)
            isLoading = false
            return
        }
        loadJob = scope.launch { load(selected, generation) }
    }

    private suspend fun load(selected: HomeMood, generation: Int) {
        isLoading = true
        try {
            if (selected == HomeMood.All) {
                addMadeForYou()
                addTopArtistShelf()
                val played = HistoryRepository.recentSongs.take(5).randomOrNull()
                val liked = LibraryRepository.likedSongs.filter { it.id != played?.id }.randomOrNull()
                played?.let { addSimilarShelf("Because you played ${it.title}", it) }
                liked?.let { addSimilarShelf("Because you liked ${it.title}", it) }
            }
            val choices = if (selected == HomeMood.All) {
                listOf(shelfPool.first()) + shelfPool.drop(1).shuffled().take(3)
            } else selected.searches
            val seen = sections.flatMap { it.songs }.map { it.playbackKey }.toMutableSet()
            for ((title, query) in choices) {
                try {
                    val songs = withContext(Dispatchers.IO) { MusicRepository.searchSongs(query) }
                        .asSequence()
                        .filterNot { StatsRepository.isDisliked(it.id) }
                        .filter { seen.add(it.playbackKey) }
                        .take(15)
                        .toList()
                    if (songs.isNotEmpty()) sections.add(HomeSection(title, songs))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Each shelf can load independently.
                }
            }
            if (sections.isNotEmpty()) shelvesByMood[selected] = sections.toList()
        } finally {
            if (generation == loadGeneration) isLoading = false
        }
    }

    /** A mix of songs similar to your three favorites. */
    private suspend fun addMadeForYou() {
        val seeds = StatsRepository.topSeeds(3)
        if (seeds.isEmpty()) return

        val pool = mutableListOf<Song>()
        for (seed in seeds) {
            try {
                pool += withContext(Dispatchers.IO) { MusicRepository.getRadio(seed) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Carry on with the other seeds
            }
        }
        val mix = pool
            .distinctBy { it.playbackKey }
            .filterNot { StatsRepository.isDisliked(it.id) }
            .shuffled()
            .take(20)
        if (mix.isNotEmpty()) sections.add(HomeSection("Made for you", mix))
    }

    private suspend fun addTopArtistShelf() {
        val artist = StatsRepository.topArtists(3).randomOrNull() ?: return
        try {
            val details = withContext(Dispatchers.IO) {
                MusicRepository.getArtistDetails(artist.name)
            }
            val songs = details.songs
                .filterNot { StatsRepository.isDisliked(it.id) }
                .take(15)
            if (songs.isNotEmpty()) sections.add(HomeSection("More from ${artist.name}", songs))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Skip this shelf if it fails
        }
    }

    private suspend fun addSimilarShelf(title: String, seed: Song) {
        try {
            val similar = withContext(Dispatchers.IO) {
                MusicRepository.getRadio(seed)
            }.filterNot { StatsRepository.isDisliked(it.id) }.take(15)
            if (similar.isNotEmpty()) sections.add(HomeSection(title, similar))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Skip this shelf if it fails
        }
    }
}