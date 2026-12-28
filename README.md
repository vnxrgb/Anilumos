<div align="center">
  <img src="docs/assets/anilumos-logo.svg" alt="AniLumos logo" width="112">

  # AniLumos

  A cinematic anime experience for Android, based on [AniLife](https://github.com/anilifecommunity/android-and-tv). Discover, watch and download anime with Optical Glass and Ambient Cinema. Read manga, manhwa and manhua on mobile and tablet, or enjoy a dedicated big-screen edition on Android TV and Fire TV.

  [All releases](https://github.com/vnxrgb/Anilumos/releases) · [Report a bug](https://github.com/vnxrgb/Anilumos/issues)
</div>

<p align="center">
  <a href="https://github.com/vnxrgb/Anilumos/releases/latest/download/Anilumos.apk"><img alt="Mobile stable release" src="https://img.shields.io/github/v/release/vnxrgb/Anilumos?style=for-the-badge&label=Mobile%20Stable"></a>
  <a href="https://github.com/vnxrgb/Anilumos/releases/tag/1.0.2"><img alt="TV beta stable v1.0.2" src="https://img.shields.io/badge/TV%20Beta%20Stable-v1.0.2-8B5CF6?style=for-the-badge"></a>
  <a href="https://github.com/vnxrgb/Anilumos/releases"><img alt="APK downloads" src="https://img.shields.io/github/downloads/vnxrgb/Anilumos/total?style=for-the-badge&label=Downloads"></a>
  <a href="https://github.com/vnxrgb/Anilumos/blob/main/LICENSE-ANILUMOS"><img alt="GPLv3" src="https://img.shields.io/badge/License-GPLv3-blue?style=for-the-badge"></a>
</p>

<p align="center">
  <a href="https://anilumos.onrender.com"><img alt="Official website" src="https://img.shields.io/badge/Website-Visit-0A7B83?style=for-the-badge&logo=googlechrome&logoColor=white"></a>
  <a href="https://github.com/vnxrgb/Anilumos/releases/latest/download/Anilumos.apk"><img alt="Download APK" src="https://img.shields.io/badge/Download-APK-2EA44F?style=for-the-badge&logo=android&logoColor=white"></a>
  <a href="https://github.com/vnxrgb/Anilumos/releases/latest"><img alt="Release notes" src="https://img.shields.io/badge/Release-Notes-6F42C1?style=for-the-badge&logo=github&logoColor=white"></a>
  <a href="https://github.com/vnxrgb/Anilumos/issues/new/choose"><img alt="Report a bug" src="https://img.shields.io/badge/Report-a%20Bug-D73A49?style=for-the-badge&logo=github&logoColor=white"></a>
</p>

<p align="center">
  <a href="https://rookieenough.github.io/Orion-Data/app/?id=anilumos"><img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/refs/heads/main/assets/orion-badge.png" alt="Get it on Orion Store" height="60"></a>
</p>

<p align="center">Also available on Orion Store · <a href="https://anilumos.onrender.com">Official website</a></p>

## Compatibility

| Edition | Version | Minimum requirements |
| --- | --- | --- |
| **Mobile & tablet** | Stable v2.6.0 | Android 8.0+ |
| **Android TV & Fire TV** | Beta Stable v1.0.2 | Android 6.0+ (API 23), ARM |

The TV minimum is a build requirement, not a guarantee of compatibility with every older TV model. See the [platform compatibility guide](docs/development/COMPATIBILITY.md) for details.

## About AniLumos

AniLumos builds on AniLife with its own visual identity, a redesigned interface and an emphasis on discovery, playback and everyday usability.

## What makes AniLumos different?

AniLumos is built on [AniLife](https://github.com/anilifecommunity/android-and-tv). The following separates additions made in this fork from enhancements to features already provided by upstream.

### New AniLumos features

| Feature | What's different |
| --- | --- |
| **Watch Together (mobile/tablet)** | Create a private watch room, send an invitation, synchronize native anime playback, chat with friends and optionally delegate playback controls. [Learn more](docs/features/WATCH_TOGETHER.md). |
| **Dual account synchronization** | Connect AniList and MyAnimeList at the same time, choose independent primary libraries for anime and manga, and sync supported progress, scores and list changes to both accounts. |
| **Manga, Manhwa & Manhua (mobile/tablet)** | Switch from anime to manga using the Home logo, discover titles, read chapters, manage reading progress and download eligible chapters for offline reading. |
| **Smart Downloads** | Automatically prepare upcoming anime episodes and manga chapters, with a configurable download window, optional watched/read cleanup, Wi-Fi and storage preferences. Manually deleted items stay deleted. [Learn more](docs/features/SMART_NEXT_DOWNLOADS.md). |
| **Afterglow** | A cinematic end-of-anime experience with personalized recommendations, franchise navigation, plus quick ratings and journal access on mobile/tablet. Play recommendations directly from their posters. |
| **Optical Glass** | Translucent navigation, cards, dialogs and controls, with customizable glass material presets. |
| **Ambient Cinema** | Immersive video-reactive lighting with a performance mode, using adapted Morphe code, including offline anime playback. |
| **Ambient Home & details** | Immersive artwork-driven background lighting across Home, Browse and anime details. |
| **Mood Discovery** | Choose a mood and swipe through matching anime suggestions. |
| **Anime Journal (mobile/tablet)** | Private on-device anime and episode notes, reviews, ratings and favorite moments; searchable, sortable and grouped entries with multi-select and text or artwork-based image sharing. |
| **Journal personalization (mobile/tablet)** | Draggable floating journal or minimized handle, a permanent My List shortcut, shared display name and optional name inclusion in shares. |
| **AniLumos Wrapped** | Viewing statistics and artwork-based shareable summaries, with a shared customizable display name. |
| **Curated franchise guides** | Dedicated Franchise Watch Order screen with chronological, recommended and alternative routes where available, timeline/list views, completion tracking and next unfinished anime. |
| **Metadata diagnostics** | Inspect metadata availability and troubleshoot community service failures. |

### Improved AniLife features

| Feature | What's different |
| --- | --- |
| **Personalized recommendations** | Hybrid ranking combines viewing preferences with AniList and additional community metadata. |
| **Skip intro/outro** | Redesigned timed, dismissing skip buttons and additional timestamp sources where available. |
| **Episode classifications** | Expands basic filler flags to canon, mixed, anime canon and recap labels, plus optional filler filtering and skipping. |
| **Player controls & Up Next** | Rounded glass playback controls, refined seekbar layout, and a compact animated next-episode countdown. |
| **Navigation and screens** | Floating glass navigation, redesigned Home, details, search, settings and dialogs. |
| **Appearance and accessibility** | Optical Glass material choices, custom background readability and artwork-aware status bar contrast. |
| **Adaptive layouts** | Improved phone/tablet landscape navigation, discovery, Afterglow layouts and transparent system bars. |
| **Metadata performance** | Reuses fresh cached anime metadata and batches compatible AniList requests to reduce redundant calls. |
| **Guided tour** | A streamlined 11-step What's New walkthrough covering anime discovery, Watch Together, playback, the journal, manga and Smart Downloads. |
| **Playback & subtitles** | Improved automatic provider selection, server recovery and subtitle handling, including offline subtitle downloads. |
| **In-app updates** | Uses independent mobile and TV release selection and verifies downloaded APKs before installation. |

### Additional integrations

| Source | Purpose |
| --- | --- |
| [Anime Watch Order API](https://github.com/Bas1874/Anime-Watch-Order-Api) | Community watch-order routes, based on the r/anime wiki. |
| [Anime Metadata DB](https://github.com/michael-freling/anime-metadata-db) | Chronological and alternative franchise routes (ODbL / DbCL). |
| [Tenrai](https://tenrai.org/) | Community recommendations and episode flags. |
| [TheIntroDB](https://theintrodb.org/) | Additional segment timestamps. |
| [IntroDB](https://introdb.app/) | Additional segment timestamps. |
| [FillerLists](https://fillerlists.com/data) | Episode classifications. |
| [AniFillerPedia](https://anifillerpedia.wiki/) | Additional episode classifications. |
| [Morphe](https://morphe.software) | Adapted ambient-lighting code. |

AniSkip and the original recommendation and franchise-list foundations already existed in AniLife. Availability of curated routes, timestamps and classifications varies by anime and service.

### Core features inherited from AniLife

AniList, MyAnimeList and Simkl accounts; Discord Rich Presence; downloads and offline playback; watch history and Continue Watching; anime search, browsing, genres, airing schedule and notifications; subtitles, external players, picture-in-picture, gestures and screen lock; profile PINs; and phone/tablet layout foundations.

AniLumos has separate mobile/tablet and Android TV / Fire TV release tracks. AniLumos has its own branding, application ID, signed releases, website and Orion Store listing. See [upstream provider sync documentation](docs/development/UPSTREAM_PROVIDER_SYNC.md) for how upstream changes are tracked and reviewed.

## Screenshots

Mobile and tablet screenshots — from cinematic anime playback to manga discovery and reading.

### Anime

<p align="center">
  <a href="docs/store/screenshots/01-home.jpg"><img src="docs/store/screenshots/01-home.jpg" width="23%" alt="Home and Optical Glass"></a>
  <a href="docs/store/screenshots/02-anime-details.jpg"><img src="docs/store/screenshots/02-anime-details.jpg" width="23%" alt="Anime details"></a>
  <a href="docs/store/screenshots/franchise-watch-order-entry.jpg"><img src="docs/store/screenshots/franchise-watch-order-entry.jpg" width="23%" alt="Franchise guide entry"></a>
  <a href="docs/store/screenshots/franchise-watch-order-screen.jpg"><img src="docs/store/screenshots/franchise-watch-order-screen.jpg" width="23%" alt="Franchise watch order"></a>
</p>
<p align="center">Home · Anime details · Franchise guide · Watch order</p>

<p align="center">
  <a href="docs/store/screenshots/03-player.jpg"><img src="docs/store/screenshots/03-player.jpg" width="23%" alt="Ambient player and Skip Intro"></a>
  <a href="docs/store/screenshots/up-next.jpg"><img src="docs/store/screenshots/up-next.jpg" width="23%" alt="Up Next episode countdown"></a>
  <a href="docs/store/screenshots/afterglow.jpg"><img src="docs/store/screenshots/afterglow.jpg" width="23%" alt="Afterglow anime completion recommendations"></a>
  <a href="docs/store/screenshots/04-discover.jpg"><img src="docs/store/screenshots/04-discover.jpg" width="23%" alt="Mood-based Discover"></a>
</p>
<p align="center">Ambient player · Up Next · Afterglow · Discover</p>

<p align="center">
  <a href="docs/store/screenshots/05-notifications.jpg"><img src="docs/store/screenshots/05-notifications.jpg" width="23%" alt="Notifications"></a>
  <a href="docs/store/screenshots/06-schedule.jpg"><img src="docs/store/screenshots/06-schedule.jpg" width="23%" alt="Airing schedule"></a>
  <a href="docs/store/screenshots/07-accounts.jpg"><img src="docs/store/screenshots/07-accounts.jpg" width="23%" alt="Accounts and integrations"></a>
  <a href="docs/store/screenshots/08-appearance.jpg"><img src="docs/store/screenshots/08-appearance.jpg" width="23%" alt="Appearance and themes"></a>
</p>
<p align="center">Notifications · Schedule · Accounts · Appearance</p>

<p align="center">
  <a href="docs/store/screenshots/journal-library.jpg"><img src="docs/store/screenshots/journal-library.jpg" width="23%" alt="Anime Journal library"></a>
  <a href="docs/store/screenshots/journal-share.jpg"><img src="docs/store/screenshots/journal-share.jpg" width="23%" alt="Journal image sharing"></a>
  <a href="docs/store/screenshots/journal-personalization.jpg"><img src="docs/store/screenshots/journal-personalization.jpg" width="23%" alt="Journal personalization"></a>
</p>
<p align="center">Anime Journal · Image sharing · Personalization</p>

### Manga, Manhwa & Manhua

<p align="center">
  <a href="docs/store/screenshots/manga-home.webp"><img src="docs/store/screenshots/manga-home.webp" width="23%" alt="Manga Home"></a>
  <a href="docs/store/screenshots/manga-details.webp"><img src="docs/store/screenshots/manga-details.webp" width="23%" alt="Manga details"></a>
  <a href="docs/store/screenshots/manga-chapters.webp"><img src="docs/store/screenshots/manga-chapters.webp" width="23%" alt="Chapter list"></a>
</p>
<p align="center">Manga Home · Manga details · Chapter list</p>

<p align="center">
  <a href="docs/store/screenshots/manga-reader.webp"><img src="docs/store/screenshots/manga-reader.webp" width="23%" alt="Manga reader"></a>
  <a href="docs/store/screenshots/manga-browse.webp"><img src="docs/store/screenshots/manga-browse.webp" width="23%" alt="Manga browse"></a>
  <a href="docs/store/screenshots/manga-discover.webp"><img src="docs/store/screenshots/manga-discover.webp" width="23%" alt="Mood discovery"></a>
</p>
<p align="center">Manga reader · Manga browse · Mood discovery</p>

## AniLumos TV — Beta Stable

Designed for the living room, with the same visual identity as the mobile edition and layouts adapted for a remote rather than a touchscreen.

- Cinematic Home, anime details and My List layouts.
- Persistent browsing navigation and high-contrast D-pad focus indicators.
- Light, Dark and AMOLED themes.
- Ambient Cinema, TV playback controls and lightweight glass rendering.
- QR account sign-in with a phone, plus manual sign-in.
- Offline anime playback, franchise watch orders, Afterglow recommendations and AniLumos Wrapped.
- Hold **Up** on Home to return to the top and navigation bar. Regular directional presses, OK and Back retain their normal behavior.

Manga reading, Anime Journal and Watch Together are mobile/tablet features, not part of the TV interface. Device-specific TV compatibility issues may still occur.

**AniLumos TV Beta Stable — install using Downloader by AFTVnews:** Open Downloader on your TV, enter code **9143603**, and follow the installation prompts. [Short link](https://aftv.news/9143603) · [Permanent TV download page](https://anilumos.onrender.com/tv.html) · [Official releases](https://github.com/vnxrgb/Anilumos/releases).

## In-app updates

Open **Settings → App → Check for updates** to download and install a compatible update. The updater selects the APK for its own edition, so a TV-only release does not replace the mobile release, and vice versa. Android may ask for permission to install unknown apps.

Enable **Receive beta updates** only if you want optional beta releases. Stable updates for both editions are available in Settings.

## Technical documentation

For developers and contributors, the [technical guide](docs/development/TECHNICAL_GUIDE.md) explains the architecture, original feature implementations, UI and playback, data integrations, releases and [contribution/license boundaries](docs/legal/CONTRIBUTION_MAP.md). Each guide links to the relevant source code and documents limitations and validation. The guide covers only source present on main.

## Building it yourself

You'll need JDK 17, Android SDK 36 and the Gradle wrapper included in this repository.

```bash
# Mobile and tablet
./gradlew :app:testMobileDebugUnitTest :app:lintMobileDebug :app:assembleMobileDebug

# Android TV and Fire TV
./gradlew :app:testTvDebugUnitTest :app:lintTvDebug :app:assembleTvDebug
```

## Credits and licenses

**Anilumos is a fork, not an app built from scratch.** Most of the underlying functionality comes from [AniLife](https://github.com/anilifecommunity/android-and-tv), and credit for that belongs to the [AniLife contributors](https://github.com/anilifecommunity/android-and-tv/graphs/contributors).

Ambient lighting uses adapted code from [Morphe](https://github.com/MorpheApp/morphe-patches). See the [implementation notes](docs/features/MORPHE_AMBIENT_PORT.md).

Watch Together includes adapted room transport code from [InterTune](https://github.com/ItzSkyeYT/InterTune). The original GPL-3.0 notices are retained; see [NOTICE](NOTICE).

Other libraries used in the app include [AndroidX / Jetpack Compose / Media3](https://github.com/androidx/androidx), [Haze](https://github.com/chrisbanes/haze), [Coil](https://github.com/coil-kt/coil), [OkHttp](https://github.com/square/okhttp), [Okio](https://github.com/square/okio), [MaterialKolor](https://github.com/jordond/MaterialKolor), and [Nayuki's QR Code generator](https://github.com/nayuki/QR-Code-generator).

**Required Morphe notice:**

> This app uses code from Morphe. To learn more, visit https://morphe.software

The [AniLife Source-Available License 1.0](LICENSE) is retained. Redistribution of modified AniLife code requires permission; the maintainer has stated that permission was obtained. Morphe-derived code has separate [GPLv3](app/src/main/assets/GPL-3.0.txt) obligations and a [required notice](app/src/main/assets/MORPHE_NOTICE.txt). See [asset licenses](docs/ASSET-LICENCES.md) for additional details.

Anilumos isn't affiliated with or endorsed by AniLife or Morphe. It doesn't host anime streams or own third-party content.

---

[Privacy](docs/PRIVACY.md) · [Security](.github/SECURITY.md) · [Support](.github/SUPPORT.md)


### Original AniLumos contributions

Copyright © 2026 [vnxrgb](https://github.com/vnxrgb).

Original software and associated documentation contributions owned by vnxrgb are offered under [GPLv3 only](LICENSE-ANILUMOS) from this licensing change onward. Earlier MIT grants remain valid; see the [historical MIT notice](licenses/anilumos/MIT-2026.txt). The grant applies only to copyright interests held by vnxrgb, not inherited AniLife code, other contributors' work, or third-party assets. No trademark rights are granted. See [copyright and license scope](docs/COPYRIGHT.md).

The repository and distributed application are not licensed as a whole under GPLv3 by this change. All applicable upstream licenses, permissions, attribution and GPLv3 obligations for covered combined works remain in effect. Compatibility of the combined distribution requires separate resolution.

### Community playback metadata

- [Tenrai](https://tenrai.org/) — unofficial public MAL episode flags and community recommendations, using its documented v1 API. Replaces the discontinued public Jikan API. No API key is embedded; public request limits and cooldowns are respected. See [Tenrai terms](https://tenrai.org/terms).

- [AniSkip](https://github.com/aniskip/aniskip-api) — anime intro, ending and recap timestamps.
- [TheIntroDB](https://theintrodb.org/) — community segment timestamps.
- [IntroDB](https://introdb.app/) — community segment timestamps, [ODbL 1.0 open data](https://api.introdb.app/open-data/).
- Anime filler data from [FillerLists and its sources](https://fillerlists.com/data), [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The app retains episode numbers and explicit classifications (filler, canon, mixed and anime canon), with the source data available under the same CC BY-SA 4.0 license.
- [AniFillerPedia](https://anifillerpedia.wiki/) — cited episode classifications for non-commercial use under its [data license](https://anifillerpedia.wiki/api/v1/license). Explicit episode classifications are cached for non-commercial use; the original data and its licensing terms remain available at the source.

These optional read-only providers need no user credentials. Unknown or mixed episodes are not treated as filler merely because a lookup returned no classification.
