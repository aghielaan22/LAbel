package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchGestureTest {
    @Test
    fun onlyTheOuterFifthsControlBrightnessAndVolume() {
        assertEquals(WatchSwipeZone.Brightness, watchSwipeZone(19f, 100f))
        assertEquals(WatchSwipeZone.Center, watchSwipeZone(20f, 100f))
        assertEquals(WatchSwipeZone.Center, watchSwipeZone(50f, 100f))
        assertEquals(WatchSwipeZone.Center, watchSwipeZone(80f, 100f))
        assertEquals(WatchSwipeZone.Volume, watchSwipeZone(81f, 100f))
    }

    @Test
    fun anUnmeasuredPlayerDoesNotChangeSystemSettings() {
        assertEquals(WatchSwipeZone.Center, watchSwipeZone(0f, 0f))
    }
}
