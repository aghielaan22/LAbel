package com.aghielaan22.label

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class HomeSection(
    val title: String, val songs: List<Song>, val detail: String? = null,
    val reasons: Map<String, String> = emptyMap()
)

internal enum class IndieDiscoveryMode(val label: String) {
    Familiar("Closer to my taste"), Adventurous("Surprise me")
}

internal enum class HomeMood(val label: String, val shelf: String, val search: String, val second: String) {
    All("For you", "", "", ""),
    Relax("Relax", "Wind down", "mellow acoustic indie songs", "soft soul acoustic songs"),
    Energize("Energize", "Get moving", "upbeat dance pop tracks", "high energy indie rock songs"),
    Focus("Focus", "Deep focus", "instrumental lo fi beats tracks", "ambient instrumental piano track"),
    FeelGood("Feel good", "Good moods", "uplifting indie pop songs", "feel good soul tracks"),
    Night("Late night", "After hours", "mellow alternative r&b songs", "dream pop night drive songs")
}

object HomeRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private const val cacheMs = 15 * 60 * 1_000L
    private data class Cached(val at: Long, val sections: List<HomeSection>)

    private val cache = mutableMapOf<HomeMood, Cached>()
    private val requestSlots = Semaphore(4)
    private var request: Job? = null
    private var generation = 0
    var sections by mutableStateOf<List<HomeSection>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    internal var mood by mutableStateOf(HomeMood.All)
        private set

    private var discoveryPrefs: android.content.SharedPreferences? = null
    private var hiddenIndieArtists = emptySet<String>()
    private var favoredIndieArtists = emptySet<String>()
    internal var indieMode by mutableStateOf(IndieDiscoveryMode.Familiar)
        private set

    internal fun init(context: android.content.Context) {
        if (discoveryPrefs != null) return
        val prefs = context.applicationContext.getSharedPreferences("indie_discovery", android.content.Context.MODE_PRIVATE)
        discoveryPrefs = prefs
        indieMode = IndieDiscoveryMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: indieMode
        hiddenIndieArtists = prefs.getStringSet("hidden", emptySet()).orEmpty().toSet()
        favoredIndieArtists = prefs.getStringSet("favored", emptySet()).orEmpty().toSet()
    }

    internal fun selectIndieMode(mode: IndieDiscoveryMode) {
        if (indieMode == mode) return
        indieMode = mode
        discoveryPrefs?.edit()?.putString("mode", mode.name)?.apply()
        requestLoad(force = true)
    }

    internal fun tuneIndie(song: Song, hide: Boolean) {
        val artist = artistKey(song.artist)
        if (artist.isBlank()) return
        if (hide) {
            hiddenIndieArtists = hiddenIndieArtists + artist
            favoredIndieArtists = favoredIndieArtists - artist
            sections = sections.map { section ->
                if (section.title == "Indie discovery") section.copy(songs = section.songs.filterNot { artistKey(it.artist) == artist })
                else section
            }
            cache[HomeMood.All]?.let { cache[HomeMood.All] = it.copy(sections = sections) }
        } else favoredIndieArtists = favoredIndieArtists + artist
        discoveryPrefs?.edit()?.putStringSet("hidden", hiddenIndieArtists)
            ?.putStringSet("favored", favoredIndieArtists)?.apply()
        requestLoad(force = true)
    }

    internal fun selectMood(value: HomeMood) {
        if (mood == value) return
        mood = value
        requestLoad()
    }

    fun requestLoad(force: Boolean = false) {
        val selected = mood
        val revision = ++generation
        request?.cancel()
        val saved = cache[selected]
        sections = saved?.sections ?: initialShelves(selected)
        val fresh = saved != null && SystemClock.elapsedRealtime() - saved.at < cacheMs
        isLoading = force || !fresh
        if (!isLoading) return
        request = scope.launch {
            try {
                val taste = (StatsRepository.topSeeds(6) + LibraryRepository.likedSongs.take(10) +
                    HistoryRepository.recentSongs.take(10)).distinctBy { it.playbackKey }
                val seeds = taste.distinctBy { artistKey(it.artist) }.take(3)
                val history = StatsRepository.topSeeds(50) + HistoryRepository.recentSongs.take(30)
                val played = history.map { it.playbackKey }.toSet()
                val knownArtists = (history + taste).map { artistKey(it.artist) }.toSet()
                val recent = HistoryRepository.recentSongs.take(20).map { it.playbackKey }.toSet()
                val next = if (selected == HomeMood.All) forYou(seeds, played, recent, knownArtists) else forMood(selected, seeds, recent)
                if (revision != generation || next.isEmpty()) return@launch

                // Keep a usable cached shelf when only one upstream request succeeds during refresh.
                val shelves = if (selected == HomeMood.All) {
                    val cachedTop = saved?.sections.orEmpty()
                    val made = next.firstOrNull { it.title == "Made for you" }
                        ?: cachedTop.firstOrNull { it.title == "Made for you" }
                    val indie = next.firstOrNull { it.title == "Indie discovery" }
                        ?: cachedTop.firstOrNull { it.title == "Indie discovery" }
                    listOfNotNull(made, indie) + next.filter { it.title != "Made for you" && it.title != "Indie discovery" }
                } else next
                sections = shelves
                cache[selected] = Cached(SystemClock.elapsedRealtime(), shelves)
            } finally {
                if (revision == generation) isLoading = false
            }
        }
    }

    private fun initialShelves(selected: HomeMood): List<HomeSection> =
        if (selected == HomeMood.All) {
            listOf(
                HomeSection("Made for you", (StatsRepository.topSeeds(8) + moodDefaults.values.flatten())
                    .distinctBy { it.playbackKey }.take(9)),
                HomeSection("Indie discovery", indieDefaults.filterNot { artistKey(it.artist) in hiddenIndieArtists }, "Explore independent music")
            )
        } else listOf(HomeSection(selected.shelf, moodDefaults[selected].orEmpty()))

    private suspend fun forYou(
        seeds: List<Song>, played: Set<String>, recent: Set<String>, knownArtists: Set<String>
    ): List<HomeSection> =
        coroutineScope {
            val radio = seeds.map { seed -> async { tracks { MusicRepository.getRadio(seed) } } }
            val trends = async { search("new music tracks indie pop songs") }
            val pools = radio.awaitAll()
            val neighbors = pools.interleave()
            val indie = async { indieDiscovery(seeds, neighbors, played, knownArtists) }
            val made = ordered(neighbors, recent, emptySet(), limit = 14)
                .ifEmpty { ordered(seeds + moodDefaults.values.flatten(), recent, emptySet(), limit = 14) }
            val discovery = indie.await()
            val latest = ordered(trends.await(), recent, emptySet(), limit = 12)
            listOfNotNull(
                made.shelf("Made for you", if (seeds.isEmpty()) null else "Inspired by your listening"),
                discovery.first.takeIf { it.isNotEmpty() }?.let { songs -> HomeSection("Indie discovery", songs, when {
                    seeds.isEmpty() -> "Explore independent music"
                    indieMode == IndieDiscoveryMode.Adventurous -> "Unfamiliar artists across several indie scenes"
                    else -> "Inspired by your listening"
                }, discovery.second) },
                seeds.firstOrNull()?.let { seed ->
                    ordered(pools.firstOrNull().orEmpty(), recent, emptySet(), limit = 10).shelf("Because you played ${seed.title}")
                },
                latest.shelf("Explore more")
            )
        }

    private suspend fun forMood(mood: HomeMood, seeds: List<Song>, recent: Set<String>): List<HomeSection> =
        coroutineScope {
            val anchor = seeds.map { artistKey(it.artist) }.filter { it.isNotBlank() }.distinct().take(2)
            val personal = async {
                anchor.map { artist -> async { search("$artist ${mood.search}", artist) } }.awaitAll().interleave()
            }
            val primary = async { search(mood.search) }
            val alternate = async { search(mood.second) }
            val favorites = anchor.toSet()
            val blended = listOf(personal.await(), primary.await(), alternate.await()).interleave() +
                moodDefaults[mood].orEmpty()
            val first = ordered(blended, recent, favorites, limit = 12)
            val more = ordered(
                alternate.await() + blended, recent, emptySet(), limit = 12, exclude = first
            )
            listOfNotNull(
                first.shelf(mood.shelf, if (anchor.isEmpty()) null else "Selected for your ${mood.label.lowercase()} mix"),
                more.shelf("More for ${mood.label.lowercase()}")
            )
        }

    private suspend fun indieDiscovery(
        seeds: List<Song>, neighbors: List<Song>, played: Set<String>, knownArtists: Set<String>
    ): Pair<List<Song>, Map<String, String>> =
        coroutineScope {
            val taste = seeds.map { artistKey(it.artist) }.toSet()
            val radioRanks = neighbors.map { artistKey(it.artist) }.distinct()
            val rotation = (System.currentTimeMillis() / 86_400_000L).toInt()
            val sceneOffset = rotation % indieScenes.size
            val rotatedScenes = indieScenes.drop(sceneOffset) + indieScenes.take(sceneOffset)
            val adventurous = indieMode == IndieDiscoveryMode.Adventurous
            val best = rotatedScenes.sortedByDescending { scene ->
                scene.artists.fold(0) { score, candidate ->
                    val key = artistKey(candidate)
                    val rank = radioRanks.indexOf(key)
                    val seedBonus = if (key in taste) 20 else 0
                    val neighborBonus = if (rank >= 0) (10 - rank / 4).coerceAtLeast(2) else 0
                    val feedback = if (key in favoredIndieArtists) 25 else 0
                    val familiar = if (key in knownArtists) 3 else 0
                    score + feedback + if (adventurous) neighborBonus / 2 - familiar else seedBonus + neighborBonus
                }
            }
            // Spread the picks across nearby scenes so one artist cannot dominate the shelf.
            val picks = best.take(3).map { scene ->
                scene.artists.filterNot { artistKey(it) in hiddenIndieArtists }.sortedWith(
                    compareBy<String> { artistKey(it) in knownArtists }
                        .thenBy { (scene.artists.indexOf(it) + rotation) % scene.artists.size }
                ).take(2)
            }.interleave().take(6)
            val discovered = picks.map { artist ->
                async { search("$artist official audio", artist).take(3) }
            }.awaitAll().interleave()
            val credited = indieScenes.flatMap { it.artists }.map(::artistKey).toSet()
            val pool = (discovered + neighbors.filter { artistKey(it.artist) in credited } + indieDefaults)
                .filterNot { artistKey(it.artist) in hiddenIndieArtists }
            val newArtists = pool.map { artistKey(it.artist) }.toSet() - knownArtists
            val ordered = ordered(pool, played, newArtists, limit = 14)
            val reasons = ordered.associate { song ->
                val artist = artistKey(song.artist)
                val reason = when {
                    artist in favoredIndieArtists -> "You asked for more from this artist’s scene."
                    artist in radioRanks -> "This artist appeared in a mix based on your listening."
                    adventurous && artist in newArtists -> "An artist you haven’t played from the indie scene rotation."
                    else -> "From one of the indie scenes featured on this shelf."
                }
                song.id to reason
            }
            ordered to reasons
        }

    private suspend fun search(query: String, artist: String? = null) =
        tracks { MusicRepository.searchDiscoverySongs(query, artist) }

    private suspend fun tracks(load: () -> List<Song>): List<Song> = try {
        requestSlots.withPermit { runInterruptible(Dispatchers.IO) { load() } }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private fun ordered(
        songs: List<Song>, recent: Set<String>, favorites: Set<String>,
        limit: Int, exclude: List<Song> = emptyList()
    ): List<Song> {
        val eligible = uniqueSuggestions(
            songs.filterNot { StatsRepository.isDisliked(it.id) }, alreadyQueued = exclude
        ).sortedByDescending {
            (if (it.playbackKey in recent) -3 else 0) + if (artistKey(it.artist) in favorites) 2 else 0
        }
        val counts = mutableMapOf<String, Int>()
        return eligible.filter { song ->
            val artist = artistKey(song.artist)
            val count = counts.getOrDefault(artist, 0)
            counts[artist] = count + 1
            count < 2
        }.take(limit)
    }
}

