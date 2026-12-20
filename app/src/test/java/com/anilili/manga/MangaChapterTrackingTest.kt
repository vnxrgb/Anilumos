package com.anilili.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MangaChapterTrackingTest {
    @Test fun finishedChapterCreatesMissingEntryAndAdvancesReading() {
        assertEquals(MangaChapterUpdate("CURRENT", 1), mangaChapterUpdate(null, 0, 1, 10, false))
        assertEquals(MangaChapterUpdate("CURRENT", 5), mangaChapterUpdate("PLANNING", 0, 5, 10, false))
        assertEquals(MangaChapterUpdate("CURRENT", 6), mangaChapterUpdate("CURRENT", 5, 6, 10, false))
    }
    @Test fun finishedSeriesBecomesCompletedOnlyAtKnownFinalChapter() {
        assertEquals(MangaChapterUpdate("COMPLETED", 10), mangaChapterUpdate(null, 0, 10, 10, true))
        assertEquals(MangaChapterUpdate("COMPLETED", 10), mangaChapterUpdate("CURRENT", 9, 10, 10, true))
        assertEquals(MangaChapterUpdate("CURRENT", 10), mangaChapterUpdate("CURRENT", 9, 10, 10, false))
        assertEquals(MangaChapterUpdate("CURRENT", 10), mangaChapterUpdate(null, 0, 10, null, true))
    }
    @Test fun neverReopensOtherStatesOrLowersProgress() {
        for (status in listOf("PAUSED", "COMPLETED", "DROPPED", "REPEATING", "UNKNOWN")) {
            assertNull(mangaChapterUpdate(status, 0, 1, 10, false))
        }
        assertNull(mangaChapterUpdate("CURRENT", 6, 5, 10, false))
        assertNull(mangaChapterUpdate("CURRENT", 6, 6, 10, false))
        assertNull(mangaChapterUpdate(null, 0, 11, 10, true))
        assertNull(mangaChapterUpdate(null, 0, 0, 10, false))
    }
}
