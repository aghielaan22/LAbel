package com.aghielaan22.label.pet

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure Kotlin state machine for LAbel Music Companion Pet.
 * Zero Android framework imports so it is completely unit-testable with JUnit 4.
 *
 * Positive listening loop:
 * - Rewards real counted listens, listening minutes, liking songs, and gentle pet taps.
 * - No harsh punitive decay; evolution stages never regress.
 */
object ListenPetEngine {
    const val MAX_DAILY_FULL_TAPS = 12
    const val TAP_COOLDOWN_MS = 1_200L
    const val MAX_DAILY_LIKES_REWARDED = 10
    const val MINUTES_PER_REWARD = 5
    const val MAX_HISTORY_DAYS = 30

    private const val LISTEN_BASE_XP = 18
    private const val LISTEN_BASE_COINS = 12
    private const val DISCOVERY_BONUS_XP = 8
    private const val DISCOVERY_BONUS_COINS = 6
    private const val STUDIO_BONUS_XP = 10
    private const val STUDIO_BONUS_COINS = 8
    private const val WAVE_XP = 4
    private const val WAVE_COINS = 2
    private const val LIKE_XP = 6
    private const val LIKE_COINS = 4
    private const val MINUTE_BLOCK_XP = 6
    private const val MINUTE_BLOCK_COINS = 4
    private const val FULL_TAP_XP = 4
    private const val FULL_TAP_COINS = 2
    private const val DAILY_TREAT_XP = 20
    private const val DAILY_TREAT_COINS = 10
    private const val DAILY_TREAT_MOOD = 15

    fun xpForNextLevel(level: Int): Int = 80 + (level.coerceAtLeast(1) - 1) * 35

    fun evolutionFor(totalListens: Int, bestStreak: Int): EvolutionStage {
        var reached = EvolutionStage.HATCHLING
        for (stage in EvolutionStage.entries) {
            if (totalListens >= stage.minListens && bestStreak >= stage.minStreak) {
                reached = stage
            }
        }
        return reached
    }

    fun defaultQuests(): List<PetQuest> = listOf(
        PetQuest(
            id = "q_listens",
            title = "Spin 3 full tracks",
            kind = PetQuestKind.COUNTED_LISTENS,
            target = 3,
            rewardCoins = 25,
            rewardXp = 35
        ),
        PetQuest(
            id = "q_minutes",
            title = "Listen for 15 minutes",
            kind = PetQuestKind.LISTEN_MINUTES,
            target = 15,
            rewardCoins = 30,
            rewardXp = 40
        ),
        PetQuest(
            id = "q_bond",
            title = "Like a song or pet twice",
            kind = PetQuestKind.LIKED_OR_PET,
            target = 2,
            rewardCoins = 20,
            rewardXp = 25
        )
    )

    fun moodFor(
        state: PetState,
        sleepTimerActive: Boolean,
        isPlaying: Boolean
    ): PetMood = when {
        state.settings.sleepNapEnabled && sleepTimerActive -> PetMood.ASLEEP
        isPlaying && state.moodScore >= 35 -> PetMood.HAPPY
        state.moodScore >= 68 -> PetMood.HAPPY
        state.moodScore >= 35 -> PetMood.OKAY
        else -> PetMood.SAD
    }

    fun ensureToday(state: PetState, todayKey: String): PetState {
        if (state.lastDayKey == todayKey && state.quests.isNotEmpty()) {
            return state
        }
        val isNewDay = state.lastDayKey != todayKey
        val nextStreak = if (isNewDay && state.lastActiveDayKey.isNotEmpty()) {
            val gap = dayDiff(state.lastActiveDayKey, todayKey)
            if (gap <= 1L) state.currentStreak else 0
        } else {
            state.currentStreak
        }
        // Gentle overnight recharge (never punishes the user harshly)
        val refreshedMood = if (isNewDay) (state.moodScore - 6).coerceAtLeast(45) else state.moodScore
        val refreshedEnergy = if (isNewDay) (state.energyScore + 25).coerceAtMost(100) else state.energyScore

        return state.copy(
            lastDayKey = todayKey,
            currentStreak = nextStreak,
            moodScore = refreshedMood,
            energyScore = refreshedEnergy,
            dailyListens = if (isNewDay) 0 else state.dailyListens,
            dailyListenMsRemainder = if (isNewDay) 0L else state.dailyListenMsRemainder,
            dailyListenMinutesAwarded = if (isNewDay) 0 else state.dailyListenMinutesAwarded,
            dailyLikesAwarded = if (isNewDay) 0 else state.dailyLikesAwarded,
            dailyTaps = if (isNewDay) 0 else state.dailyTaps,
            seenArtistsToday = if (isNewDay) emptySet() else state.seenArtistsToday,
            quests = if (isNewDay || state.quests.isEmpty()) defaultQuests() else state.quests
        )
    }

