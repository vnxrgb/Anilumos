<p align="center"><img src="assets/anilumos-logo.svg" alt="AniLumos" width="80"></p>

# AniLumos documentation

Technical reference for the Android application: architecture, anime playback, manga reading, personalization, integrations and release operations.

[Project](../README.md) · [Website](https://anilumos.onrender.com) · [Stable releases](https://github.com/vnxrgb/Anilumos/releases/latest) · [Support](../.github/SUPPORT.md)

## Getting started

| Guide | Description |
| --- | --- |
| [Technical guide](development/TECHNICAL_GUIDE.md) | Architecture and entry points |
| [Compatibility](development/COMPATIBILITY.md) | Supported platforms and build requirements |
| [Developer configuration](development/CONFIGURATION.md) | Optional integration settings and build configuration |
| [Contributing](../.github/CONTRIBUTING.md) | Development setup and validation |

## Feature architecture

| Guide | Description |
| --- | --- |
| [Feature implementations](features/FEATURE_IMPLEMENTATIONS.md) | Journal, Afterglow, Wrapped, discovery and franchise guides |
| [Interface and playback](features/UI_AND_PLAYBACK.md) | Glass UI, ambient rendering, player controls and adaptive layouts |
| [Smart Downloads](features/SMART_NEXT_DOWNLOADS.md) | Automatic anime and manga downloads, cleanup and user controls |
| [Manga and reader](features/MANGA_V2_ENGINE.md) | Reading catalogue, provider selection, chapter navigation and offline storage |
| [Data and integrations](development/DATA_AND_RELEASES.md) | Metadata, caching, account integrations and release identity |
| [Watch Together](features/WATCH_TOGETHER.md) | Mobile rooms, join links, synchronized playback, chat, privacy and validation |
| [Morphe ambient integration](features/MORPHE_AMBIENT_PORT.md) | Renderer provenance and implementation |

## Maintenance and operations

| Guide | Description |
| --- | --- |
| [Release runbook](release/runbook.md) | Stable publication and verification |
| [Diagnostics](development/DIAGNOSTICS.md) | Local reports and conditional upstream upload implementation |
| [Error code reference](ERROR_CODES.md) | Generated application error catalogue |
| [Security incident response](security/incident-response.md) | Containment, recovery and disclosure |
| [Upstream provider synchronization](development/UPSTREAM_PROVIDER_SYNC.md) | Reviewing upstream provider changes |
| [Ownership and services](legal/OWNERSHIP.md) | Project-controlled surfaces and external services |

## Reference and provenance

| Guide | Description |
| --- | --- |
| [Contribution and licensing map](legal/CONTRIBUTION_MAP.md) | Original work, inherited foundations and third-party contributions |
| [Asset provenance](ASSET-LICENCES.md) | Branding and artwork origins |
| [Provider protocol](reference/PIPE_PROTOCOL.md) | Inherited transport reference |
| [TV pairing protocol](reference/TV_PAIRING_PROTOCOL.md) | Inherited pairing design; experimental TV support |
| [Historical transport investigation](reference/PIPE_CLOUDFLARE_BLOCK.md) | Archived upstream investigation |
| [Dub metadata](reference/dub-index.md) | Metadata reference and historical maintenance notes |
| [Screenshot gallery](store/screenshots/README.md) | Original application images |

> [!NOTE]
> Documentation distinguishes source-level implementation from tested device behavior. Provider availability varies, TV support is experimental, and historical guides may describe earlier source revisions. See individual guides for their scope.

---

[Privacy](PRIVACY.md) · [Security](../.github/SECURITY.md) · [Copyright and licensing](COPYRIGHT.md) · [Changelog](CHANGELOG.md)
