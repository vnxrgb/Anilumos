# Manga, manhwa and manhua

AniLumos v2.2.0 integrates a reading section alongside anime on mobile. Tap the Home wordmark to switch modes.

## Implementation map

All paths below refer to the current main-branch source in [the manga package](../app/src/main/java/com/anilili/manga/).

| Area | Source |
| --- | --- |
| Mode switching | ContentMode.kt, MainActivity.kt |
| Home, details, chapters and reader | MangaScreen.kt |
| Catalogue and mood discovery | MangaDiscoverySource.kt, MangaHomeTools.kt |
| Provider selection and title matching | MangaTitleProviders.kt, MangaProviderDirectory.kt, MangaTitleMatchCache.kt |
| Provider policy and health | MangaProviderPolicy.kt, MangaProviderState.kt, MangaProviderHealthCache.kt |
| Network and compatible source adapters | MangaNetwork.kt, ReviewedReaderProvider.kt, MangaSource.kt |
| Reading progress and preferences | MangaReadingStore.kt, ReaderPreferences.kt |
| Offline chapters | MangaOfflineStore.kt, MangaOfflineUi.kt, OfflineComicSource.kt |
| Local imports | LocalMangaSource.kt |
| Account tracking | MangaAccountTracking.kt |
| Diagnostics | ProviderCompatibilityReport.kt, ProviderDiagnosticJournal.kt |

The separate [manga-engine](../manga-engine/) module is part of the source tree. Discovery metadata and reading sources are distinct. Availability, languages, chapter coverage and offline eligibility vary by provider and device. Reading controls include paged and Webtoon modes, bookmarks and zoom. No universal provider availability is implied.

## Development and provenance

Retain upstream attribution, component licenses and provider terms. See the [original engine research and checkpoint history](https://github.com/vnxrgb/Anilumos/blob/cb4f22ece5973c7df27482779aa789ea203172f7/docs/MANGA_V2_ENGINE.md) for earlier experiments, dependencies and validation records. These historical observations are not a current provider-health report.
