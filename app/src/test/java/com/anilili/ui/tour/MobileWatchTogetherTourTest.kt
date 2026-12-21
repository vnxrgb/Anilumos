package com.anilili.ui.tour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileWatchTogetherTourTest {
    @Test fun watchTogetherIntroducesRoomFeaturesWithoutStartingPlayback() {
        val steps = mobileReleaseSteps()
        val first = steps.first()
        assertEquals("Watch Together", first.title)
        assertNull(first.target)
        assertEquals("home", first.destination)
        assertTrue(first.body.contains("invitation link or code"))
        assertTrue(first.body.contains("synchronized playback"))
        assertTrue(first.body.contains("chat and live comments"))
        assertEquals(11, steps.size)
        assertEquals("Manga Smart Downloads", steps.last().title)
    }
}
