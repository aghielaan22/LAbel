package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.Page

class WatchFeedRankingTest {
    @Test
    fun mixesChannelsWithoutCappingTheFeedAtOnePage() {
        val repeated = (1..30).map { video(it, "One") }
        val alternatives = (31..60).map { video(it, "Creator $it") }
        val ordered = mixWatchFeed(listOf(repeated, alternatives, listOf(repeated.first())), emptyList())
        assertEquals(60, ordered.size)
        assertEquals(60, ordered.distinctBy(WatchVideo::id).size)
        assertTrue(ordered.take(8).count { it.creator == "One" } <= 2)
    }

    @Test
    fun canLoadTheSameCreatorLaterWithoutPuttingItFirstAgain() {
        val latest = listOf(video(1, "Estelle"), video(2, "Estelle - Topic"))
        val more = listOf(video(3, "Estelle - Topic"), video(4, "Different"))
        assertEquals(listOf(more.last(), more.first()), mixWatchFeed(listOf(more), latest))
    }

    @Test
    fun homeUsesMusicArtistsAndEligibleWatchSignals() {
        val music = video(1, "Estelle", WatchKind.Music)
        val podcast = video(2, "JRE", WatchKind.Podcast)
        val unrelated = video(3, "Kitchen")
        val asmr = video(4, "Sleep Studio", WatchKind.Asmr)
        val history = listOf(
            WatchProgress(music, 2, false), WatchProgress(podcast, 50, false),
            WatchProgress(unrelated, 60, false), WatchProgress(asmr, 70, false)
        )
        val followed = listOf(WatchChannel("https://www.youtube.com/@Example", "Example"))
        val excluded = WatchFeedExclusions(watched = setOf(podcast.id), hiddenCreators = setOf("estelle"))
        val plan = watchFeedSources(WatchTopic.ForYou, history, listOf(asmr), emptyList(), followed,
            excluded, 0, listOf("Sade", "SADE", "Massive Attack"))
        assertEquals(WatchFeedSource.Search("Sade official music video", artist = "Sade"), plan.first())
        assertTrue(WatchFeedSource.Search("Massive Attack full interview music podcast", artist = "Massive Attack") in plan)
        assertTrue(WatchFeedSource.Related(podcast) in plan)
        assertTrue(WatchFeedSource.Channel(followed.first()) in plan)
        assertFalse(WatchFeedSource.Related(music) in plan)
        assertFalse(WatchFeedSource.Related(asmr) in plan)
        assertFalse(WatchFeedSource.Related(unrelated) in plan)
        assertFalse(excluded.allows(podcast))
        assertFalse(excluded.allows(video(6, "ESTELLE - TOPIC")))
    }

    @Test
    fun asmrUsesAsmrActivityAndFollowsWithNoMusicSeeds() {
        val music = video(1, "Sade", WatchKind.Music)
        val asmr = video(2, "ASMR creator", WatchKind.Asmr)
        val follows = listOf(WatchChannel("https://www.youtube.com/@Relax", "Relax"))
        val plan = watchFeedSources(WatchTopic.Asmr, listOf(WatchProgress(asmr, 60, false)),
            listOf(music), emptyList(), follows, WatchFeedExclusions(), 0, listOf("Massive Attack"))
        assertTrue(WatchFeedSource.Related(asmr) in plan)
        assertTrue(WatchFeedSource.Channel(follows.single()) in plan)
        assertFalse(plan.any { it is WatchFeedSource.Search && it.term.contains("Massive Attack") })
        assertFalse(WatchFeedSource.Related(music) in plan)
    }

    @Test
    fun artistSearchesDiscardUnrelatedResultsAndHandleAccents() {
        assertTrue(matchesWatchArtist("Björk", video(1, "Bjork - Topic")))
        assertTrue(matchesWatchArtist("Massive Attack", video(2, "Music Podcast")
            .copy(title = "Talking with Massive Attack on tour")))
        assertFalse(matchesWatchArtist("AIR", video(3, "Fairport Convention")))
        assertFalse(matchesWatchArtist("Sade", video(4, "Estelle")))
    }

    @Test
    fun continuedSourcesAreRecognizedAcrossEquivalentPageObjects() {
        val start = WatchFeedSource.Search("film essays", Page("https://www.youtube.com/results", "page-1"))
        val samePage = start.copy(cursor = Page("https://www.youtube.com/results", "page-1"))
        val nextPage = start.copy(cursor = Page("https://www.youtube.com/results", "page-2"))
        assertEquals(start.continuationKey(), samePage.continuationKey())
        assertNotEquals(start.continuationKey(), nextPage.continuationKey())
        assertNotEquals(start.continuationKey(), samePage.copy(term = "live music").continuationKey())
    }

    private fun video(number: Int, creator: String, kind: WatchKind? = null) =
        WatchVideo(number.toString().padStart(11, '0'), "Video $number", creator, duration = 120, kind = kind)
}
