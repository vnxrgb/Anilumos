package com.anilili.universal

import org.junit.Assert.*
import org.junit.Test

class CinemetaCatalogTest {
    @Test fun identitiesAreScopedAndAdultGenreIsExcluded() {
        val movie = CinemaItem("tt1234567", "movie", "Fixture", releaseInfo = "2025")
        val title = requireNotNull(movie.identity(UniversalKind.MOVIE))
        assertEquals("tt1234567", title.imdbId)
        assertEquals(0, title.tmdbId)
        assertEquals(2025, title.year)
        assertNull(movie.identity(UniversalKind.SERIES))
        assertNull(movie.copy(genres = listOf("Adult")).identity(UniversalKind.MOVIE))
        assertFalse(OpenFilmTestSource().supports(UniversalRequest(title)))
    }
    @Test fun episodesAreSortedAndDeduplicated() {
        val item = CinemaItem("tt1234567", "series", "Fixture", videos = listOf(
            CinemaEpisode(2, 3), CinemaEpisode(1, 2), CinemaEpisode(1, 1), CinemaEpisode(1, 2),
            CinemaEpisode(0, 1), CinemaEpisode(1, 0)))
        assertEquals(listOf(0, 1, 2), item.seasons())
        assertEquals(listOf(1, 2), item.episodes(1).map { it.episode })
    }
}
