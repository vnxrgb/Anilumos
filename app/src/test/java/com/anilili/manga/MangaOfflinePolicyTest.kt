package com.anilili.manga

import org.junit.Assert.*
import org.junit.Test

class MangaOfflinePolicyTest {
    private val chapter = MangaChapter(OPEN_COMIC_SOURCE_ID, "1", "pepper-carrot", "Chapter 1", "1", "en")

    @Test fun eligibleReadingAdaptersAndLegacyOpenComic() {
        assertTrue(eligibleOfflineChapter(chapter))
        assertTrue(eligibleOfflineChapter(chapter.copy(sourceId = "engine:MANGADEX")))
        assertTrue(eligibleOfflineChapter(chapter.copy(sourceId = REVIEWED_SOURCE_ID)))
        assertFalse(eligibleOfflineChapter(chapter.copy(sourceId = MangaDiscoverySource.ID)))
        assertFalse(eligibleOfflineChapter(chapter.copy(sourceId = LocalMangaSource.ID)))
        assertFalse(eligibleOfflineChapter(chapter.copy(mangaId = "different-title")))
        assertFalse(eligibleOfflineChapter(chapter.copy(language = "ja")))
        listOf("0", "251", "01", "../1", "1.5", "").forEach { assertFalse(eligibleOfflineChapter(chapter.copy(id = it))) }
    }
    @Test fun keysSeparateProviderTitleChapterAndLanguage() {
        val engine = chapter.copy(sourceId = "engine:MANGADEX", id = "chapter:123")
        val key = offlineChapterKey(engine)
        assertEquals("1", offlineChapterKey(chapter))
        assertTrue(validOfflineKey(key))
        assertNotEquals(key, offlineChapterKey(engine.copy(sourceId = "engine:CHIKARI")))
        assertNotEquals(key, offlineChapterKey(engine.copy(mangaId = "another")))
        assertNotEquals(key, offlineChapterKey(engine.copy(id = "chapter:124")))
        assertNotEquals(key, offlineChapterKey(engine.copy(language = "ja")))
        assertFalse(validOfflineKey("../1"))
    }
    @Test fun profileStorageKeysAreStableAndIsolated() {
        assertEquals(offlineProfileKey("abc"), offlineProfileKey("abc"))
        assertNotEquals(offlineProfileKey("abc"), offlineProfileKey("def"))
        assertTrue(offlineProfileKey("../abc").matches(Regex("[a-f0-9]{64}")))
    }
    @Test fun offlineChapterRetainsOriginalProviderIdentity() {
        val engine = chapter.copy(sourceId = "engine:CHIKARI", mangaId = "title-10", id = "chapter-1", language = "und")
        val title = MangaTitle(engine.sourceId, engine.mangaId, "Title", "", null)
        val restored = OfflineChapter(title, engine, "token", OfflineState.COMPLETE, 2, 2).chapter()
        assertEquals(engine, restored)
    }
}
