package com.anilili.ui.watch

import android.content.pm.ActivityInfo
import org.junit.Assert.*
import org.junit.Test

class PlayerOrientationPolicyTest {
    @Test fun phoneKeepsOrientationOwnershipAcrossRotation() {
        assertTrue(playerManagesOrientation(360, false, false))
        assertTrue(playerManagesOrientation(411, false, false))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, playerRequestedOrientation(true))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, playerRequestedOrientation(false))
    }

    @Test fun tabletTvAndSplitScreenDoNotForceOrientation() {
        assertFalse(playerManagesOrientation(600, false, false))
        assertFalse(playerManagesOrientation(800, false, false))
        assertFalse(playerManagesOrientation(360, true, false))
        assertFalse(playerManagesOrientation(360, false, true))
    }
}
