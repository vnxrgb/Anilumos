# Watch Together

Watch anime with friends in a synchronized room on AniLumos for Android phones and tablets. Watch Together combines shared playback, in-room text chat and live comments with the native anime player.

## Getting started

1. Open an anime episode and select **Watch Together** in the player controls.
2. Create a room and share its invitation link or room code.
3. Friends can open the invitation directly in AniLumos or tap the Watch Together icon on the anime Home toolbar to enter a room code or invitation link. Manual room-code requests require approval from the host.
4. Once connected, everyone follows the host's playback. Use the room controls to chat, resynchronize playback or manage participants.

No separate Watch Together account or subscription is required. All participants need a compatible build of AniLumos and access to a compatible online source.

## Features

| Feature | Description |
| --- | --- |
| Synchronized playback | Play, pause, seek, adjust playback speed and change episodes together. |
| Private rooms | Invite up to eight participants, including the host, using a room code or shareable link. |
| Playback permissions | The host can retain control, delegate it to a selected participant or allow everyone to control playback. |
| Text chat and live comments | Send messages in the room or display new messages over the player. Live comments can be disabled independently. |
| Room profiles | Choose a display name and an anime character avatar. |
| Adaptive layout | Chat adapts to portrait and landscape playback on phones and tablets. Collapsing the chat panel keeps the room connected. |

## Playback and connectivity

The host maintains the authoritative playback state. Each participant resolves their own video source; streams and subtitles are not transferred between devices. AniLumos prefers a matching server and audio variant and attempts to match the episode cut when durations differ.

The feature uses public Nostr relays with encrypted room events, connection recovery and message deduplication. Relay availability may vary.

## Privacy and invitations

Room communications use encrypted payloads. Eight-character room codes protect discovery and approval frames; current rooms use separate random room keys for admitted participants. Full invitation links contain access material, so share them only with trusted friends. Public relay operators can observe connection metadata such as IP addresses, timing and opaque room identifiers.

Chat history is held in memory during the room. AniLumos does not send video files, source URLs, subtitles, account tokens or watch history to the relays. See the [Privacy Policy](../PRIVACY.md) for more information.

## Availability

Watch Together is available on compatible AniLumos mobile and tablet builds beginning with v2.6.0. Android TV, Fire TV, voice chat, offline playback and external or embedded players are not supported. Playback control delegation does not transfer room ownership.

For implementation credits and applicable licenses, see [NOTICE](../../NOTICE).

[Back to documentation](../README.md)
