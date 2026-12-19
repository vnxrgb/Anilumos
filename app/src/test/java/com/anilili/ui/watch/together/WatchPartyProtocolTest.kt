package com.anilili.ui.watch.together

import org.junit.Assert.*
import org.junit.Test

class WatchPartyProtocolTest {
    @Test fun invitationRoundTripsAndIsIsolated() {
        val code = RoomCode.generate()
        val parsed = RoomCode.parse(code.pretty)
        assertEquals(code, parsed)
        assertEquals(code, RoomCode.parse("anilife://party/" + code.pretty))
        assertNull(RoomCode.parse("anilife://watch/" + code.pretty))
        assertNull(RoomCode.parse("anilife://party/" + code.pretty + "?extra=1"))
        assertEquals(code.tag, parsed!!.tag)
        assertNull(RoomCode.parse("123456"))
        val cipher = code.seal("hello")
        assertEquals("hello", parsed.open(cipher))
        assertNull(RoomCode.generate().open(cipher))
        assertNull(parsed.open(cipher.dropLast(4) + "AAAA"))
        assertNotEquals(cipher, code.seal("hello"))
    }

    @Test fun nostrEventsAreSignedAndTamperingIsRejected() {
        val key = Secp256k1.secret()
        val event = NostrEvent.signed(key, 21673, listOf(listOf("t", "preview")), "sealed")
        assertTrue(event.valid())
        assertEquals(event, NostrEvent.parse(event.toJson()))
        assertFalse(event.copy(content = "changed").valid())
        assertFalse(event.copy(pubkey = Secp256k1.publicKey(Secp256k1.secret()).toHex()).valid())
    }

    @Test fun episodeLabelsUseCanonicalNumbers() {
        assertEquals("3", canonicalPartyEpisode("3.0"))
        assertEquals("3.5", canonicalPartyEpisode("3.5"))
        assertEquals("", canonicalPartyEpisode("NaN"))
        assertEquals("", canonicalPartyEpisode("-1"))
        assertEquals("", canonicalPartyEpisode("invalid"))
    }

    @Test fun positionProjectionHonorsPauseSpeedAndTimeBounds() {
        val frame = PartyFrame("state", 1, 1, 1, position = 10_000, playing = true, speed = 1.5f)
        assertEquals(13_000L, partyTargetPosition(frame, 1_000, 3_000))
        assertEquals(10_000L, partyTargetPosition(frame.copy(playing = false), 1_000, 3_000))
        assertEquals(10_000L, partyTargetPosition(frame, 3_000, 1_000))
        assertEquals(32_500L, partyTargetPosition(frame, 1_000, 100_000))
    }
}
