package com.aghielaan22.label.pet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenPetEngineTest {

    @Test
    fun dailyRolloverResetsDailyCountersAndKeepsConsecutiveStreak() {
        val day1 = ListenPetEngine.recordListen(PetState(), "Nujabes", "2026-12-20").state
        assertEquals(1, day1.currentStreak)
        assertEquals(1, day1.dailyListens)

        val day2 = ListenPetEngine.ensureToday(day1, "2026-12-21")
        assertEquals(1, day2.currentStreak)
        assertEquals(0, day2.dailyListens)
        assertEquals(3, day2.quests.size)
        assertTrue(day2.seenArtistsToday.isEmpty())

        val day4 = ListenPetEngine.ensureToday(day1, "2026-12-23")
        assertEquals(0, day4.currentStreak)
    }

    @Test
    fun discoveryBonusAppliesOncePerArtistPerDay() {
        val first = ListenPetEngine.recordListen(PetState(), "Lamp", "2026-12-20")
        val second = ListenPetEngine.recordListen(first.state, "lamp", "2026-12-20")
        assertTrue(first.coinsEarned > second.coinsEarned)
        assertTrue(first.xpEarned > second.xpEarned)
    }

    @Test
    fun listenMinutesAccumulateAndAwardBlockBonus() {
        var s = ListenPetEngine.ensureToday(PetState(), "2026-12-20")
        val startCoins = s.coins
        s = ListenPetEngine.addListenTime(s, 4 * 60_000L, "2026-12-20").state
        assertEquals(4, s.dailyListenMinutesAwarded)
        assertEquals(startCoins, s.coins)

        val res = ListenPetEngine.addListenTime(s, 2 * 60_000L, "2026-12-20")
        assertEquals(6, res.state.dailyListenMinutesAwarded)
        assertTrue(res.coinsEarned > 0)
        assertTrue(res.xpEarned > 0)
    }

    @Test
    fun questCompletesAndCanOnlyBeClaimedOnce() {
        var s = ListenPetEngine.ensureToday(PetState(), "2026-12-20")
        repeat(3) {
            s = ListenPetEngine.recordListen(s, "Artist $it", "2026-12-20").state
        }
        val quest = s.quests.first { it.id == "q_listens" }
        assertTrue(quest.isComplete)
        assertFalse(quest.claimed)

        val claimed = ListenPetEngine.claimQuest(s, "q_listens")
        assertTrue(claimed.coinsEarned > 0)
        assertTrue(claimed.state.quests.first { it.id == "q_listens" }.claimed)

        val twice = ListenPetEngine.claimQuest(claimed.state, "q_listens")
        assertEquals(0, twice.coinsEarned)
    }

    @Test
    fun evolutionStageNeverRegresses() {
        val progressed = PetState(
            totalListens = 40,
            bestStreak = 6,
            highestStage = EvolutionStage.COMPANION,
            currentStreak = 0
        )
        val after = ListenPetEngine.recordListen(progressed, "Test", "2026-12-20").state
        assertEquals(EvolutionStage.COMPANION, after.highestStage)
    }

    @Test
    fun shopValidatesCoinsAndEquipsPurchasedItem() {
        val poor = PetState(coins = 10)
        val fail = ListenPetEngine.buyItem(poor, "acc_headphones")
        assertFalse("acc_headphones" in fail.state.ownedItems)
        assertEquals(10, fail.state.coins)

        val rich = PetState(coins = 120)
        val bought = ListenPetEngine.buyItem(rich, "acc_headphones")
        assertTrue("acc_headphones" in bought.state.ownedItems)
        assertEquals(PetAccessory.HEADPHONES, bought.state.equippedAccessory)
        assertEquals(30, bought.state.coins)
    }

    @Test
    fun touchCooldownAndFatigueWorkAsExpected() {
        var s = ListenPetEngine.ensureToday(PetState(), "2026-12-20")
        val t0 = 10_000L
        val first = ListenPetEngine.interact(s, PetTouchZone.HEAD, "2026-12-20", t0)
        assertEquals(1, first.state.dailyTaps)
        assertTrue(first.coinsEarned > 0)

        // Too soon -> ignored by cooldown
        val tooSoon = ListenPetEngine.interact(first.state, PetTouchZone.HEAD, "2026-12-20", t0 + 400L)
        assertEquals(1, tooSoon.state.dailyTaps)

        // Exhaust daily full taps
        s = first.state
        var t = t0
        repeat(ListenPetEngine.MAX_DAILY_FULL_TAPS) {
            t += ListenPetEngine.TAP_COOLDOWN_MS + 100L
            s = ListenPetEngine.interact(s, PetTouchZone.BELLY, "2026-12-20", t).state
        }
        val fatigued = ListenPetEngine.interact(s, PetTouchZone.FEET, "2026-12-20", t + ListenPetEngine.TAP_COOLDOWN_MS + 100L)
        assertEquals(0, fatigued.coinsEarned)
        assertEquals(0, fatigued.xpEarned)
    }

    @Test
    fun sleepTimerTriggersAsleepMood() {
        val s = PetState(moodScore = 90)
        assertEquals(PetMood.ASLEEP, ListenPetEngine.moodFor(s, sleepTimerActive = true, isPlaying = true))
        assertEquals(PetMood.HAPPY, ListenPetEngine.moodFor(s, sleepTimerActive = false, isPlaying = true))
    }

    @Test
    fun studioCoListeningAwardsBonusCoinsAndXp() {
        val solo = ListenPetEngine.recordListen(PetState(), "Tatsuro", "2026-12-20", inStudio = false)
        val studio = ListenPetEngine.recordListen(PetState(), "Tatsuro", "2026-12-20", inStudio = true)
        assertTrue(studio.coinsEarned > solo.coinsEarned)
        assertTrue(studio.xpEarned > solo.xpEarned)
    }

    @Test
    fun friendWaveBoostsMoodCoinsAndXp() {
        val start = ListenPetEngine.ensureToday(PetState(moodScore = 50, coins = 10, xp = 0), "2026-12-20")
        val res = ListenPetEngine.recordFriendWave(start, "Sam", "Mochi", "2026-12-20")
        assertTrue(res.state.moodScore > start.moodScore)
        assertTrue(res.coinsEarned > 0)
        assertTrue(res.xpEarned > 0)
    }

    @Test
    fun dogFavoriteGestureAndDailyTreatWork() {
        val dog = ListenPetEngine.ensureToday(PetState(species = PetSpecies.DOG, moodScore = 50), "2026-12-20")
        val pat = ListenPetEngine.recordGesture(dog, PetGesture.HEAD_PAT, "2026-12-20", 10_000L)
        assertTrue(pat.coinsEarned > 0)
        assertTrue(pat.message?.contains("woof", ignoreCase = true) == true)

        val treat1 = ListenPetEngine.feedDailyTreat(pat.state, "2026-12-20")
        assertTrue(treat1.coinsEarned > 0)
        assertTrue(treat1.xpEarned > 0)

        val treat2 = ListenPetEngine.feedDailyTreat(treat1.state, "2026-12-20")
        assertEquals(0, treat2.coinsEarned)
    }

    @Test
    fun allSpeciesAndMoodsProduceValid24x24LayeredSprites() {
        val validChars = setOf('.', 'B', 'D', 'L', 'S', 'E', 'P', 'T', 'W')
        for (species in PetSpecies.entries) {
            for (mood in PetMood.entries) {
                val sprite = ListenPetSprites.layered(species, mood)
                val layers = listOf(
                    sprite.tail, sprite.body, sprite.paws,
                    sprite.ears, sprite.head, sprite.eyes, sprite.mouth
                )
                for (layer in layers) {
                    assertEquals("${species}_${mood} layer height", ListenPetSprites.GRID_SIZE, layer.size)
                    for (row in layer) {
                        assertEquals("${species}_${mood} row width", ListenPetSprites.GRID_SIZE, row.length)
                        for (ch in row) {
                            assertTrue("${species}_${mood} invalid char '$ch'", ch in validChars)
                        }
                    }
                }
            }
        }
    }
}
