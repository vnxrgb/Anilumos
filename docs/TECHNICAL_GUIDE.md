# System architecture

[Documentation home](README.md) · [Development setup](../.github/CONTRIBUTING.md)

AniLumos is an Android anime and manga companion built on AniLife, with independently maintained features and integrations. This guide explains the implementation, not just the feature list.

**Original anime documentation baseline:** [main at `6ebaead`](https://github.com/vnxrgb/Anilumos/tree/6ebaead4093a31b76a40bef0718827ca8b48167b). Stable mobile is the focus; this is a source audit, not a claim of fresh runtime testing.

## Implementation guides

| Guide | Contents |
| --- | --- |
| [Manga and reader](MANGA_V2_ENGINE.md) | Reading catalogue, provider selection, reader controls and offline chapters |
| [Original features](FEATURE_IMPLEMENTATIONS.md) | Afterglow, Anime Journal, Wrapped, mood discovery, franchise guides, recommendations, personalization and Hidden Sparks |
| [Interface and cinematic playback](UI_AND_PLAYBACK.md) | Optical glass, ambient artwork and video, responsive layouts, skip controls and Up Next |
| [Data, integrations and releases](DATA_AND_RELEASES.md) | Metadata APIs, cache, diagnostics, inherited infrastructure, update security, website, validation and release boundaries |
| [Contribution and license map](CONTRIBUTION_MAP.md) | Original implementation boundaries, adapted work, inherited functionality and attribution |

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

The diagram is a conceptual dependency map, not a complete runtime call graph. Entry points: [MainActivity.kt](../app/src/main/java/com/anilili/MainActivity.kt) · [AppGraph.kt](../app/src/main/java/com/anilili/data/AppGraph.kt) · [MiruroRepository.kt](../app/src/main/java/com/anilili/data/MiruroRepository.kt) · [SettingsStore.kt](../app/src/main/java/com/anilili/data/settings/SettingsStore.kt) · [LibraryStore.kt](../app/src/main/java/com/anilili/data/library/LibraryStore.kt) · [WatchViewModel.kt](../app/src/main/java/com/anilili/ui/watch/WatchViewModel.kt).

## Operational references

- [Compatibility](COMPATIBILITY.md), [configuration](CONFIGURATION.md), [diagnostics](DIAGNOSTICS.md), [error codes](ERROR_CODES.md).
- [Upstream provider synchronization](UPSTREAM_PROVIDER_SYNC.md), [TV pairing protocol](TV_PAIRING_PROTOCOL.md).
- [Release runbook](release/runbook.md), [security incident response](security/incident-response.md).
- [Morphe ambient port](MORPHE_AMBIENT_PORT.md), [asset provenance](ASSET-LICENCES.md), [ownership](OWNERSHIP.md), [copyright and license scope](COPYRIGHT.md).

## Documentation scope

The original anime guides document the earlier inspected main revision; the manga implementation map and operational references were refreshed for v2.2.0. It does not describe unmerged features or development branches.

When changing a feature, update its guide, identify the source files and licenses, and record relevant tests and known limitations. Avoid describing planned features as implemented.

---

[Back to documentation](README.md)
