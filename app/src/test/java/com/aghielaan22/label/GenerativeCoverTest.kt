package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerativeCoverTest {

    @Test
    fun sameTrackProducesIdenticalCoverSpec() {
        val a = GenerativeCover.specFor(key = "yt_abc123", title = "Midnight City", artist = "M83")
        val b = GenerativeCover.specFor(key = "yt_abc123", title = "Midnight City", artist = "M83")
        assertEquals(a, b)
    }

    @Test
    fun differentTracksDistributeAcrossSpecs() {
        val specs = (0 until 20).map { i ->
            GenerativeCover.specFor(key = "track_$i", title = "Song $i", artist = "Artist $i")
        }
        val uniquePalettes = specs.map { it.palette }.toSet()
        val uniquePatterns = specs.map { it.pattern }.toSet()
        assertTrue("Expected multiple palettes across 20 tracks", uniquePalettes.size >= 3)
        assertTrue("Expected multiple patterns across 20 tracks", uniquePatterns.size >= 3)
        assertNotEquals(specs[0].seed, specs[1].seed)
    }

    @Test
    fun monogramUsesInitialsOrFallback() {
        assertEquals("MC", GenerativeCover.monogramFor("Midnight City", "M83"))
        assertEquals("BL", GenerativeCover.monogramFor("Blinding", "The Weeknd"))
        assertEquals("M8", GenerativeCover.monogramFor("", "M83"))
        assertEquals("♪", GenerativeCover.monogramFor("", ""))
    }
}
