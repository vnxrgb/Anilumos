package com.anilili.universal

import org.junit.Assert.*
import org.junit.Test

class UniversalTmdbMappingTest {
    @Test fun mapsOnlyMatchingMediaKind() {
        val movie = wikidataIdQuery("tt1234567", UniversalKind.MOVIE)
        val tv = wikidataIdQuery("tt1234567", UniversalKind.SERIES)
        assertTrue(movie.contains("wdt:P345"))
        assertTrue(movie.contains("wdt:P4947"))
        assertTrue(tv.contains("wdt:P4983"))
        assertFalse(tv.contains("wdt:P4947"))
        assertTrue(runCatching { wikidataIdQuery("bad-id", UniversalKind.MOVIE) }.isFailure)
    }

    @Test fun acceptsOneExactIdAndRejectsAmbiguity() {
        assertEquals(42, parseWikidataTmdbId("""{"results":{"bindings":[{"tmdb":{"value":"42"}},{"tmdb":{"value":"42"}}]}}"""))
        assertNull(parseWikidataTmdbId("""{"results":{"bindings":[{"tmdb":{"value":"42"}},{"tmdb":{"value":"43"}}]}}"""))
        assertNull(parseWikidataTmdbId("""{"results":{"bindings":[]}}"""))
        assertNull(parseWikidataTmdbId("""{"results":{"bindings":[{"tmdb":{"value":"0"}}]}}"""))
    }
}
