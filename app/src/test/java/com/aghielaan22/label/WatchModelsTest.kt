package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchModelsTest {
    private val id = "M7lc1UVf-VE"

    @Test
    fun shareTextFindsVideoAndPreservesPlaylistAndTimestamp() {
        assertEquals(
            WatchLink.Video(id, 83, "PL_abcdef"),
            watchLink("Watch this: https://youtu.be/$id?list=PL_abcdef&t=1m23s")
        )
        assertNull(watchLink("https://www.youtube.com/shorts/$id#t=55"))
        assertEquals(WatchLink.Video(id, 0, null), watchLink("https://m.youtube.com/live/$id"))
    }

    @Test
    fun sharedChannelsAndPlaylistsNormalizeToPublicYouTube() {
        assertEquals(
            WatchLink.Channel("https://www.youtube.com/@example.artist"),
            watchLink("https://www.youtube.com/@example.artist/videos?si=something")
        )
        assertEquals(WatchLink.Playlist("PLabc_012345"), watchLink("https://music.youtube.com/playlist?list=PLabc_012345"))
    }

    @Test
    fun rejectsLookalikesArbitraryUrlsAndUnsafeIds() {
        assertNull(watchLink("https://youtube.com.evil.test/watch?v=$id"))
        assertNull(watchLink("https://youtube.com@elsewhere.test/watch?v=$id"))
        assertNull(watchLink("https://elsewhere.test@youtube.com/watch?v=$id"))
        assertNull(watchLink("https://www.youtube.com:8443/watch?v=$id"))
        assertNull(watchLink("https://www.youtube.com/watch?v=%3Cscript%3E"))
        assertNull(watchLink("https://www.youtube.com/redirect?q=youtu.be/$id"))
    }

    @Test
    fun playlistImportAcceptsPlaylistAndVideoShareLinks() {
        val playlist = "PLabcdefgh123"
        assertEquals(playlist, watchPlaylistId("https://www.youtube.com/playlist?si=abc&list=$playlist"))
        assertEquals(playlist, watchPlaylistId("https://youtu.be/dQw4w9WgXcQ?list=$playlist&t=4"))
        assertNull(watchPlaylistId("https://youtu.be/dQw4w9WgXcQ"))
        assertNull(watchPlaylistId("https://example.com/playlist?list=$playlist"))
    }
}
