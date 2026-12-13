package com.anilili.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaSmartDownloadsTest {
    private fun chapter(n: String, lang: String = "en", id: String = n, groups: List<String> = listOf("A")) =
        MangaChapter("engine:example", id, "title", n, n, lang, groups)

    @Test fun `orders fractional chapters and preserves language`() {
        val current = chapter("1")
        val rows = listOf(chapter("3"), chapter("2"), chapter("1.5"), current, chapter("1.2", "ja"))
        assertEquals(listOf("1.5", "2"), MangaSmartDownloads.upcoming(current, rows, 2).map { it.id })
    }

    @Test fun `does not guess ambiguous scanlations`() {
        val current = chapter("1")
        val rows = listOf(current, chapter("2", id = "b", groups = listOf("B")),
            chapter("2", id = "c", groups = listOf("C")), chapter("3"))
        assertTrue(MangaSmartDownloads.upcoming(current, rows, 3).isEmpty())
    }

    @Test fun `uses matching scanlation when multiple entries exist`() {
        val current = chapter("1")
        val rows = listOf(current, chapter("2", id = "same"), chapter("2", id = "other", groups = listOf("B")))
        assertEquals(listOf("same"), MangaSmartDownloads.upcoming(current, rows, 1).map { it.id })
    }

    @Test fun `requires current chapter in provider catalog`() {
        assertTrue(MangaSmartDownloads.upcoming(chapter("1"), listOf(chapter("2")), 5).isEmpty())
    }
}
