package com.anilili.universal

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class UniversalCatalogTest {
    @Test fun identityIsTypeScoped() {
        val film = CatalogEntry(id = 10378, title = "Big Buck Bunny", release_date = "2008-04-10")
        assertEquals(UniversalTitle(10378, UniversalKind.MOVIE, "Big Buck Bunny", 2008), film.identity(UniversalKind.MOVIE))
        assertNull(film.identity(UniversalKind.SERIES))
        assertNull(CatalogEntry(id = 0, name = "Invalid").identity(UniversalKind.SERIES))
    }

    @Test fun testSourceOnlyMatchesReviewedFilm() = runBlocking {
        val engine = UniversalSourceEngine(listOf(OpenFilmTestSource()))
        val film = UniversalRequest(UniversalTitle(10378, UniversalKind.MOVIE, "Big Buck Bunny"))
        val events = engine.resolve(film).toList().filterIsInstance<UniversalEvent.Found>()
        assertEquals(2, events.size)
        assertEquals(setOf("download.blender.org", "commondatastorage.googleapis.com"), events.map { it.stream.uri.host }.toSet())
        assertTrue(events.none { it.stream.downloadsAllowed })
        val tv = UniversalRequest(UniversalTitle(10378, UniversalKind.SERIES, "Unrelated series"), 1, 1)
        assertTrue(engine.resolve(tv).toList().filterIsInstance<UniversalEvent.Found>().isEmpty())
    }
}
