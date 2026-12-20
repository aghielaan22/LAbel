package com.aghielaan22.label

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchFullscreenTest {
    @Test
    fun portraitCanBeRequestedEvenForAWideVideo() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            watchFullscreenOrientation(WatchFullscreenOrientation.Portrait, 16f / 9f))
    }

    @Test
    fun matchVideoChoosesOrientationAndDeviceOptionDoesNotLockTheScreen() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            watchFullscreenOrientation(WatchFullscreenOrientation.MatchVideo, 16f / 9f))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            watchFullscreenOrientation(WatchFullscreenOrientation.MatchVideo, 9f / 16f))
        assertNull(watchFullscreenOrientation(WatchFullscreenOrientation.Device, 16f / 9f))
    }
}
