package com.anilili.universal

import org.junit.Assert.*
import org.junit.Test

class UniversalLibraryTest {
    @Test fun keepsEpisodeAndCatalogIdentitiesSeparate() {
        val title = UniversalTitle(0, UniversalKind.SERIES, "Series", imdbId = "tt1234567")
        val a = UniversalRequest(title, 1, 1)
        val b = UniversalRequest(title, 2, 1)
        val one = updateUniversalHistory(emptyList(), a, 20_000, 100_000, 1)
        val two = updateUniversalHistory(one, b, 30_000, 100_000, 2)
        val three = updateUniversalHistory(two, a, 96_000, 100_000, 3)
        assertEquals(2, three.size)
        assertFalse(three.first().resumable)
        assertEquals(b, three.single { it.resumable }.request)
        assertEquals(three, updateUniversalHistory(three, a, 0, -1, 4))
        assertNotEquals(title.libraryKey(), title.copy(kind = UniversalKind.MOVIE).libraryKey())
    }
}
