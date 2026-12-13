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

    @Test fun `all distinct servers of requested audio are retained with original preference`() {
        val html = """
            <div data-type="sub">
                <li data-link-id="hd2" data-sv-id="h2">HD-2</li>
                <li data-link-id="vid2" data-sv-id="e54">Vidstream-2</li>
                <li data-link-id="hd1" data-sv-id="h1">HD-1</li>
                <li data-link-id="vid1" data-sv-id="v1">Vidstream-1</li>
                <li data-link-id="vid2" data-sv-id="e54">Vidstream-2</li>
            </div>
            <div data-type="dub">
                <li data-link-id="dub1">HD-1</li>
            </div>
        """.trimIndent()
        assertEquals(listOf("vid2", "hd2", "hd1", "vid1"), anikotoServerLinks(html, "sub"))
        assertEquals(listOf("dub1"), anikotoServerLinks(html, "dub"))
        assertEquals(emptyList<String>(), anikotoServerLinks(html, "other"))
        assertEquals("vid2", anikotoServerLink(html, "sub"))
    }

    @Test fun `a site response or tracks without native HLS never win`() {
        assertEquals(0, anikotoResultRank(false, false, "sub"))
        assertEquals(0, anikotoResultRank(false, true, "sub"))
        assertEquals(1, anikotoResultRank(true, false, "sub"))
        assertEquals(2, anikotoResultRank(true, true, "sub"))
        assertEquals(2, anikotoResultRank(true, false, "dub"))
    }
}
