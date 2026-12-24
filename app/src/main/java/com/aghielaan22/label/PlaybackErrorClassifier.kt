package com.aghielaan22.label

enum class PlaybackErrorKind {
    OFFLINE,
    TRANSIENT_HTTP,
    UNAVAILABLE,
    EXTRACTION_FAILED,
    CANCELLED
}

/**
 * Pure error classification and bounded exponential backoff policy
 * for stream/catalog resolution.
 */
object PlaybackErrorClassifier {
    fun classify(
        isOnline: Boolean,
        httpCode: Int? = null,
        isCancelled: Boolean = false,
        message: String? = null
    ): PlaybackErrorKind = when {
        isCancelled -> PlaybackErrorKind.CANCELLED
        !isOnline -> PlaybackErrorKind.OFFLINE
        httpCode in setOf(403, 408, 410, 429, 500, 502, 503, 504) -> PlaybackErrorKind.TRANSIENT_HTTP
        message?.contains("unavailable", ignoreCase = true) == true ||
            message?.contains("age-restricted", ignoreCase = true) == true ||
            message?.contains("private video", ignoreCase = true) == true -> PlaybackErrorKind.UNAVAILABLE
        else -> PlaybackErrorKind.EXTRACTION_FAILED
    }

    fun shouldRetry(kind: PlaybackErrorKind, attempt: Int, maxAttempts: Int = 2): Boolean =
        attempt < maxAttempts && (kind == PlaybackErrorKind.TRANSIENT_HTTP || kind == PlaybackErrorKind.EXTRACTION_FAILED)

    fun backoffMs(attempt: Int, baseMs: Long = 500L, maxMs: Long = 4_000L): Long {
        if (attempt <= 0) return baseMs
        val shift = attempt.coerceAtMost(4)
        return (baseMs shl shift).coerceAtMost(maxMs)
    }

    fun userMessage(kind: PlaybackErrorKind): String = when (kind) {
        PlaybackErrorKind.OFFLINE -> "You're offline. Check your connection or play a cached song."
        PlaybackErrorKind.TRANSIENT_HTTP -> "YouTube had a temporary hiccup. Retrying playback..."
        PlaybackErrorKind.UNAVAILABLE -> "This track is unavailable or age-restricted on YouTube."
        PlaybackErrorKind.EXTRACTION_FAILED -> "Couldn't load this audio stream right now. Try again."
        PlaybackErrorKind.CANCELLED -> "Playback cancelled."
    }
}
