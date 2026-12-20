package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchMusicListenTest {
    @Test
    fun playbackTimeExcludesPausesAndSendsOnlyOnce() {
        val listen = WatchMusicListen()
        val duration = 40_000L
        assertNull(listen.sample(true, 0, 100, duration))
        assertNull(listen.sample(true, 5_000, 105, duration))
        assertNull(listen.sample(false, 7_000, 107, duration))
        assertNull(listen.sample(true, 67_000, 167, duration))
        assertNull(listen.sample(true, 72_000, 172, duration))
        assertNull(listen.sample(true, 77_000, 177, duration))
        assertEquals(100L, listen.sample(true, 82_000, 182, duration))
        assertNull(listen.sample(true, 87_000, 187, duration))
    }

    @Test
    fun shortOrUnclassifiedVideosDoNotSendAListen() {
        val listen = WatchMusicListen()
        repeat(8) { index ->
            assertNull(listen.sample(true, index * 5_000L, 100 + index * 5L, if (index % 2 == 0) null else 30_000L))
        }
    }
}
