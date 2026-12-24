package com.aghielaan22.label

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchUrlPolicyTest {
    @Test
    fun allowsOnlyEmbeddedYouTubeAndAppAssetsHosts() {
        assertTrue(WatchUrlPolicy.isAllowedPlayerUrl("https://appassets.androidplatform.net/assets/watch-player.html"))
        assertTrue(WatchUrlPolicy.isAllowedPlayerUrl("https://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertTrue(WatchUrlPolicy.isAllowedPlayerUrl("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertTrue(WatchUrlPolicy.isAllowedPlayerUrl("about:blank"))

        assertFalse(WatchUrlPolicy.isAllowedPlayerUrl("http://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertFalse(WatchUrlPolicy.isAllowedPlayerUrl("file:///android_asset/watch-player.html"))
        assertFalse(WatchUrlPolicy.isAllowedPlayerUrl("javascript:alert(1)"))
        assertFalse(WatchUrlPolicy.isAllowedPlayerUrl("https://evil.example.com/phish"))
    }

    @Test
    fun validatesExternalLinksToHttpAndHttpsOnly() {
        assertTrue(WatchUrlPolicy.isAllowedExternalUrl("https://github.com/aghielaan22/LAbel"))
        assertTrue(WatchUrlPolicy.isAllowedExternalUrl("http://example.org/info"))
        assertFalse(WatchUrlPolicy.isAllowedExternalUrl("intent://evil/#Intent;end"))
        assertFalse(WatchUrlPolicy.isAllowedExternalUrl("content://media/external/file"))
        assertFalse(WatchUrlPolicy.isAllowedExternalUrl("javascript:void(0)"))
    }

    @Test
    fun validatesSafeYouTubeWatchUrls() {
        assertTrue(WatchUrlPolicy.isSafeYouTubeWatchUrl("https://www.youtube.com/watch?v=abc123def45"))
        assertTrue(WatchUrlPolicy.isSafeYouTubeWatchUrl("https://music.youtube.com/watch?v=abc123def45"))
        assertTrue(WatchUrlPolicy.isSafeYouTubeWatchUrl("https://youtu.be/abc123def45"))
        assertFalse(WatchUrlPolicy.isSafeYouTubeWatchUrl("https://youtube.com.evil.com/watch?v=123"))
        assertFalse(WatchUrlPolicy.isSafeYouTubeWatchUrl("http://youtu.be/abc123def45"))
    }
}
