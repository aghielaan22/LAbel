package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Watch133Test {
    @Test fun followedUploadsAreSortedAndDeduplicatedAcrossTabs() {
        val old = WatchVideo("00000000001", "Old", publishedAt = 10)
        val recent = WatchVideo("00000000002", "Recent", publishedAt = 20)
        val undatedCopy = recent.copy(publishedAt = 0)
        assertEquals(listOf(recent, old), sortWatchUploads(listOf(old, undatedCopy, recent)))
    }

    @Test fun likedCreatorsImproveRelatedRankingForTheCurrentFormat() {
        val current = WatchVideo("00000000001", "Episode", "Host", kind = WatchKind.Podcast)
        val candidate = WatchVideo("00000000002", "Interview", "Liked host", kind = WatchKind.Podcast)
        val other = WatchVideo("00000000003", "Other podcast", "Other host", kind = WatchKind.Podcast)
        val like = candidate.copy(id = "00000000004")
        assertEquals(listOf(candidate, other), rankRelatedWatchVideos(listOf(other, candidate), current, listOf(like)))
        assertEquals(listOf(other, candidate),
            rankRelatedWatchVideos(listOf(other, candidate), current, listOf(like.copy(kind = WatchKind.Music))))
    }

    @Test fun musicHandoffRequiresMatchingArtistAndRecording() {
        val video = Song("1", "A track (Official Music Video)", "Artist")
        assertTrue(sameWatchRecording(video, Song("2", "A track", "Artist")))
        assertFalse(sameWatchRecording(video, Song("2", "A track (Live)", "Artist")))
        assertFalse(sameWatchRecording(video, Song("2", "A track", "A different artist")))
        val audio = WatchVideo("00000000001", "Artist - A track (Official Audio)", "Artist")
        assertEquals("A track", musicInboxSong(audio)?.title)
        assertNull(musicInboxSong(audio.copy(title = "Tech review")))
    }

    @Test fun sleepFadeIsBoundedAndUntilEndStopsQueueAdvance() {
        assertEquals(1f, watchSleepVolume(12_000), 0f)
        assertEquals(.5f, watchSleepVolume(3_500), .0001f)
        assertEquals(0f, watchSleepVolume(-100), 0f)
        assertFalse(watchSleepPreventsAdvance(WatchSleepChoice.Off, 0L, 1L))
        assertTrue(watchSleepPreventsAdvance(WatchSleepChoice.End, 0L, 1L))
        assertFalse(watchSleepPreventsAdvance(WatchSleepChoice.Fifteen, 120L, 119L))
        assertTrue(watchSleepPreventsAdvance(WatchSleepChoice.Fifteen, 120L, 120L))
    }
}
