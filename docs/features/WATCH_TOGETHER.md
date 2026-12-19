# Watch Together — experimental mobile preview

Private, text-only watch parties using the native anime player. TV, embedded/external playback, offline downloads, and cross-season route handoff are outside this preview. No paid backend or account is required. Each participant must open the same anime and have their own playable episode. No media files, source URLs, subtitles, accounts, or watch history are sent to the relay.

## Transport and attribution
- The Nostr event/relay pool and room-code encryption were adapted from [InterTune](https://github.com/ItzSkyeYT/InterTune/tree/066984189f81bdadbd9178b577c689cf991a8dd1/app/src/main/java/com/dd3boh/outertune/together) with permission indicated by the AniLumos maintainer. Original GPL-3.0 notices remain in those source files. BitChord and Syncplay were studied for architecture; their code is not included.
- AniLumos uses its existing ACINQ secp256k1 dependency for BIP-340 event signatures; room payloads use AES-GCM and a high-entropy 12-character code. Separate app-specific tag and key namespaces avoid mixing with other clients.
- Three public Nostr relays are used for ephemeral encrypted events, with reconnect/backoff and deduplication. No private credentials, payment, or deployed backend. Public relay acceptance, uptime, privacy/retention policy, and rate limits are outside our control; relay operators can observe timing, IP addresses, and opaque room tags. Only share room codes with trusted friends.
- The host is authoritative for the playback position, play/pause, speed and episode number. Guests independently resolve sources; large duration mismatches pause rather than seek to the wrong cut.
- Maximum eight participants is a conservative preview design choice, not a paid service quota. Chat is in-memory, capped at 100 lines. A room closes with the watch route; the host does not migrate.

## Two-device testing
1. Install the mobile preview on two devices, open the same anime using the native player.
2. On host, open player controls > Watch together (group icon), create private room and copy/share the code. Join from the guest on the same anime.
3. Confirm both report connected relay(s), then verify play, pause, seek, speed, and in-series episode changes; guest should follow the host.
4. Send chat in both directions; confirm each message appears once. Dismiss/reopen dialog without ending room.
5. Switch guest Wi-Fi/mobile data, wait for reconnect, use Resync now. Test buffering and a different source.
6. Try wrong anime, wrong room code, leave, host end, rotation, light/dark/AMOLED, and regular playback without room.
7. Verify TV and offline player have no watch party button. Check cold start and battery use.

The protocol and player integration require live-device verification. The default relay set is experimental; no claim of unlimited usage or guaranteed delivery.