    fun recordListen(
        state: PetState,
        artist: String,
        todayKey: String,
        inStudio: Boolean = false
    ): PetEventResult {
        val current = ensureToday(state, todayKey)
        val cleanArtist = artist.trim().lowercase()
        val isDiscovery = cleanArtist.isNotEmpty() && cleanArtist !in current.seenArtistsToday

        val updatedStreak = when {
            current.lastActiveDayKey == todayKey -> current.currentStreak.coerceAtLeast(1)
            current.lastActiveDayKey.isEmpty() -> 1
            dayDiff(current.lastActiveDayKey, todayKey) == 1L -> current.currentStreak + 1
            else -> 1
        }
        val nextBestStreak = maxOf(current.bestStreak, updatedStreak)
        val streakBonusCoins = (updatedStreak.coerceAtMost(7) - 1) * 2

        val xpGain = LISTEN_BASE_XP +
            (if (isDiscovery) DISCOVERY_BONUS_XP else 0) +
            (if (inStudio) STUDIO_BONUS_XP else 0)
        val coinGain = LISTEN_BASE_COINS + streakBonusCoins +
            (if (isDiscovery) DISCOVERY_BONUS_COINS else 0) +
            (if (inStudio) STUDIO_BONUS_COINS else 0)

        val totalListens = current.totalListens + 1
        val dailyListens = current.dailyListens + 1
        val nextMood = (current.moodScore + 10).coerceAtMost(100)
        val nextEnergy = (current.energyScore + 4).coerceAtMost(100)
        val nextQuests = advanceQuest(current.quests, PetQuestKind.COUNTED_LISTENS, 1)
        val nextHistory = updateHistory(current.history, todayKey, listensDelta = 1)
        val nextArtists = if (cleanArtist.isNotEmpty()) current.seenArtistsToday + cleanArtist else current.seenArtistsToday

        val withStats = current.copy(
            totalListens = totalListens,
            dailyListens = dailyListens,
            currentStreak = updatedStreak,
            bestStreak = nextBestStreak,
            lastActiveDayKey = todayKey,
            moodScore = nextMood,
            energyScore = nextEnergy,
            seenArtistsToday = nextArtists,
            quests = nextQuests,
            history = nextHistory
        )

        val message = when {
            inStudio && isDiscovery -> "Studio discovery! +$coinGain coins, +$xpGain XP"
            inStudio -> "Studio jam bonus! +$coinGain coins, +$xpGain XP"
            isDiscovery -> "New artist vibe! +$coinGain coins, +$xpGain XP"
            else -> "Track counted! +$coinGain coins, +$xpGain XP"
        }
        return applyRewards(withStats, xpGain, coinGain, message)
    }

    fun addListenTime(
        state: PetState,
        elapsedMs: Long,
        todayKey: String
    ): PetEventResult {
        if (elapsedMs <= 0L) return PetEventResult(state)
        val current = ensureToday(state, todayKey)
        val totalListenMs = current.totalListenMs + elapsedMs
        val combinedMs = current.dailyListenMsRemainder + elapsedMs
        val wholeMinutes = (combinedMs / 60_000L).toInt()
        val remainderMs = combinedMs % 60_000L

        val nextQuests = if (wholeMinutes > 0) {
            advanceQuest(current.quests, PetQuestKind.LISTEN_MINUTES, wholeMinutes)
        } else {
            current.quests
        }
        val nextHistory = if (wholeMinutes > 0) {
            updateHistory(current.history, todayKey, minutesDelta = wholeMinutes)
        } else {
            current.history
        }

        val totalAwardedMin = current.dailyListenMinutesAwarded + wholeMinutes
        val prevBlocks = current.dailyListenMinutesAwarded / MINUTES_PER_REWARD
        val newBlocks = totalAwardedMin / MINUTES_PER_REWARD
        val blocksEarned = (newBlocks - prevBlocks).coerceAtLeast(0)

        val xpGain = blocksEarned * MINUTE_BLOCK_XP
        val coinGain = blocksEarned * MINUTE_BLOCK_COINS

        val updated = current.copy(
            totalListenMs = totalListenMs,
            dailyListenMsRemainder = remainderMs,
            dailyListenMinutesAwarded = totalAwardedMin,
            quests = nextQuests,
            history = nextHistory
        )
        val message = if (blocksEarned > 0) {
            "+${blocksEarned * MINUTES_PER_REWARD} min listening bonus!"
        } else null
        return applyRewards(updated, xpGain, coinGain, message)
    }

