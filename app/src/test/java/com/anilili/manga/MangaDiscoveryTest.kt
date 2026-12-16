package com.anilili.manga

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class MangaDiscoveryTest {
    @Test fun paginationUsesRawPageAndRejectsAdultOrUnknown() {
        val page = Json.parseToJsonElement("""{"pageInfo":{"hasNextPage":true},"media":[
            {"id":1,"isAdult":false,"title":{"userPreferred":"Example"},"countryOfOrigin":"KR","chapters":12,
             "externalLinks":[{"site":"Official","type":"STREAMING","url":"https://www.webtoons.com/en/example"},{"site":"Other","type":"STREAMING","url":"https://unreviewed.example/read"}]},
            {"id":2,"isAdult":true,"title":{"userPreferred":"Excluded"}},
            {"id":3,"title":{"userPreferred":"Unknown"}}
        ]}""").jsonObject
        val result = decodeDiscoveryPage(page, 24, 24)
        assertEquals(48, result.nextOffset)
        assertEquals(1, result.items.size)
        assertEquals(MangaKind.MANHWA, result.items.single().kind)
        assertEquals(12, result.items.single().knownChapterCount)
        assertEquals(1, result.items.single().officialLinks.size)
    }
    @Test fun mangaPresentationUsesOnlyReportedScoresAndCounts() {
        val page = Json.parseToJsonElement("""{"media":[
            {"id":1,"isAdult":false,"title":{"english":"Example"},"averageScore":87,"popularity":12345,"chapters":24},
            {"id":2,"isAdult":false,"title":{"english":"Unknown"},"averageScore":101,"popularity":0,"chapters":0},
            {"id":3,"isAdult":true,"title":{"english":"Excluded"},"averageScore":90}
        ]}""").jsonObject
        val titles = decodeDiscoveryPage(page, 0, 24).items
        assertEquals(2, titles.size)
        assertEquals(87, titles[0].averageScore)
        assertEquals(12345, titles[0].popularity)
        assertEquals(24, titles[0].knownChapterCount)
        assertNull(titles[1].averageScore)
        assertNull(titles[1].popularity)
        assertNull(titles[1].knownChapterCount)
    }
    @Test fun artworkUsesExtraLargePostersAndSeparateLandscapeBanners() {
        val page = Json.parseToJsonElement("""{"media":[
            {"id":1,"isAdult":false,"title":{"english":"Example"},
             "coverImage":{"large":"https://s4.anilist.co/large.jpg","extraLarge":"https://s4.anilist.co/extra.jpg"},
             "bannerImage":"https://s4.anilist.co/banner.jpg"}
        ]}""").jsonObject
        val title = decodeDiscoveryPage(page, 0, 24).items.single()
        val large = "https://s4.anilist.co/large.jpg"
        val extra = "https://s4.anilist.co/extra.jpg"
        val banner = "https://s4.anilist.co/banner.jpg"
        assertEquals(listOf(extra, large, banner), title.catalogueArtworkCandidates(false, true))
        assertEquals(listOf(extra, large, banner), title.catalogueArtworkCandidates(true, true))
        assertEquals(listOf(banner, extra, large), title.catalogueArtworkCandidates(true, false))
        assertEquals(listOf(large), title.copy(bannerUrl = null, largeCoverUrl = "https://untrusted.example/cover.jpg").catalogueArtworkCandidates(true, false))
    }

    @Test fun publicationCalendarRejectsPartialAndInvalidDates() {
        val page = Json.parseToJsonElement("""{"media":[
            {"id":1,"isAdult":false,"title":{"english":"Complete"},"startDate":{"year":2026,"month":12,"day":8}},
            {"id":2,"isAdult":false,"title":{"english":"Partial"},"startDate":{"year":2026,"month":12}},
            {"id":3,"isAdult":false,"title":{"english":"Invalid"},"startDate":{"year":2026,"month":2,"day":30}}
        ]}""").jsonObject
        val titles = decodeDiscoveryPage(page, 0, 24).items
        assertEquals("2026-12-08", titles[0].publicationDate)
        assertNull(titles[1].publicationDate)
        assertNull(titles[2].publicationDate)
    }

    @Test fun mangaNotificationsOnlyReportKnownMetadataChanges() {
        assertNull(mangaUpdateMessage(null, 12, null, "RELEASING"))
        assertNull(mangaUpdateMessage(12, null, "RELEASING", "RELEASING"))
        assertNull(mangaUpdateMessage(12, 11, "RELEASING", "RELEASING"))
        assertNotNull(mangaUpdateMessage(12, 13, "RELEASING", "RELEASING"))
        assertNotNull(mangaUpdateMessage(12, 12, "RELEASING", "FINISHED"))
    }

    @Test fun onlyWholePositiveChapterNumbersCanAdvanceTracking() {
        assertEquals(12, completedMangaChapter("12.0"))
        assertNull(completedMangaChapter("12.5"))
        assertNull(completedMangaChapter("Prologue"))
        assertNull(completedMangaChapter("0"))
        assertNull(completedMangaChapter("NaN"))
    }

    @Test fun scopedImageAndPublisherLinks() {
        assertNotNull(catalogueImage("https://s4.anilist.co/file/cover.jpg"))
        assertNull(catalogueImage("https://s4.anilist.co.example/cover.jpg"))
        assertNull(officialCatalogueLink("http://www.viz.com/read","Bad"))
        assertNull(officialCatalogueLink("https://user@www.viz.com/read","Bad"))
        assertEquals("Heading", cleanMangaDescription("**Heading**"))
    }

    @Test fun savedCatalogueReferenceLoadsExactFullDetails() = kotlinx.coroutines.runBlocking {
        val stub = MangaTitle(MangaDiscoverySource.ID, "42", "Example", "", null)
        val full = stub.copy(description = "Synopsis", kind = MangaKind.MANGA, genres = listOf("Action"),
            year = 1987, status = "FINISHED", knownChapterCount = 407, averageScore = 78,
            popularity = 15711, publicationDate = "1987-08-19", alternativeTitles = listOf("Alternate"))
        val result = resolveCatalogueDetails(stub) { id -> assertEquals(42, id); full }
        assertEquals(full.copy(catalogueDetailsLoaded = true), result)
        assertEquals(result, resolveCatalogueDetails(result) { error("Already complete") })
    }

    @Test fun unavailableOrMismatchedCatalogueReferenceCannotBecomeComplete() = kotlinx.coroutines.runBlocking {
        val stub = MangaTitle(MangaDiscoverySource.ID, "42", "Example", "", null)
        assertTrue(runCatching { resolveCatalogueDetails(stub) { null } }.isFailure)
        assertTrue(runCatching { resolveCatalogueDetails(stub) { stub.copy(id = "43") } }.isFailure)
        assertTrue(runCatching { resolveCatalogueDetails(stub) { stub.copy(sourceId = "engine:example") } }.isFailure)
    }

    @Test fun providerResumeRetainsOriginalIdentityAndDoesNotFetchCatalogue() = kotlinx.coroutines.runBlocking {
        val provider = MangaTitle("engine:example", "provider-title", "Example", "", null)
        assertEquals(provider, resolveCatalogueDetails(provider) { error("Provider resume must not load catalogue") })
    }
}
