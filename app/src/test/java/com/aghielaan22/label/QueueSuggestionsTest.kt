package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueSuggestionsTest {
    @Test
    fun autoplayExcludesExistingVideoAliasesAndDuplicateRecordings() {
        val playing = Song("https://music.youtube.com/watch?v=AbCdEfGhI_1", "Song", "Artist")
        val alias = playing.copy(id = "https://www.youtube.com/watch?v=AbCdEfGhI_1&list=RDAbCdEfGhI_1")
        val anotherUpload = Song("https://youtu.be/AbCdEfGhI_2", " Song ", "Artist - Topic")
        val next = Song("https://youtu.be/AbCdEfGhI_3", "Next", "Artist")
        assertEquals(listOf(next), uniqueSuggestions(listOf(alias, anotherUpload, next), listOf(playing)))
    }

    @Test
    fun discoveryQueueKeepsTheExactVersionTappedByTheListener() {
        val earlier = Song("https://www.youtube.com/watch?v=AbCdEfGhI_1", "Song", "Artist")
        val selected = earlier.copy(id = "https://music.youtube.com/watch?v=AbCdEfGhI_1")
        val another = Song("https://youtu.be/AbCdEfGhI_2", "Next", "Artist")
        assertEquals(listOf(selected, another), uniqueSuggestions(listOf(earlier, selected, another), preferred = selected))
    }
}
