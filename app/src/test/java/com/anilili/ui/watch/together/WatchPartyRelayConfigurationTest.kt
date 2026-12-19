package com.anilili.ui.watch.together

import org.junit.Assert.*
import org.junit.Test

class WatchPartyRelayConfigurationTest {
    @Test fun poolRetainsLegacyRoutesAndAddsEveryVerifiedCandidate() {
        val expected = setOf(
            "wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net",
            "wss://relay.ditto.pub", "wss://relay.dreamith.to", "wss://relay.snort.social",
            "wss://offchain.pub", "wss://nostr.mom", "wss://relay.nostr.net",
        )
        assertEquals(expected, WatchPartyRelays.urls.toSet())
        assertEquals(9, WatchPartyRelays.urls.size)
        assertTrue(WatchPartyRelays.urls.all { it.startsWith("wss://") })
    }

    @Test fun failingRelaysBackOffWhenRoomHasEnoughOtherRoutes() {
        assertEquals(1_000L, RelayRetry.waitMs(0, 0))
        assertEquals(4_000L, RelayRetry.waitMs(2, 3))
        assertEquals(30_000L, RelayRetry.waitMs(9, 0))
        assertEquals(60_000L, RelayRetry.waitMs(0, 4))
        assertEquals(60_000L, RelayRetry.waitMs(9, 8))
    }

    @Test fun staggerDoesNotDelayAllRoutesBeyondGuestDiscoveryWindow() {
        assertTrue((WatchPartyRelays.urls.size - 1) * WatchPartyRelays.STARTUP_SPACING_MS < 4_000L)
    }
}
