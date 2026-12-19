package com.anilili.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterNavigationTest {
    private fun ch(number: String, language: String = "en", id: String = number) =
        MangaChapter("source", id, "manga", "Chapter $number", number, language)

    @Test fun ascendingDescendingAndUnorderedHaveSameNeighbors() {
        val chapters = listOf(ch("230"), ch("231"), ch("231.5"), ch("232"))
        for (catalog in listOf(chapters, chapters.reversed(), listOf(chapters[2], chapters[0], chapters[3], chapters[1]))) {
            val (previous, next) = chapterNeighbors(chapters[1], catalog)
            assertEquals("230", previous?.chapterNumber)
            assertEquals("231.5", next?.chapterNumber)
        }
    }

    @Test fun preservesLanguageAndSkipsEqualNumberDuplicates() {
        val current = ch("231")
        val (previous, next) = chapterNeighbors(current, listOf(ch("231.00", id = "duplicate"), ch("232", "ja"), ch("233"), current))
        assertNull(previous)
        assertEquals("233", next?.chapterNumber)
    }
}
