package com.anilili.ui.tour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MobileReleaseTourTest {
    @Test fun `mobile walkthrough contains exactly ten distinct focused steps`() {
        val steps = mobileReleaseSteps()
        assertEquals(10, steps.size)
        assertEquals(10, steps.map { it.title }.distinct().size)
        assertEquals(listOf(
            "Discover by mood",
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
        assertEquals("downloads", steps[3].destination)
        assertEquals("manga-downloads", steps.last().destination)
        assertFalse(steps.any { it.title == "You're ready" })
    }
}