    fun recordLike(state: PetState, todayKey: String): PetEventResult {
        val current = ensureToday(state, todayKey)
        val nextQuests = advanceQuest(current.quests, PetQuestKind.LIKED_OR_PET, 1)
        val nextHistory = updateHistory(current.history, todayKey, likesDelta = 1)
        val canReward = current.dailyLikesAwarded < MAX_DAILY_LIKES_REWARDED
        val xpGain = if (canReward) LIKE_XP else 0
        val coinGain = if (canReward) LIKE_COINS else 0
        val updated = current.copy(
            dailyLikesAwarded = if (canReward) current.dailyLikesAwarded + 1 else current.dailyLikesAwarded,
            moodScore = (current.moodScore + if (canReward) 5 else 1).coerceAtMost(100),
            quests = nextQuests,
            history = nextHistory
        )
        val msg = if (canReward) "Favorite saved! +$coinGain coins" else null
        return applyRewards(updated, xpGain, coinGain, msg)
    }

    fun interact(
        state: PetState,
        zone: PetTouchZone,
        todayKey: String,
        nowMs: Long
    ): PetEventResult {
        val current = ensureToday(state, todayKey)
        if (current.lastTapAtMs > 0L && nowMs - current.lastTapAtMs < TAP_COOLDOWN_MS) {
            return PetEventResult(current, message = null)
        }
        val fullReward = current.dailyTaps < MAX_DAILY_FULL_TAPS
        val xpGain = if (fullReward) FULL_TAP_XP else 0
        val coinGain = if (fullReward) FULL_TAP_COINS else 0
        val moodGain = when (zone) {
            PetTouchZone.HEAD -> if (fullReward) 6 else 2
            PetTouchZone.BELLY -> if (fullReward) 5 else 2
            PetTouchZone.FEET -> if (fullReward) 4 else 1
        }
        val nextQuests = advanceQuest(current.quests, PetQuestKind.LIKED_OR_PET, 1)
        val reaction = when (zone) {
            PetTouchZone.HEAD -> if (fullReward) "Happy ear twitch!" else "Still cozy!"
            PetTouchZone.BELLY -> if (fullReward) "Giggle bounce!" else "Soft pat."
            PetTouchZone.FEET -> if (fullReward) "Little tap-dance!" else "Wiggle."
        }
        val updated = current.copy(
            dailyTaps = current.dailyTaps + 1,
            lastTapAtMs = nowMs,
            moodScore = (current.moodScore + moodGain).coerceAtMost(100),
            quests = nextQuests
        )
        return applyRewards(updated, xpGain, coinGain, reaction)
    }

    fun claimQuest(state: PetState, questId: String): PetEventResult {
        val quest = state.quests.firstOrNull { it.id == questId }
            ?: return PetEventResult(state, message = "Quest not found")
        if (quest.claimed) return PetEventResult(state, message = "Already claimed")
        if (!quest.isComplete) return PetEventResult(state, message = "Keep listening to complete this quest")

        val updatedQuests = state.quests.map {
            if (it.id == questId) it.copy(claimed = true) else it
        }
        val updated = state.copy(
            quests = updatedQuests,
            moodScore = (state.moodScore + 8).coerceAtMost(100)
        )
        return applyRewards(
            updated,
            xpGain = quest.rewardXp,
            coinGain = quest.rewardCoins,
            message = "Claimed +${quest.rewardCoins} coins & +${quest.rewardXp} XP!"
        )
    }

    fun buyItem(state: PetState, itemId: String): PetEventResult {
        val item = ListenPetCatalog.byId(itemId)
            ?: return PetEventResult(state, message = "Item not found")
        if (item.id in state.ownedItems) {
            return equipItem(state, itemId)
        }
        if (state.coins < item.cost) {
            return PetEventResult(state, message = "Need ${item.cost - state.coins} more coins")
        }
        val purchased = state.copy(
            coins = state.coins - item.cost,
            ownedItems = state.ownedItems + item.id
        )
        val equipped = equipItem(purchased, item.id).state
        return PetEventResult(equipped, message = "Unlocked ${item.name}!")
    }

