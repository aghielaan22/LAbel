package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchRecoveryTest {
    @Test
    fun boundsSourceRecoveryUntilAnExplicitRetry() {
        val recovery = WatchRecovery()
        fun next() = recovery.next(true, false, false, false, true, true, true)
        assertEquals(WatchRecoveryStep.TryAnotherStream, next())
        assertEquals(WatchRecoveryStep.TryAnotherStream, next())
        assertEquals(WatchRecoveryStep.RefreshSource, next())
        assertEquals(WatchRecoveryStep.OpenEmbed, next())
        assertEquals(WatchRecoveryStep.ShowError, next())
        recovery.reset()
        assertEquals(WatchRecoveryStep.TryAnotherStream, next())
    }

    @Test
    fun offlineDoesNotConsumeAttemptsAndDeviceFilesStayLocal() {
        val recovery = WatchRecovery()
        assertEquals(WatchRecoveryStep.WaitForNetwork, recovery.next(false, false, false, false, true, true, true))
        assertEquals(WatchRecoveryStep.TryAnotherStream, recovery.next(true, false, false, false, true, true, true))
        assertEquals(WatchRecoveryStep.TurnOffEffects, recovery.next(false, true, true, true, false, false, false))
        assertEquals(WatchRecoveryStep.ShowError, recovery.next(false, true, true, true, false, false, false))
    }

    @Test
    fun sourceFailureDoesNotTurnOffEffects() {
        val recovery = WatchRecovery()
        assertEquals(WatchRecoveryStep.RefreshSource, recovery.next(true, false, false, true, false, true, false))
        assertEquals(WatchRecoveryStep.TurnOffEffects, recovery.next(true, false, true, true, false, true, false))
    }

    @Test
    fun preservesCheckpointWhenSourceTimelineIsTemporarilyLost() {
        assertEquals(75_000L, watchResumePosition(75_000, 0, false))
        assertEquals(0L, watchResumePosition(75_000, 0, true))
        assertEquals(75_000L, watchResumePosition(75_000, -1, true))
        assertEquals(0L, watchResumePosition(-5, -1, false))
    }
}
