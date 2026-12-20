package com.aghielaan22.label

internal data class WatchMusicTrack(val song: Song, val durationMs: Long)

/** Counts wall-clock time spent playing, so seeks and playback speed don't inflate a listen. */
internal class WatchMusicListen {
    private var lastPlayingAt: Long? = null
    private var startedAtSeconds: Long? = null
    private var playedMs = 0L
    private var submitted = false

    fun sample(playing: Boolean, elapsedMs: Long, nowSeconds: Long, durationMs: Long?): Long? {
        if (submitted) return null
        if (!playing) {
            pause()
            return null
        }
        if (startedAtSeconds == null) startedAtSeconds = nowSeconds
        lastPlayingAt?.let { playedMs += (elapsedMs - it).coerceIn(0L, 5_500L) }
        lastPlayingAt = elapsedMs
        if (durationMs == null || durationMs <= 30_000 || playedMs < minOf(durationMs / 2, 240_000L)) return null
        submitted = true
        return startedAtSeconds
    }

    fun pause() {
        lastPlayingAt = null
    }
}