internal fun artistKey(value: String): String = primaryArtistName(value).lowercase()

private fun <T> List<List<T>>.interleave(): List<T> =
    (0 until (maxOfOrNull { it.size } ?: 0)).flatMap { index -> mapNotNull { it.getOrNull(index) } }

private fun List<Song>.shelf(title: String, detail: String? = null) =
    takeIf { it.isNotEmpty() }?.let { HomeSection(title, it, detail) }

private data class IndieScene(val artists: List<String>)

private val indieScenes = listOf(
    IndieScene(listOf("Men I Trust", "Yumi Zouma", "Alvvays", "Japanese Breakfast", "Beach House", "Hatchie")),
    IndieScene(listOf("The F16s", "The Impatient Sisters", "Lunadira", "Peter Cat Recording Co.", "Kyoto Protocol", "Oorka")),
    IndieScene(listOf("Big Thief", "The Paper Kites", "Adrianne Lenker", "Skullcrusher", "Haley Heynderickx", "Aldous Harding")),
    IndieScene(listOf("Fontaines D.C.", "Dry Cleaning", "Yard Act", "Sleaford Mods", "English Teacher", "The Beths")),
    IndieScene(listOf("Kero Kero Bonito", "Magdalena Bay", "Little Dragon", "Yaeji", "Kelly Lee Owens", "Panda Bear"))
)


