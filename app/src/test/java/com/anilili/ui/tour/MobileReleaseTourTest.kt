package com.anilili.ui.tour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MobileReleaseTourTest {
    @Test fun `mobile walkthrough contains exactly eleven distinct focused steps`() {
        val steps = mobileReleaseSteps()
        assertEquals(11, steps.size)
        assertEquals(11, steps.map { it.title }.distinct().size)
        assertEquals(listOf(
            "Discover by mood",
            "Watch Together",
            "Franchise Watch Order",
            "Your anime library",
            "Smart Downloads",
            "Ambient Cinema",
            "Your Anime Journal",
            "Meet Manga",
            "Discover your next read",
            "Make reading yours",
            "Manga Smart Downloads",
        ), steps.map { it.title })
        assertEquals("home", steps.first().destination)
        assertEquals(TourTarget.WATCH_TOGETHER, steps[1].target)
        assertEquals("home", steps[1].destination)
        assertEquals("downloads", steps[4].destination)
        assertEquals(TourTarget.CONTENT_SWITCH, steps[7].target)
        assertEquals("home", steps[7].destination)
        assertEquals("manga-downloads", steps.last().destination)
        assertFalse(steps.any { it.title == "You're ready" })
    }
}
