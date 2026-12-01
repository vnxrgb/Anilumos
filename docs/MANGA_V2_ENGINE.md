# Manga, manhwa and manhua

[Documentation home](README.md) · [Architecture](TECHNICAL_GUIDE.md)

AniLumos v2.2.0 integrates a reading section alongside anime on mobile. Tap the Home wordmark to switch modes.

## Architecture

```mermaid
flowchart LR
    A[Reading catalogue] --> B[Title and provider selection]
    B --> C[Chapter list]
    C --> D[Reader]
    C --> E[Eligible offline chapters]
    E --> D
    D --> F[Local reading progress]
```

Conceptual feature flow; not a complete runtime call graph.

## Implementation map

Source map for the [manga package](../app/src/main/java/com/anilili/manga/) on the inspected main revision.

| Area | Source |
| --- | --- |
| Mode switching | [ContentMode.kt](../app/src/main/java/com/anilili/manga/ContentMode.kt), [MainActivity.kt](../app/src/main/java/com/anilili/MainActivity.kt) |
| Home, details, chapters and reader | [MangaScreen.kt](../app/src/main/java/com/anilili/manga/MangaScreen.kt) |
| Catalogue and mood discovery | [MangaDiscoverySource.kt](../app/src/main/java/com/anilili/manga/MangaDiscoverySource.kt), [MangaHomeTools.kt](../app/src/main/java/com/anilili/manga/MangaHomeTools.kt) |
| Provider selection and title matching | [MangaTitleProviders.kt](../app/src/main/java/com/anilili/manga/MangaTitleProviders.kt), [MangaProviderDirectory.kt](../app/src/main/java/com/anilili/manga/MangaProviderDirectory.kt), [MangaTitleMatchCache.kt](../app/src/main/java/com/anilili/manga/MangaTitleMatchCache.kt) |
| Provider policy and health | [MangaProviderPolicy.kt](../app/src/main/java/com/anilili/manga/MangaProviderPolicy.kt), [MangaProviderState.kt](../app/src/main/java/com/anilili/manga/MangaProviderState.kt), [MangaProviderHealthCache.kt](../app/src/main/java/com/anilili/manga/MangaProviderHealthCache.kt) |
| Network and compatible source adapters | [MangaNetwork.kt](../app/src/main/java/com/anilili/manga/MangaNetwork.kt), [ReviewedReaderProvider.kt](../app/src/main/java/com/anilili/manga/ReviewedReaderProvider.kt), [MangaSource.kt](../app/src/main/java/com/anilili/manga/MangaSource.kt) |
| Reading progress and preferences | [MangaReadingStore.kt](../app/src/main/java/com/anilili/manga/MangaReadingStore.kt), [ReaderPreferences.kt](../app/src/main/java/com/anilili/manga/ReaderPreferences.kt) |
| Offline chapters | [MangaOfflineStore.kt](../app/src/main/java/com/anilili/manga/MangaOfflineStore.kt), [MangaOfflineUi.kt](../app/src/main/java/com/anilili/manga/MangaOfflineUi.kt), [OfflineComicSource.kt](../app/src/main/java/com/anilili/manga/OfflineComicSource.kt) |
| Local imports | [LocalMangaSource.kt](../app/src/main/java/com/anilili/manga/LocalMangaSource.kt) |
| Account tracking | [MangaAccountTracking.kt](../app/src/main/java/com/anilili/manga/MangaAccountTracking.kt) |
| Diagnostics | [ProviderCompatibilityReport.kt](../app/src/main/java/com/anilili/manga/ProviderCompatibilityReport.kt), [ProviderDiagnosticJournal.kt](../app/src/main/java/com/anilili/manga/ProviderDiagnosticJournal.kt) |

The separate [manga-engine](../manga-engine/) module is part of the source tree. Discovery metadata and reading sources are distinct. Availability, languages, chapter coverage and offline eligibility vary by provider and device. Reading controls include paged and Webtoon modes, bookmarks and zoom. No universal provider availability is implied.

## Development and provenance

Retain upstream attribution, component licenses and provider terms. See the [original engine research and checkpoint history](https://github.com/vnxrgb/Anilumos/blob/cb4f22ece5973c7df27482779aa789ea203172f7/docs/MANGA_V2_ENGINE.md) for earlier experiments, dependencies and validation records. These historical observations are not a current provider-health report.

---

[Back to documentation](README.md)
