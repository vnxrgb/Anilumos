package com.anilili.manga

import org.junit.Assert.*
import org.junit.Test

class MangaOfflinePolicyTest {
    private val chapter = MangaChapter(OPEN_COMIC_SOURCE_ID, "1", "pepper-carrot", "Chapter 1", "1", "en")

    @Test fun onlyExplicitlyLicensedPublisherChaptersAreEligible() {
        assertTrue(eligibleOfflineChapter(chapter))
        assertFalse(eligibleOfflineChapter(chapter.copy(sourceId = "engine:MANGADEX")))
        assertFalse(eligibleOfflineChapter(chapter.copy(sourceId = REVIEWED_SOURCE_ID)))
        assertFalse(eligibleOfflineChapter(chapter.copy(mangaId = "different-title")))
        assertFalse(eligibleOfflineChapter(chapter.copy(language = "ja")))
        listOf("0", "251", "01", "../1", "1.5", "").forEach { assertFalse(eligibleOfflineChapter(chapter.copy(id = it))) }
    }

    @Test fun profileStorageKeysAreStableAndIsolated() {
        assertEquals(offlineProfileKey("abc"), offlineProfileKey("abc"))
        assertNotEquals(offlineProfileKey("abc"), offlineProfileKey("def"))
        assertTrue(offlineProfileKey("../abc").matches(Regex("[a-f0-9]{64}")))
    }

    @Test fun offlineChapterRetainsOriginalProviderIdentity() {
        val restored = OfflineChapter(1, "Chapter 1", "token", OfflineState.COMPLETE, 2, 2).chapter()
        assertEquals(chapter.sourceId, restored.sourceId)
        assertEquals(chapter.mangaId, restored.mangaId)
        assertEquals(chapter.id, restored.id)
        assertEquals(chapter.language, restored.language)
    }
}
