package com.anilili.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReanimeIdentityTest {
    @Test fun `empty duplicate cannot outrank populated catalogue`() {
        assertNull(reanimePopulatedCatalogueScore(3.0, 0, 0))
        assertNull(reanimePopulatedCatalogueScore(null, 12, 12))
        assertEquals(2.0, reanimePopulatedCatalogueScore(2.0, 12, 0)!!, 0.0)
        assertEquals(3.0, reanimePopulatedCatalogueScore(3.0, 0, 12)!!, 0.0)
        assertNull(reanimePopulatedCatalogueScore(3.0, -1, 0))
    }

    @Test fun `confirmed AniList identity ranks above title and MAL only`() {
        assertEquals(3.0, reanimeIdentityScore(100, 200, 100, null, null, 0.2)!!, 0.0)
        assertEquals(2.0, reanimeIdentityScore(100, 200, null, 200, null, 0.2)!!, 0.0)
        assertEquals(0.95, reanimeIdentityScore(100, 200, null, null, null, 0.95)!!, 0.0)
    }

    @Test fun `conflicting identity or weak title does not match`() {
        assertNull(reanimeIdentityScore(100, 200, 101, 200, null, 1.0))
        assertNull(reanimeIdentityScore(100, 200, 100, 201, null, 1.0))
        assertNull(reanimeIdentityScore(100, 200, 100, 200, 101, 1.0))
        assertNull(reanimeIdentityScore(100, 200, null, null, null, 0.4))
    }

    @Test fun `cover evidence is confined to AniList hosts`() {
        assertEquals(100, reanimeCoverAniListId("https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx100-fixture.jpg"))
        assertNull(reanimeCoverAniListId("https://anilist.co.example.test/bx100-fixture.jpg"))
        assertNull(reanimeCoverAniListId("https://example.test/bx100-fixture.jpg"))
        assertNull(reanimeCoverAniListId("http://s4.anilist.co/bx100-fixture.jpg"))
    }
}
