package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchContentTest {
    @Test
    fun recognizesRequestedFormats() {
        assertEquals(WatchKind.Music, watchKind("Kanye West – Stronger (Official Music Video)", "KanyeWestVEVO"))
        assertEquals(WatchKind.Music, watchKind("Artist – Track", "Artist", "Music", 270))
        assertEquals(WatchKind.Podcast, watchKind("Joe Rogan Experience #1234", "PowerfulJRE"))
        assertEquals(WatchKind.Asmr, watchKind("Soft spoken tapping for sleep", "An ASMR Channel"))
    }

    @Test
    fun rejectsGeneralVideosAndMusicAudioUploads() {
        assertNull(watchKind("New console gameplay walkthrough", "Tech Creator", "Music", 500))
        assertNull(watchKind("How to start a podcast", "Tech Creator"))
        assertNull(watchKind("Console gameplay walkthrough", "My Podcast Channel"))
        assertNull(watchKind("Microphone unboxing", "An ASMR Channel"))
        assertNull(watchKind("A music video reaction", "Reviewer"))
        assertNull(watchKind("Official Audio", "Artist - Topic", "Music", 250))
        assertNull(watchKind("Uncategorized video", "Uncategorized creator"))
        assertNull(watchKind("New device - Official Video", "Tech Creator", "", 120))
    }

    @Test
    fun deviceFilesStayOutsideWatchEvenWithAnEligibleTitle() {
        val file = WatchVideo("00000000001", "Official music video",
            deviceUri = "content://test/media", kind = WatchKind.Music)
        assertNull(file.contentKind())
    }
}
