package com.anilili.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReaderSubtitleTranslationTest {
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