private fun publishedTrack(id: String, title: String, artist: String) =
    Song("https://www.youtube.com/watch?v=$id", title, artist, "https://i.ytimg.com/vi/$id/hqdefault.jpg")

private val bloom = publishedTrack("8inJtTG_DuU", "Bloom", "The Paper Kites")
private val showMeHow = publishedTrack("OZRYzH0Q0pU", "Show Me How", "Men I Trust")
private val beSweet = publishedTrack("yNUO6MFaUnM", "Be Sweet", "Japanese Breakfast")
private val flamingo = publishedTrack("rY-FJvRqK0E", "Flamingo", "Kero Kero Bonito")
private val indieDefaults = listOf(
    showMeHow, beSweet, bloom, flamingo,
    publishedTrack("ZAn3JdtSrnY", "Archie, Marry Me", "Alvvays"),
    publishedTrack("RnatkV_92Bw", "Simulation Swarm", "Big Thief")
)
private val moodDefaults = mapOf(
    HomeMood.Relax to listOf(bloom, showMeHow),
    HomeMood.Energize to listOf(beSweet, flamingo),
    HomeMood.Focus to listOf(
        publishedTrack("7maJOI3QMu0", "River Flows in You", "Yiruma"),
        publishedTrack("Hl-XsneiGHo", "August 10 (Live on KEXP)", "Khruangbin")
    ),
    HomeMood.FeelGood to listOf(flamingo, beSweet),
    HomeMood.Night to listOf(showMeHow, bloom)
)
