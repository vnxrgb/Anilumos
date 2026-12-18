package com.anilili.universal

import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList

class HostedMovieSourcesTest {
    private val movie = UniversalRequest(UniversalTitle(42, UniversalKind.MOVIE, "Fixture"))
    private val tv = UniversalRequest(UniversalTitle(42, UniversalKind.SERIES, "Fixture"), 2, 3)

    @Test fun allSevenProvidersUseReviewedHttpsAndSeparateMovieEpisodePaths() {
        assertEquals(7, HostedMovieProvider.entries.size)
        for (provider in HostedMovieProvider.entries) {
            val a = provider.playerUri(42, movie)
            val b = provider.playerUri(42, tv)
            assertTrue(a.isReviewedHttps(setOf(provider.domain)))
            assertTrue(b.isReviewedHttps(setOf(provider.domain)))
            assertNotEquals(a, b)
        }
    }

    @Test fun directTmdbIdResolvesWithoutMetadataCredential() = runBlocking {
        val sources = HostedMovieSources(UniversalTmdbMapping(null))
        val results = sources.streams(tv).toList()
        assertEquals(7, results.size)
        assertTrue(results.all { it.format == UniversalFormat.EMBED && !it.downloadsAllowed })
        val imdb = UniversalRequest(UniversalTitle(0, UniversalKind.MOVIE, "Fixture", imdbId = "tt1234567"))
        assertTrue(sources.streams(imdb).toList().isEmpty())
    }
}
