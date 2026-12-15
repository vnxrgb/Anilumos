# Native additional provider work

All six routes are registered through the existing Android/Kotlin architecture, without an Anivexa server or localhost process. These are initial implementations, not verified live integrations.

- AnimeDunya: standard HLS and subtitles, SUB only.
- AnimeNoSub: published player embeds, explicit title/audio matching.
- Pahenime: exact AniList identity, public player embed, SUB only.
- AniHQ: explicit SUB/DUB catalogue variants, public player embeds, bounded pagination.
- AnimeSalt: conservative title and season matching, listed episodes, public player embeds; no separate DUB route until verified.
- MMani: exact AniList cover identity, only published episode links and player frames; SUB only, subject to the existing adult-provider filter until content policy is verified.

Missing or ambiguous catalogue results fail closed. No custom protected-media decoding, anti-access-control retry, proxy or synthesized media URL is introduced. Some upstream sites may not return usable results through ordinary requests; the limited implementations must be verified before claiming working playback. Device playback, subtitle/audio fidelity, downloads, complete catalogue coverage and TV compatibility remain unverified.

## Spanish providers (initial integration)

JKAnime, TioAnime, MonosChinos and AnimeFLV have separate native catalogue routes, exact series matching, bounded pagination, and the same published HTTPS player-frame interface as the existing additions. They are classified Spanish and advertised SUB only until audio tracks can be verified. No encrypted or protected-media extraction is included. Independently implemented after reviewing public catalogue formats (AnimeOnTrack, GPL-3.0). Playback authorization has not been independently verified; live playback, complete episode coverage, audio/subtitles and device compatibility remain unverified. Fixture tests must not be interpreted as playback passes.
