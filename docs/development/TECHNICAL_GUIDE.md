# System architecture

[Documentation home](../README.md) · [Development setup](../../.github/CONTRIBUTING.md)

AniLumos is an Android anime and manga companion built on AniLife, with independently maintained features and integrations. This guide explains the implementation, not just the feature list.

**Original anime implementation reference:** [main at `6ebaead`](https://github.com/vnxrgb/Anilumos/tree/6ebaead4093a31b76a40bef0718827ca8b48167b). The mobile application is the stable distribution.

## Implementation guides

| Guide | Contents |
| --- | --- |
| [Smart Downloads](../features/SMART_NEXT_DOWNLOADS.md) | Automatic download and safe cleanup policies |
| [Manga and reader](../features/MANGA_V2_ENGINE.md) | Reading catalogue, provider selection, reader controls and offline chapters |
| [Original features](../features/FEATURE_IMPLEMENTATIONS.md) | Afterglow, Anime Journal, Wrapped, mood discovery, franchise guides, recommendations, personalization and Hidden Sparks |
| [Interface and cinematic playback](../features/UI_AND_PLAYBACK.md) | Optical glass, ambient artwork and video, responsive layouts, skip controls and Up Next |
| [Data, integrations and releases](DATA_AND_RELEASES.md) | Metadata APIs, cache, diagnostics, inherited infrastructure, update security, website, validation and release boundaries |
| [Contribution and license map](../legal/CONTRIBUTION_MAP.md) | Original implementation boundaries, adapted work, inherited functionality and attribution |

## Architecture in brief

```mermaid
flowchart TD
    A[Compose screens and navigation] --> B[View models and feature controllers]
    B --> C[AppGraph and repository]
    C --> D[Metadata clients and cache]
    C --> E[Existing playback source resolution]
    B --> F[Local settings, journal and library]
    E --> G[Media3 player]
    G --> H[Ambient rendering and completion UI]
    F --> I[Journal and Wrapped exports]
    A --> J[Manga screens and reader]
    J --> K[Catalogue and provider selection]
    J --> L[Reading state and offline chapters]
```

The diagram is a conceptual dependency map, not a complete runtime call graph. Entry points: [MainActivity.kt](../../app/src/main/java/com/anilili/MainActivity.kt) · [AppGraph.kt](../../app/src/main/java/com/anilili/data/AppGraph.kt) · [MiruroRepository.kt](../../app/src/main/java/com/anilili/data/MiruroRepository.kt) · [SettingsStore.kt](../../app/src/main/java/com/anilili/data/settings/SettingsStore.kt) · [LibraryStore.kt](../../app/src/main/java/com/anilili/data/library/LibraryStore.kt) · [WatchViewModel.kt](../../app/src/main/java/com/anilili/ui/watch/WatchViewModel.kt).

## Operational references

- [Compatibility](COMPATIBILITY.md), [configuration](CONFIGURATION.md), [diagnostics](DIAGNOSTICS.md), [error codes](../ERROR_CODES.md).
- [Upstream provider synchronization](UPSTREAM_PROVIDER_SYNC.md), [TV pairing protocol](../reference/TV_PAIRING_PROTOCOL.md).
- [Release runbook](../release/runbook.md), [security incident response](../security/incident-response.md).
- [Morphe ambient port](../features/MORPHE_AMBIENT_PORT.md), [asset provenance](../ASSET-LICENCES.md), [ownership](../legal/OWNERSHIP.md), [copyright and license scope](../COPYRIGHT.md).

## Documentation scope

The anime guides retain the original implementation reference. Manga was introduced in v2.2.0; the Smart Downloads, offline Ambient Cinema and walkthrough notes cover v2.3.0.

The guides link directly to source files and describe the implementation and its current limitations.

---

[Back to documentation](../README.md)