    fun equipItem(state: PetState, itemId: String): PetEventResult {
        val item = ListenPetCatalog.byId(itemId)
            ?: return PetEventResult(state, message = "Item not found")
        if (item.id !in state.ownedItems) {
            return PetEventResult(state, message = "Unlock ${item.name} first")
        }
        val updated = when (item.category) {
            ShopCategory.ACCESSORY -> state.copy(equippedAccessory = item.accessory ?: PetAccessory.NONE)
            ShopCategory.SCENE -> state.copy(equippedScene = item.scene ?: PetScene.DEFAULT)
            ShopCategory.COLOR -> state.copy(colorMode = item.colorMode ?: PetColorMode.NATURAL)
        }
        return PetEventResult(updated, message = "Equipped ${item.name}")
    }

    fun selectSpecies(state: PetState, species: PetSpecies, markOnboarded: Boolean = true): PetState =
        state.copy(species = species, onboarded = markOnboarded || state.onboarded)

    fun renamePet(state: PetState, name: String): PetState {
        val trimmed = name.trim().take(20)
        return if (trimmed.isEmpty()) state else state.copy(name = trimmed)
    }

    fun recordFriendWave(
        state: PetState,
        fromName: String,
        petName: String,
        todayKey: String
    ): PetEventResult {
        val current = ensureToday(state, todayKey)
        val updated = current.copy(moodScore = (current.moodScore + 3).coerceAtMost(100))
        return applyRewards(
            updated,
            xpGain = WAVE_XP,
            coinGain = WAVE_COINS,
            message = "$fromName's $petName waved! +$WAVE_COINS coins"
        )
    }

    fun favoriteGesture(species: PetSpecies): PetGesture = when (species) {
        PetSpecies.DOG -> PetGesture.HEAD_PAT
        PetSpecies.CAT -> PetGesture.CUDDLE
        PetSpecies.BUNNY -> PetGesture.RUB
        PetSpecies.PENGUIN -> PetGesture.FOOT_BOOP
        PetSpecies.FOX -> PetGesture.DOUBLE_TAP
        PetSpecies.PANDA -> PetGesture.BELLY_TICKLE
        PetSpecies.TIGER -> PetGesture.RUB
        PetSpecies.DRAGON -> PetGesture.HEAD_PAT
        PetSpecies.ROBOT -> PetGesture.DOUBLE_TAP
        PetSpecies.GHOST -> PetGesture.CUDDLE
        PetSpecies.BLOB -> PetGesture.BELLY_TICKLE
    }

    fun recordGesture(
        state: PetState,
        gesture: PetGesture,
        todayKey: String,
        nowMs: Long
    ): PetEventResult {
        val current = ensureToday(state, todayKey)
        if (current.lastTapAtMs > 0L && nowMs - current.lastTapAtMs < 650L) {
            return PetEventResult(current, message = null)
        }
        val isFavorite = gesture == favoriteGesture(current.species)
        val fullReward = current.dailyTaps < MAX_DAILY_FULL_TAPS
        val xpGain = if (fullReward) FULL_TAP_XP + (if (isFavorite) 3 else 0) else 0
        val coinGain = if (fullReward) FULL_TAP_COINS + (if (isFavorite) 2 else 0) else 0
        val moodGain = if (fullReward) (if (isFavorite) 9 else 6) else 2
        val updated = current.copy(
            dailyTaps = current.dailyTaps + 1,
            lastTapAtMs = nowMs,
            moodScore = (current.moodScore + moodGain).coerceAtMost(100),
            quests = advanceQuest(current.quests, PetQuestKind.LIKED_OR_PET, 1)
        )
        val msg = reactionLine(current.species, gesture, isFavorite, !fullReward)
        return applyRewards(updated, xpGain, coinGain, msg)
    }

    fun reactionLine(
        species: PetSpecies,
        gesture: PetGesture,
        isFavorite: Boolean,
        isFatigued: Boolean
    ): String {
        if (isFatigued) return "*yawn* That was fun! Let's take a little break."
        if (species == PetSpecies.DOG) {
            return when (gesture) {
                PetGesture.HEAD_PAT -> "*woof!* Right behind the ears!"
                PetGesture.BELLY_TICKLE -> "*kick kick* Haha, belly tickles!"
                PetGesture.FOOT_BOOP -> "*tippy taps* Ready to dance!"
                PetGesture.DOUBLE_TAP -> "*bork bork!* Happy jump!"
                PetGesture.CUDDLE -> "*happy sigh* Best cuddle buddy."
                PetGesture.RUB -> "*tail thump thump* More rubs please!"
            }
        }
        if (isFavorite) {
            return when (gesture) {
                PetGesture.HEAD_PAT -> "Favorite spot! Ears perked up!"
                PetGesture.BELLY_TICKLE -> "Favorite! Big happy wiggle!"
                PetGesture.FOOT_BOOP -> "Favorite! Little tap-dance!"
                PetGesture.DOUBLE_TAP -> "Favorite! Excited hop!"
                PetGesture.CUDDLE -> "Favorite! Cozy purr vibes."
                PetGesture.RUB -> "Favorite! Melting with happiness."
            }
        }
        return when (gesture) {
            PetGesture.HEAD_PAT -> "Happy ear twitch!"
            PetGesture.BELLY_TICKLE -> "Giggle bounce!"
            PetGesture.FOOT_BOOP -> "Little tap-dance!"
            PetGesture.DOUBLE_TAP -> "Whee! Big hop!"
            PetGesture.CUDDLE -> "Cozy warm cuddle."
            PetGesture.RUB -> "Soft happy wiggle!"
        }
    }

