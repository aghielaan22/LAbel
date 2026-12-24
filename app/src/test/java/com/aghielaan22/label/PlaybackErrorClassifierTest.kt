package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorClassifierTest {
    @Test
    fun classifiesErrorsAndControlsRetriesProperly() {
        assertEquals(PlaybackErrorKind.CANCELLED, PlaybackErrorClassifier.classify(isOnline = true, isCancelled = true))
        assertEquals(PlaybackErrorKind.OFFLINE, PlaybackErrorClassifier.classify(isOnline = false))
        assertEquals(PlaybackErrorKind.TRANSIENT_HTTP, PlaybackErrorClassifier.classify(isOnline = true, httpCode = 403))
        assertEquals(PlaybackErrorKind.UNAVAILABLE, PlaybackErrorClassifier.classify(isOnline = true, message = "Video is age-restricted"))
        assertEquals(PlaybackErrorKind.EXTRACTION_FAILED, PlaybackErrorClassifier.classify(isOnline = true, message = "oops"))

        assertTrue(PlaybackErrorClassifier.shouldRetry(PlaybackErrorKind.TRANSIENT_HTTP, attempt = 0))
        assertFalse(PlaybackErrorClassifier.shouldRetry(PlaybackErrorKind.TRANSIENT_HTTP, attempt = 2))
        assertFalse(PlaybackErrorClassifier.shouldRetry(PlaybackErrorKind.CANCELLED, attempt = 0))
        assertFalse(PlaybackErrorClassifier.shouldRetry(PlaybackErrorKind.UNAVAILABLE, attempt = 0))
        assertFalse(PlaybackErrorClassifier.shouldRetry(PlaybackErrorKind.OFFLINE, attempt = 0))

        assertTrue(PlaybackErrorClassifier.backoffMs(1) > PlaybackErrorClassifier.backoffMs(0))
        assertEquals(4_000L, PlaybackErrorClassifier.backoffMs(10))
    }
}
