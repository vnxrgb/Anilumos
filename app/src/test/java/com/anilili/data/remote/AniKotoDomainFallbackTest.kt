package com.anilili.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AniKotoDomainFallbackTest {
    @Test fun `primary and backup domains retain configured order`() {
        assertEquals(listOf(
            "https://anikoto.me",
            "https://anikototv.bz",
            "https://anikototv.se",
            "https://anikoto.cz",
            "https://anikoto.net",
            "https://aniyan.to",
        ), anikotoDomainOrder(null))
    }

    @Test fun `last successful candidate is tried first without duplicates`() {
        val preferred = "https://anikoto.cz"
        val order = anikotoDomainOrder(preferred)
        assertEquals(preferred, order.first())
        assertEquals(6, order.distinct().size)
        assertEquals(ANIKOTO_SITE_DOMAINS.toSet(), order.toSet())
    }

    @Test fun `unknown remembered domains are not accepted`() {
        val unknown = "https://example.invalid"
        assertFalse(anikotoDomainOrder(unknown).contains(unknown))
        assertEquals(ANIKOTO_SITE_DOMAINS, anikotoDomainOrder(unknown))
    }

    @Test fun `a site response or tracks without native HLS never win`() {
        assertEquals(0, anikotoResultRank(false, false, "sub"))
        assertEquals(0, anikotoResultRank(false, true, "sub"))
        assertEquals(1, anikotoResultRank(true, false, "sub"))
        assertEquals(2, anikotoResultRank(true, true, "sub"))
        assertEquals(2, anikotoResultRank(true, false, "dub"))
    }
}
