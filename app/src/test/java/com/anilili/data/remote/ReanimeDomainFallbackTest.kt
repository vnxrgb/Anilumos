package com.anilili.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class ReanimeDomainFallbackTest {
    @Test fun `new domains are ordered and old origin is retired`() {
        assertEquals(listOf("https://reanime.cz", "https://reanime.wtf", "https://reanime.bz"), reanimeDomainOrder(null))
        assertEquals(REANIME_SITE_DOMAINS, reanimeDomainOrder("https://reanime.to"))
        assertEquals(listOf(REANIME_SITE_DOMAINS[2], REANIME_SITE_DOMAINS[0], REANIME_SITE_DOMAINS[1]), reanimeDomainOrder(REANIME_SITE_DOMAINS[2]))
    }

    @Test fun `failed and empty candidates fall through to a usable domain`() = runBlocking {
        val visited = mutableListOf<String>()
        val result = reanimeDomainFallback(null, 3, { it }) { base ->
            visited += base
            when (base) {
                REANIME_SITE_DOMAINS[0] -> throw IOException("unavailable")
                REANIME_SITE_DOMAINS[1] -> 0
                else -> 3
            }
        }
        assertEquals(REANIME_SITE_DOMAINS, visited)
        assertEquals(REANIME_SITE_DOMAINS[2] to 3, result)
    }

    @Test fun `best whole candidate wins and successful preferred origin stops search`() = runBlocking {
        val visited = mutableListOf<String>()
        val result = reanimeDomainFallback(REANIME_SITE_DOMAINS[1], 3, { it }) { base ->
            visited += base
            3
        }
        assertEquals(listOf(REANIME_SITE_DOMAINS[1]), visited)
        assertEquals(REANIME_SITE_DOMAINS[1] to 3, result)
        assertEquals(REANIME_SITE_DOMAINS[1] to 2, reanimeDomainFallback(null, 3, { it }) {
            if (it == REANIME_SITE_DOMAINS[1]) 2 else 1
        })
        assertNull(reanimeDomainFallback(null, 3, { it }) { 0 })
    }

    @Test fun `total deadline retains a completed lower rank candidate`() = runBlocking {
        val result = reanimeDomainFallback(null, 3, { it }, totalTimeoutMs = 300L) { base ->
            if (base == REANIME_SITE_DOMAINS.first()) 1 else {
                delay(5_000L)
                3
            }
        }
        assertEquals(REANIME_SITE_DOMAINS.first() to 1, result)
    }

    @Test(expected = CancellationException::class)
    fun `cancellation is never converted to a fallback`() {
        runBlocking { reanimeDomainFallback(null, 3, { it: Int -> it }) { throw CancellationException("cancel") } }
    }

    @Test fun `native playback with subtitles outranks embed fallback`() {
        assertEquals(0, reanimeResultRank(false, false, false, "sub"))
        assertEquals(1, reanimeResultRank(false, true, true, "sub"))
        assertEquals(2, reanimeResultRank(true, false, true, "sub"))
        assertEquals(3, reanimeResultRank(true, true, true, "sub"))
        assertEquals(3, reanimeResultRank(true, false, true, "dub"))
    }
}
