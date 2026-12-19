package com.anilili.ui.watch.together

/** Common room routes, used only while Watch Together is active. The original three remain
 * configured so preview clients can still meet and Damus can automatically recover. */
internal object WatchPartyRelays {
    const val STARTUP_SPACING_MS = 300L
    const val HEALTHY_CONNECTIONS = 4

    val urls = listOf(
        // Existing routes, including temporarily unavailable Damus.
        "wss://relay.primal.net",
        "wss://nos.lol",
        "wss://relay.damus.io",
        // Encrypted kind 21673 live delivery verified on 2026-12-19.
        "wss://relay.ditto.pub",
        "wss://relay.dreamith.to",
        "wss://relay.snort.social",
        "wss://offchain.pub",
        "wss://nostr.mom",
        "wss://relay.nostr.net",
    )
}