    fun feedDailyTreat(state: PetState, todayKey: String): PetEventResult {
        val current = ensureToday(state, todayKey)
        if (current.lastTreatDayKey == todayKey) {
            return PetEventResult(current, message = "Already had today's snack!")
        }
        val updated = current.copy(
            lastTreatDayKey = todayKey,
            moodScore = (current.moodScore + DAILY_TREAT_MOOD).coerceAtMost(100),
            energyScore = (current.energyScore + 15).coerceAtMost(100)
        )
        return applyRewards(
            updated,
            xpGain = DAILY_TREAT_XP,
            coinGain = DAILY_TREAT_COINS,
            message = "Yum! Daily treat bonus: +$DAILY_TREAT_COINS coins, +$DAILY_TREAT_XP XP"
        )
    }

    fun updateSettings(state: PetState, settings: PetSettings): PetState =
        state.copy(settings = settings)

    private fun applyRewards(
        state: PetState,
        xpGain: Int,
        coinGain: Int,
        message: String?
    ): PetEventResult {
        var level = state.level
        var xp = state.xp + xpGain.coerceAtLeast(0)
        var leveledUp = false
        while (xp >= xpForNextLevel(level)) {
            xp -= xpForNextLevel(level)
            level += 1
            leveledUp = true
        }
        val nextStageCandidate = evolutionFor(state.totalListens, state.bestStreak)
        val nextStage = if (nextStageCandidate.ordinal > state.highestStage.ordinal) {
            nextStageCandidate
        } else {
            state.highestStage
        }
        val evolved = nextStage.ordinal > state.highestStage.ordinal
        val levelBonusCoins = if (leveledUp) 25 else 0

        val finalState = state.copy(
            level = level,
            xp = xp,
            coins = state.coins + coinGain.coerceAtLeast(0) + levelBonusCoins,
            highestStage = nextStage
        )
        val finalMsg = when {
            evolved -> "${state.name} evolved to ${nextStage.title}!"
            leveledUp -> "Level $level! +25 bonus coins"
            else -> message
        }
        return PetEventResult(
            state = finalState,
            message = finalMsg,
            coinsEarned = coinGain + levelBonusCoins,
            xpEarned = xpGain,
            leveledUp = leveledUp,
            evolved = evolved
        )
    }

    private fun advanceQuest(
        quests: List<PetQuest>,
        kind: PetQuestKind,
        amount: Int
    ): List<PetQuest> = quests.map { q ->
        if (q.kind == kind && !q.claimed && q.progress < q.target) {
            q.copy(progress = (q.progress + amount).coerceAtMost(q.target))
        } else {
            q
        }
    }

    private fun updateHistory(
        history: List<PetDaySummary>,
        todayKey: String,
        listensDelta: Int = 0,
        minutesDelta: Int = 0,
        likesDelta: Int = 0
    ): List<PetDaySummary> {
        val existing = history.firstOrNull { it.dayKey == todayKey }
        val updatedEntry = (existing ?: PetDaySummary(todayKey)).let {
            it.copy(
                listens = it.listens + listensDelta,
                listenMinutes = it.listenMinutes + minutesDelta,
                likes = it.likes + likesDelta
            )
        }
        val withoutToday = history.filterNot { it.dayKey == todayKey }
        return (withoutToday + updatedEntry)
            .sortedBy { it.dayKey }
            .takeLast(MAX_HISTORY_DAYS)
    }

    private fun dayDiff(fromDayKey: String, toDayKey: String): Long = try {
        val a = LocalDate.parse(fromDayKey)
        val b = LocalDate.parse(toDayKey)
        ChronoUnit.DAYS.between(a, b)
    } catch (_: Exception) {
        1L
    }
}
