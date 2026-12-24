package com.aghielaan22.label.pet

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aghielaan22.label.Song
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

object ListenPetStore {
    private const val FILE_NAME = "listen_pet.json"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeChannel = Channel<PetState>(Channel.CONFLATED)

    private var file: AtomicFile? = null
    private var initialized = false

    var state by mutableStateOf(PetState())
        private set

    var lastBannerMessage by mutableStateOf<String?>(null)
        private set

    var bannerVersion by mutableStateOf(0)
        private set

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val target = AtomicFile(File(context.applicationContext.filesDir, FILE_NAME))
        file = target

        val loaded = try {
            if (target.baseFile.exists()) {
                val text = target.readFully().toString(Charsets.UTF_8)
                fromJsonObject(JSONObject(text))
            } else {
                PetState()
            }
        } catch (_: Exception) {
            PetState()
        }

        val today = todayKey()
        state = ListenPetEngine.ensureToday(loaded, today)

        scope.launch {
            for (snapshot in writeChannel) {
                writeSync(snapshot)
            }
        }
    }

    fun refreshToday() {
        val next = ListenPetEngine.ensureToday(state, todayKey())
        if (next != state) {
            state = next
            persist(next)
        }
    }

    fun recordListen(
        song: Song,
        @Suppress("UNUSED_PARAMETER") listenedMs: Long,
        inStudio: Boolean = false
    ) {
        val res = ListenPetEngine.recordListen(state, song.artist, todayKey(), inStudio = inStudio)
        commit(res)
    }

    fun recordFriendWave(fromName: String, petName: String) {
        val res = ListenPetEngine.recordFriendWave(state, fromName, petName, todayKey())
        commit(res)
    }

    fun addListenTime(elapsedMs: Long) {
        val res = ListenPetEngine.addListenTime(state, elapsedMs, todayKey())
        if (res.state != state) {
            commit(res)
        }
    }

    fun recordLike() {
        val res = ListenPetEngine.recordLike(state, todayKey())
        commit(res)
    }

    fun interactGesture(gesture: PetGesture): PetEventResult {
        val res = ListenPetEngine.recordGesture(state, gesture, todayKey(), System.currentTimeMillis())
        if (res.state != state) {
            commit(res)
        }
        return res
    }

    fun feedDailyTreat(): PetEventResult {
        val res = ListenPetEngine.feedDailyTreat(state, todayKey())
        if (res.state != state) {
            commit(res)
        } else if (res.message != null) {
            emitBanner(res.message)
        }
        return res
    }

    fun canClaimDailyTreat(): Boolean = state.lastTreatDayKey != todayKey()

    fun interact(zone: PetTouchZone): PetEventResult {
        val res = ListenPetEngine.interact(state, zone, todayKey(), System.currentTimeMillis())
        if (res.state != state) {
            commit(res)
        }
        return res
    }

    fun claimQuest(questId: String): PetEventResult {
        val res = ListenPetEngine.claimQuest(state, questId)
        if (res.state != state) {
            commit(res)
        }
        return res
    }

    fun buyItem(itemId: String): PetEventResult {
        val res = ListenPetEngine.buyItem(state, itemId)
        if (res.state != state) {
            commit(res)
        } else if (res.message != null) {
            emitBanner(res.message)
        }
        return res
    }

    fun equipItem(itemId: String): PetEventResult {
        val res = ListenPetEngine.equipItem(state, itemId)
        if (res.state != state) {
            commit(res)
            syncStudioIfActive()
        }
        return res
    }

    fun selectSpecies(species: PetSpecies, markOnboarded: Boolean = true) {
        val next = ListenPetEngine.selectSpecies(state, species, markOnboarded)
        state = next
        persist(next)
        syncStudioIfActive()
    }

    fun renamePet(name: String) {
        val next = ListenPetEngine.renamePet(state, name)
        if (next != state) {
            state = next
            persist(next)
            syncStudioIfActive()
        }
    }

    fun updateSettings(settings: PetSettings) {
        val next = ListenPetEngine.updateSettings(state, settings)
        state = next
        persist(next)
    }

    fun clearBanner() {
        lastBannerMessage = null
    }

    fun exportJsonObject(): JSONObject = toJsonObject(state)

    fun importJsonObject(obj: JSONObject): Boolean {
        return try {
            val parsed = ListenPetEngine.ensureToday(fromJsonObject(obj), todayKey())
            state = parsed
            persist(parsed)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun commit(result: PetEventResult) {
        state = result.state
        persist(result.state)
        result.message?.let { emitBanner(it) }
    }

    private fun emitBanner(message: String) {
        lastBannerMessage = message
        bannerVersion += 1
    }

    private fun syncStudioIfActive() {
        if (com.aghielaan22.label.StudioController.active) {
            com.aghielaan22.label.StudioController.sendPetPresence()
        }
    }

    private fun persist(snapshot: PetState) {
        writeChannel.trySend(snapshot)
    }

    private fun writeSync(snapshot: PetState) {
        val target = file ?: return
        var stream = null as java.io.FileOutputStream?
        try {
            stream = target.startWrite()
            val bytes = toJsonObject(snapshot).toString().toByteArray(Charsets.UTF_8)
            stream.write(bytes)
            stream.flush()
            target.finishWrite(stream)
        } catch (_: Exception) {
            stream?.let { target.failWrite(it) }
        }
    }

    private fun todayKey(): String = LocalDate.now().toString()

    internal fun toJsonObject(s: PetState): JSONObject = JSONObject().apply {
        put("name", s.name)
        put("species", s.species.name)
        put("onboarded", s.onboarded)
        put("level", s.level)
        put("xp", s.xp)
        put("coins", s.coins)
        put("moodScore", s.moodScore)
        put("energyScore", s.energyScore)
        put("totalListens", s.totalListens)
        put("totalListenMs", s.totalListenMs)
        put("currentStreak", s.currentStreak)
        put("bestStreak", s.bestStreak)
        put("highestStage", s.highestStage.name)
        put("lastDayKey", s.lastDayKey)
        put("lastActiveDayKey", s.lastActiveDayKey)
        put("dailyListens", s.dailyListens)
        put("dailyListenMsRemainder", s.dailyListenMsRemainder)
        put("dailyListenMinutesAwarded", s.dailyListenMinutesAwarded)
        put("dailyLikesAwarded", s.dailyLikesAwarded)
        put("dailyTaps", s.dailyTaps)
        put("lastTapAtMs", s.lastTapAtMs)
        put("lastTreatDayKey", s.lastTreatDayKey)
        put("colorMode", s.colorMode.name)
        put("equippedAccessory", s.equippedAccessory.name)
        put("equippedScene", s.equippedScene.name)
        put("seenArtistsToday", JSONArray(s.seenArtistsToday.toList()))
        put("ownedItems", JSONArray(s.ownedItems.toList()))
        put("quests", JSONArray().apply {
            s.quests.forEach { q ->
                put(JSONObject().apply {
                    put("id", q.id)
                    put("title", q.title)
                    put("kind", q.kind.name)
                    put("target", q.target)
                    put("progress", q.progress)
                    put("rewardCoins", q.rewardCoins)
                    put("rewardXp", q.rewardXp)
                    put("claimed", q.claimed)
                })
            }
        })
        put("history", JSONArray().apply {
            s.history.forEach { d ->
                put(JSONObject().apply {
                    put("dayKey", d.dayKey)
                    put("listens", d.listens)
                    put("listenMinutes", d.listenMinutes)
                    put("likes", d.likes)
                })
            }
        })
        put("settings", JSONObject().apply {
            put("beatReactive", s.settings.beatReactive)
            put("albumArtColors", s.settings.albumArtColors)
            put("animationsEnabled", s.settings.animationsEnabled)
            put("sleepNapEnabled", s.settings.sleepNapEnabled)
        })
    }

    internal fun fromJsonObject(o: JSONObject): PetState {
        val defaults = PetState()
        val species = PetSpecies.entries.firstOrNull { it.name == o.optString("species") } ?: defaults.species
        val stage = EvolutionStage.entries.firstOrNull { it.name == o.optString("highestStage") } ?: defaults.highestStage
        val color = PetColorMode.entries.firstOrNull { it.name == o.optString("colorMode") } ?: defaults.colorMode
        val acc = PetAccessory.entries.firstOrNull { it.name == o.optString("equippedAccessory") } ?: defaults.equippedAccessory
        val scene = PetScene.entries.firstOrNull { it.name == o.optString("equippedScene") } ?: defaults.equippedScene

        val owned = mutableSetOf<String>()
        owned.addAll(defaults.ownedItems)
        o.optJSONArray("ownedItems")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotEmpty() && ListenPetCatalog.byId(id) != null) owned.add(id)
            }
        }

        val seenArtists = mutableSetOf<String>()
        o.optJSONArray("seenArtistsToday")?.let { arr ->
            for (i in 0 until arr.length()) {
                val a = arr.optString(i)
                if (a.isNotEmpty()) seenArtists.add(a)
            }
        }

        val quests = mutableListOf<PetQuest>()
        o.optJSONArray("quests")?.let { arr ->
            for (i in 0 until arr.length()) {
                val qo = arr.optJSONObject(i) ?: continue
                val kind = PetQuestKind.entries.firstOrNull { it.name == qo.optString("kind") } ?: continue
                quests.add(
                    PetQuest(
                        id = qo.optString("id"),
                        title = qo.optString("title"),
                        kind = kind,
                        target = qo.optInt("target", 1).coerceAtLeast(1),
                        progress = qo.optInt("progress", 0).coerceAtLeast(0),
                        rewardCoins = qo.optInt("rewardCoins", 10).coerceAtLeast(0),
                        rewardXp = qo.optInt("rewardXp", 10).coerceAtLeast(0),
                        claimed = qo.optBoolean("claimed", false)
                    )
                )
            }
        }

        val history = mutableListOf<PetDaySummary>()
        o.optJSONArray("history")?.let { arr ->
            for (i in 0 until arr.length()) {
                val ho = arr.optJSONObject(i) ?: continue
                val dayKey = ho.optString("dayKey")
                if (dayKey.isEmpty()) continue
                history.add(
                    PetDaySummary(
                        dayKey = dayKey,
                        listens = ho.optInt("listens", 0).coerceAtLeast(0),
                        listenMinutes = ho.optInt("listenMinutes", 0).coerceAtLeast(0),
                        likes = ho.optInt("likes", 0).coerceAtLeast(0)
                    )
                )
            }
        }

        val so = o.optJSONObject("settings")
        val settings = PetSettings(
            beatReactive = so?.optBoolean("beatReactive", true) ?: true,
            albumArtColors = so?.optBoolean("albumArtColors", true) ?: true,
            animationsEnabled = so?.optBoolean("animationsEnabled", true) ?: true,
            sleepNapEnabled = so?.optBoolean("sleepNapEnabled", true) ?: true
        )

        return PetState(
            name = o.optString("name", defaults.name).trim().ifEmpty { defaults.name }.take(20),
            species = species,
            onboarded = o.optBoolean("onboarded", false),
            level = o.optInt("level", 1).coerceAtLeast(1),
            xp = o.optInt("xp", 0).coerceAtLeast(0),
            coins = o.optInt("coins", defaults.coins).coerceAtLeast(0),
            moodScore = o.optInt("moodScore", defaults.moodScore).coerceIn(0, 100),
            energyScore = o.optInt("energyScore", defaults.energyScore).coerceIn(0, 100),
            totalListens = o.optInt("totalListens", 0).coerceAtLeast(0),
            totalListenMs = o.optLong("totalListenMs", 0L).coerceAtLeast(0L),
            currentStreak = o.optInt("currentStreak", 0).coerceAtLeast(0),
            bestStreak = o.optInt("bestStreak", 0).coerceAtLeast(0),
            highestStage = stage,
            lastDayKey = o.optString("lastDayKey", ""),
            lastActiveDayKey = o.optString("lastActiveDayKey", ""),
            dailyListens = o.optInt("dailyListens", 0).coerceAtLeast(0),
            dailyListenMsRemainder = o.optLong("dailyListenMsRemainder", 0L).coerceAtLeast(0L),
            dailyListenMinutesAwarded = o.optInt("dailyListenMinutesAwarded", 0).coerceAtLeast(0),
            dailyLikesAwarded = o.optInt("dailyLikesAwarded", 0).coerceAtLeast(0),
            dailyTaps = o.optInt("dailyTaps", 0).coerceAtLeast(0),
            lastTapAtMs = o.optLong("lastTapAtMs", 0L).coerceAtLeast(0L),
            lastTreatDayKey = o.optString("lastTreatDayKey", ""),
            seenArtistsToday = seenArtists,
            colorMode = color,
            equippedAccessory = acc,
            equippedScene = scene,
            ownedItems = owned,
            quests = quests,
            history = history.sortedBy { it.dayKey }.takeLast(ListenPetEngine.MAX_HISTORY_DAYS),
            settings = settings
        )
    }
}
