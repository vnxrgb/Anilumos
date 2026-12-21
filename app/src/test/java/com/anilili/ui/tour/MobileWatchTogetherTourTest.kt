package com.anilili.ui.tour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileWatchTogetherTourTest {
    @Test fun watchTogetherIntroducesRoomFeaturesWithoutStartingPlayback() {
        val steps = mobileReleaseSteps()
        val watchTogether = steps[1]
        assertEquals(TourTarget.DICE, steps.first().target)
        assertEquals("Watch Together", watchTogether.title)
        assertEquals(TourTarget.WATCH_TOGETHER, watchTogether.target)
        assertEquals("home", watchTogether.destination)
        assertTrue(watchTogether.body.contains("invitation link or code"))
        assertTrue(watchTogether.body.contains("people icon on Home"))
        assertTrue(watchTogether.body.contains("To host, open an anime episode"))
        assertTrue(watchTogether.body.contains("synchronized playback"))
        assertTrue(watchTogether.body.contains("chat and live comments"))
        assertEquals(11, steps.size)
        assertEquals("Manga Smart Downloads", steps.last().title)
    }
}
