# AniLumos privacy policy

AniLumos does not send advertising analytics or general usage telemetry. Network requests are made for features used or enabled in the app, including anime and manga catalogues, reading and playback sources, subtitles, optional account syncing, update checks and diagnostics.

## Local data and accounts

App preferences, account tokens, library information, reading progress and bookmarks are stored in Android application storage. Downloaded manga chapters and download state are stored in profile-specific app storage; chapters can be deleted from the app. The app stores journal and viewing information for its local features. Optional account integrations may transmit relevant activity to the chosen account service when enabled.

Backups and exports are created at your request. Keep exported files private, especially if they include account information, viewing or reading history, or personal notes.

## Diagnostics

Diagnostic events are collected locally. Local diagnostics may be exported or shared where the installed build exposes that option. Review reports and any attached screenshots before sharing.

The source includes an inherited optional diagnostic-upload implementation. This is not a confirmed operational service in AniLumos v2.2.0. Upload requires a valid configured endpoint; the inherited implementation currently accepts only the upstream AniLife diagnostics origin. Without a valid endpoint, automatic and manual uploads cannot transmit reports through that implementation.

In a build with a valid configured endpoint, automatic upload can be enabled by default when no previous choice exists, but it is not scheduled until the one-time notice is acknowledged. Explicit choices are respected, and disabling automatic uploads cancels queued work and removes staged reports. Configured automatic upload is designed to send at most one redacted report daily. The inherited service documents 30-day retention; this is not a verified retention commitment by AniLumos.

Local reports may include device and app configuration, performance, playback, network and crash diagnostics. Sensitive fields are redacted by the app; user-selected screenshots can contain personal information. See [diagnostics documentation](development/DIAGNOSTICS.md).

## Watch Together (mobile/tablet)

When you create or join a room, AniLumos connects to public Nostr relays to exchange encrypted room events, including chat, selected display name and avatar, and playback synchronization metadata. Relay operators can observe connection IP addresses, timing and opaque room tags, and may retain traffic according to their own policies. No media streams, source URLs, subtitles, account tokens or watch history are shared with relays by this feature.

Chat history is held in memory during the room. Share invitations only with people you trust: a full invite contains room access material and may permit joining without a separate host approval. Manual code joins require host approval for current rooms. Watch Together is not an independently audited messaging service. See the [feature documentation](features/WATCH_TOGETHER.md) for the protocol and limitations.

## Third-party services

External services may receive IP addresses, request information, search queries, title or chapter identifiers, and account-related data needed for enabled integrations. Their privacy policies and terms apply. AniLumos does not operate the third-party anime streams or manga reading sources.

## Privacy and security concerns

Report security or privacy vulnerabilities privately using [GitHub Security Advisories](https://github.com/vnxrgb/Anilumos/security/advisories/new). Do not include private account data or unredacted logs in public issues. See [security policy](../.github/SECURITY.md).
