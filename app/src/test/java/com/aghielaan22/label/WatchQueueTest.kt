package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchQueueTest {
    @Test
    fun keepsPlaylistOrderAndAddsPendingVideosOnlyOnce() {
        val first = WatchVideo("first", "First")
        val selected = WatchVideo("selected", "Selected")
        val pending = WatchVideo("later", "Later")
        assertEquals(
            listOf(first, selected, pending),
            watchPlaybackQueue(selected, listOf(first, selected.copy(title = "Old title")), listOf(selected, pending))
        )
    }

    @Test
    fun keepsSelectedVideoWhenAQueueIsFull() {
        val full = List(WATCH_PLAYLIST_LIMIT) { WatchVideo("video-$it", "Video $it") }
        val selected = WatchVideo("other", "Other")
        assertEquals(listOf(selected) + full.dropLast(1), watchPlaybackQueue(selected, full, emptyList()))
    }
}
