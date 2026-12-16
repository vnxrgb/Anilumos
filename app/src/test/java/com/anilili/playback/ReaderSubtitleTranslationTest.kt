package com.anilili.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReaderSubtitleTranslationTest {
    @Test fun normalizesSubtitleTrackLanguages() {
        assertEquals("en", com.anilili.data.translation.translationSourceHint("eng"))
        assertEquals("ja", com.anilili.data.translation.translationSourceHint("jpn"))
        assertEquals("zh", com.anilili.data.translation.translationSourceHint("chi"))
        assertEquals("en", com.anilili.data.translation.translationSourceHint("und", "English (CC)"))
        assertEquals("es", com.anilili.data.translation.translationSourceHint("und", "Spanish Latin America"))
        assertNull(com.anilili.data.translation.translationSourceHint("und", "Unknown"))
    }

    @Test fun keepsTimingsAndTranslatesRepeatedLineOnce() = runBlocking {
        val raw = "1\n00:00:01,000 --> 00:00:02,000\nHello\n\n2\n00:00:03,000 --> 00:00:04,000\nHello\n"
        val translated = translateSubtitleText(raw) { lines -> assertEquals(listOf("Hello"), lines); listOf("Hola") }
        assertTrue(translated.contains("00:00:01,000 --> 00:00:02,000"))
        assertTrue(translated.contains("00:00:03,000 --> 00:00:04,000"))
        assertEquals(2, Regex("Hola").findAll(translated).count())
    }

    @Test fun rejectsCueInjection() = runBlocking {
        val raw = "WEBVTT\n\n00:01.000 --> 00:02.000\nHello\n"
        assertTrue(runCatching { translateSubtitleText(raw) { listOf("00:01 --> 00:05") } }.isFailure)
    }
}
