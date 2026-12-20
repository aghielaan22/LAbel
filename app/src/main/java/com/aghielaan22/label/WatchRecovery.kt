package com.aghielaan22.label

internal enum class WatchRecoveryStep {
    WaitForNetwork, TurnOffEffects, TryAnotherStream, RefreshSource, OpenEmbed, ShowError
}

/** One bounded sequence per video. A short READY transition never renews failed attempts. */
internal class WatchRecovery {
    private var effectsAttempted = false
    private var alternateAttempts = 0
    private var refreshAttempted = false
    private var embedOpened = false

    fun next(
        online: Boolean,
        local: Boolean,
        renderFailure: Boolean,
        hasEffects: Boolean,
        hasAlternative: Boolean,
        canRefresh: Boolean,
        canEmbed: Boolean
    ): WatchRecoveryStep = when {
        renderFailure && hasEffects && !effectsAttempted -> {
            effectsAttempted = true
            WatchRecoveryStep.TurnOffEffects
        }
        local -> WatchRecoveryStep.ShowError
        !online -> WatchRecoveryStep.WaitForNetwork
        hasAlternative && alternateAttempts < 2 -> {
            alternateAttempts++
            WatchRecoveryStep.TryAnotherStream
        }
        canRefresh && !refreshAttempted -> {
            refreshAttempted = true
            WatchRecoveryStep.RefreshSource
        }
        canEmbed && !embedOpened -> {
            embedOpened = true
            WatchRecoveryStep.OpenEmbed
        }
        else -> WatchRecoveryStep.ShowError
    }

    fun reset() {
        effectsAttempted = false
        alternateAttempts = 0
        refreshAttempted = false
        embedOpened = false
    }
}

internal fun watchResumePosition(checkpoint: Long, position: Long, seekableTimeline: Boolean): Long =
    if (seekableTimeline && position >= 0L) position else checkpoint.coerceAtLeast(0L)

internal enum class WatchSwipeZone { Brightness, Center, Volume }

internal fun watchSwipeZone(startX: Float, width: Float): WatchSwipeZone {
    if (width <= 0f) return WatchSwipeZone.Center
    val fraction = startX / width
    return when {
        fraction < 0.20f -> WatchSwipeZone.Brightness
        fraction > 0.80f -> WatchSwipeZone.Volume
        else -> WatchSwipeZone.Center
    }
}
