package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchQualityTest {
    @Test
    fun qualityUsesHighestAvailableWithinTarget() {
        assertEquals(720, selectWatchHeight(listOf(1080, 480, 720, 360), 720))
        assertEquals(480, selectWatchHeight(listOf(1080, 480, 360), 720))
    }

    @Test
    fun qualityFallsBackToLowestAvailableAboveTarget() {
        assertEquals(720, selectWatchHeight(listOf(1080, 720), 360))
        assertNull(selectWatchHeight(listOf(0), 720))
    }

    @Test
    fun automaticUsesAdaptiveOrTheBestFixedStream() {
        val sd = WatchStream("sd", "sd", 480)
        val ultra = WatchStream("ultra", "ultra", 2160)
        val adaptive = WatchStream("hls", "hls", 0, adaptive = true)
        assertEquals(adaptive, selectWatchStream(listOf(sd, ultra, adaptive), WatchQuality.Auto.height))
        assertEquals(ultra, selectWatchStream(listOf(sd, ultra), WatchQuality.Auto.height))
        assertEquals(sd, selectWatchStream(listOf(sd, ultra, adaptive), 720))
        assertEquals(adaptive, selectWatchStream(listOf(ultra, adaptive), 720))
    }

    @Test
    fun failedRepresentationsAreExcludedFromTheNextAttempt() {
        val first = WatchStream("hls", "hls", 0, adaptive = true)
        val second = WatchStream("hi", "hi", 1080)
        val third = WatchStream("sd", "sd", 480)
        val streams = listOf(first, second, third)
        assertEquals(second, selectWatchStream(streams, WatchQuality.Auto.height, setOf(first.id)))
        assertEquals(third, selectWatchStream(streams, WatchQuality.Auto.height, setOf(first.id, second.id)))
        assertNull(selectWatchStream(streams, WatchQuality.Auto.height, streams.map { it.id }.toSet()))
    }
}
