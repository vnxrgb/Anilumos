package com.anilili.ui.watch.together

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PartySourceMatchingTest {
    @Test fun durationToleranceAndUnknownDuration() {
        assertFalse(partyDurationsMismatch(0, 1_440_000))
        assertFalse(partyDurationsMismatch(Long.MIN_VALUE + 1, 1_440_000))
        assertFalse(partyDurationsMismatch(1_420_000, 1_440_000))
        assertTrue(partyDurationsMismatch(1_419_999, 1_440_000))
        assertTrue(partyDurationsMismatch(1_440_000, 1_419_999))
    }

    @Test fun exactHostThenAudioAndNeverPreviouslyTried() {
        val hint = partySourceHint("host", "ssub", "ja")!!
        val current = PartySourceKey("current", "hsub")
        val host = hint.key
        val japanese = PartySourceKey("other", "sub")
        val english = PartySourceKey("other", "dub")
        val failed = PartySourceKey("failed", "ssub")
        val options = listOf(PartySourceCandidate(current), PartySourceCandidate(english, setOf("English")),
            PartySourceCandidate(failed, setOf("Japanese"), true), PartySourceCandidate(japanese, setOf("Japanese")), PartySourceCandidate(host))
        assertEquals(host, nextPartySource(options, setOf(current), hint, current))
        assertEquals(japanese, nextPartySource(options, setOf(current, host), hint, current))
        assertEquals(english, nextPartySource(options, setOf(current, host, japanese), hint, current))
        assertNull(nextPartySource(options, setOf(current, host, japanese, english), hint, current))
    }

    @Test fun hintsAreOptionalAndUntrustedStringsAreNotUsedAsRoutes() {
        assertNull(partySourceHint("https://example.com", "sub", "ja"))
        assertNull(partySourceHint("server", "bad", "ja"))
        assertEquals("", partySourceHint("server", "sub", "und")!!.audioLanguage)
        assertEquals("en-US", partySourceHint("server", "dub", "en-US")!!.audioLanguage)
        val old = Json.decodeFromString<PartyFrame>("""{"type":"state","anime":1,"sequence":1,"timestamp":1}""")
        assertNull(partySourceHint(old.sourceProvider, old.sourceVariant, old.audioLanguage))
    }
}
