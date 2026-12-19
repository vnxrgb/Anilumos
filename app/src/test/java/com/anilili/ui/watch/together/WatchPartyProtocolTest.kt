package com.anilili.ui.watch.together

import org.junit.Assert.*
import org.junit.Test

class WatchPartyProtocolTest {
    @Test fun invitationRoundTripsAndIsIsolated() {
        val code = RoomCode.generate()
        assertEquals(8, code.raw.length)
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

    @Test fun brandedLinksKeepTheRoomKeySeparateFromTheShortCode() {
        val code = RoomCode.generate()
        val key = PartyCrypto.roomKey()
        val link = PartyInvitation(code, key).toUrl()
        assertTrue(link.startsWith("https://anilumos.onrender.com/join.html#" + code.pretty + "/"))
        assertEquals("/join.html", java.net.URI(link).path)
        assertNull(java.net.URI(link).query)
        assertTrue(java.net.URI(link).fragment.startsWith(code.pretty + "/"))
        assertArrayEquals(key, PartyInvitation.parse(link.replace("https://anilumos.onrender.com/join.html#", "anilumos://party/"))!!.roomKey)
        assertArrayEquals(key, PartyInvitation.parse(link.replace("https://anilumos.onrender.com/join.html#", "anilife://party/"))!!.roomKey)
        assertEquals(code, PartyInvitation.parse("https://anilumos.onrender.com/join.html#" + code.pretty)!!.code)
        assertNull(PartyInvitation.parse(link.replace("anilumos.onrender.com", "anilumos.onrender.com.example.org")))
        assertNull(PartyInvitation.parse(link.replace("/join.html#", "/#")))
        assertNull(PartyInvitation.parse(link.replace("#", "?code=")))
        assertArrayEquals(key, PartyInvitation.parse(link)!!.roomKey)
        assertNull(PartyInvitation.parse(code.pretty)!!.roomKey)
        assertEquals(code, PartyInvitation.parse("anilumos://party/" + code.pretty)!!.code)
        val legacy = RoomCode.parse("anilife://party/96X7-R748-X8YC")!!
        assertTrue(legacy.legacy)
        assertEquals(Secp256k1.sha256("anilumos/watch-together/v1/tag/96X7R748X8YC".toByteArray()).toHex().take(32), legacy.tag)
        assertNull(PartyInvitation.parse("anilumos://party/" + code.pretty + "/bad-key"))
        assertNull(PartyInvitation.parse("anilumos://party/" + code.pretty + "/".plus("A".repeat(43)) + "?q=1"))
    }

    @Test fun approvedGuestCanUnwrapRoomKeyButAnotherDeviceCannot() {
        val host = PartyCrypto.exchangeKey()
        val guest = PartyCrypto.exchangeKey()
        val attacker = PartyCrypto.exchangeKey()
        val key = PartyCrypto.roomKey()
        val context = "room-tag:guest-signing-key:host-signing-key:nonce"
        val wrapped = PartyCrypto.wrap(host, PartyCrypto.publicExchange(guest), context, key)!!
        assertArrayEquals(key, PartyCrypto.unwrap(guest, PartyCrypto.publicExchange(host), context, wrapped))
        assertNull(PartyCrypto.unwrap(attacker, PartyCrypto.publicExchange(host), context, wrapped))
        assertNull(PartyCrypto.unwrap(guest, PartyCrypto.publicExchange(host), "wrong-context", wrapped))
        val sealed = PartyCrypto.seal(key, "room", "chat".toByteArray())
        assertEquals("chat", PartyCrypto.open(key, "room", sealed)!!.decodeToString())
        assertNull(PartyCrypto.open(PartyCrypto.roomKey(), "room", sealed))
        assertNull(PartyCrypto.open(key, "different-room", sealed))
    }

    @Test fun episodeLabelsUseCanonicalNumbers() {
        assertEquals("3", canonicalPartyEpisode("3.0"))
        assertEquals("3.5", canonicalPartyEpisode("3.5"))
        assertEquals("", canonicalPartyEpisode("NaN"))
        assertEquals("", canonicalPartyEpisode("-1"))
        assertEquals("", canonicalPartyEpisode("invalid"))
    }

    @Test fun playbackPermissionModesKeepTheHostAuthoritative() {
        assertTrue(partyMayControl("host", "host", "host", ""))
        assertFalse(partyMayControl("host", "guest", "host", ""))
        assertTrue(partyMayControl("host", "host", "selected", "guest"))
        assertTrue(partyMayControl("host", "guest", "selected", "guest"))
        assertFalse(partyMayControl("host", "other", "selected", "guest"))
        assertTrue(partyMayControl("host", "other", "everyone", ""))
        assertFalse(partyMayControl("host", "", "everyone", ""))
        assertFalse(partyMayControl("host", "guest", "host", "guest"))
    }

    @Test fun playbackActivityFormatsTimesAndIsDistinctFromChat() {
        assertEquals("0:05", partyPlaybackTime(5_000))
        assertEquals("13:58", partyPlaybackTime(838_000))
        assertEquals("1:01:05", partyPlaybackTime(3_665_000))
        assertTrue(PartyChat("activity", "", "gian paused playback", false, activity = true).activity)
        assertFalse(PartyChat("chat", "gian", "hi", false).activity)
    }

    @Test fun positionProjectionHonorsPauseSpeedAndTimeBounds() {
        val frame = PartyFrame("state", 1, 1, 1, position = 10_000, playing = true, speed = 1.5f)
        assertEquals(13_000L, partyTargetPosition(frame, 1_000, 3_000))
        assertEquals(10_000L, partyTargetPosition(frame.copy(playing = false), 1_000, 3_000))
        assertEquals(10_000L, partyTargetPosition(frame, 3_000, 1_000))
        assertEquals(32_500L, partyTargetPosition(frame, 1_000, 100_000))
    }
}
