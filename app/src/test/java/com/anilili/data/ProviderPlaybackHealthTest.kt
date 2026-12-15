package com.anilili.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderPlaybackHealthTest {
    @Test fun observedPlaybackRanksAboveUnknownButEvidenceExpires() {
        var clock = 0L
        val ranking = PlaybackHealthRanking { clock }
        val defaults = listOf("a", "b", "c", "d")
        ranking.observe("a", false)
        ranking.observe("c", true)
        assertEquals(listOf("c", "b", "d", "a"), ranking.rank(defaults))
        clock = 16 * 60_000L
        assertEquals(defaults, ranking.rank(defaults))
    }
}
