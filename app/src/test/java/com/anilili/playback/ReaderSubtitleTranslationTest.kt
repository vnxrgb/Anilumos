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

    @Test fun joinsUnfinishedSentenceAndKeepsOriginalCueWindows() = runBlocking {
        val raw = "1\n00:00:01,000 --> 00:00:02,000\nI wanted to\n\n2\n00:00:02,100 --> 00:00:04,000\ntell you the truth.\n"
        val result = translateSubtitleText(raw) { lines ->
            assertEquals(listOf("I wanted to tell you the truth."), lines)
            listOf("Je voulais te dire la vérité.")
        }
        assertTrue(result.contains("00:00:01,000 --> 00:00:02,000"))
        assertTrue(result.contains("00:00:02,100 --> 00:00:04,000"))
        val cues = parseSubtitleCueTimes(result)
        assertEquals(2, cues.size)
        assertEquals("Je voulais te dire la vérité.", cues.joinToString(" ") { it.text })
    }

    @Test fun doesNotJoinCompletedDialogueOrSpeakerChanges() = runBlocking<Unit> {
        val raw = "1\n00:00:01,000 --> 00:00:02,000\nStop!\n\n2\n00:00:02,100 --> 00:00:03,000\n- wait\n\n3\n00:00:03,100 --> 00:00:04,000\nplease.\n"
        translateSubtitleText(raw) { lines ->
            assertEquals(listOf("Stop!", "- wait", "please."), lines)
            lines
        }
    }

    @Test fun compressedTranslationFallsBackInsteadOfDroppingCue() = runBlocking {
        val raw = "1\n00:00:01,000 --> 00:00:02,000\nI want to\n\n2\n00:00:02,100 --> 00:00:03,000\ngo.\n"
        val calls = mutableListOf<List<String>>()
        val result = translateSubtitleText(raw) { lines ->
            calls.add(lines)
            if (lines.size == 1) listOf("Go") else listOf("I wish", "go.")
        }
        assertEquals(listOf(listOf("I want to go."), listOf("I want to", "go.")), calls)
        assertEquals(listOf("I wish", "go."), parseSubtitleCueTimes(result).map { it.text })
    }

    @Test fun preservesWholeCueEmphasisAndCleansWhitespace() = runBlocking {
        val raw = "1\n00:00:01,000 --> 00:00:02,000\n<i>Hello</i>\n"
        val result = translateSubtitleText(raw) { listOf("  Hello   there.  ") }
        assertTrue(result.contains("<i>Hello there.</i>"))
    }

    @Test fun splitDoesNotLoseWordsOrSplitSingleWord() {
        assertNull(splitDialogueTranslation("Hello", listOf(1, 1)))
        val pieces = splitDialogueTranslation("One two three four five", listOf(3, 4, 5))!!
        assertEquals(3, pieces.size)
        assertEquals("One two three four five", pieces.joinToString(" "))
    }
}
