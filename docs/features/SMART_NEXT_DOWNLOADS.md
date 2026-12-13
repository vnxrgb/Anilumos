# Smart Downloads

We added Smart Downloads in v2.3.0 to keep an offline library ready for the next episode or chapter. It is opt-in, with separate anime and manga settings on mobile.

## Anime

At 60% playback of an offline episode, `SmartNextDownloads` schedules a persistent WorkManager job. The worker resolves consecutive upcoming episodes and queues a window of 1, 2, 3 or 5 downloads. Media3 transfers remain serial, but the queue is prepared without waiting for playback to end. Missing episode numbers and specials are not skipped.

We separated prefetching from watched-episode cleanup. Completion is recorded when playback ends or the next-episode action follows the watched threshold. The completed episode is removed only if replacement is enabled, the immediate successor is ready, its required subtitles are saved and the old copy is no longer playing. Protected copies and active exports are retained. The cleanup process reacts to local playback and download changes without waiting for the entire queue. Exported files remain untouched.

Manual removal is stored separately from automatic cleanup. A deleted episode is excluded from automatic queueing and retries across restarts. A new manual download clears that exclusion.

**Implementation:** [SmartNextDownloads.kt](../../app/src/main/java/com/anilili/playback/SmartNextDownloads.kt), [EpisodeDownloads.kt](../../app/src/main/java/com/anilili/playback/EpisodeDownloads.kt), [BulkEpisodeDownloads.kt](../../app/src/main/java/com/anilili/playback/BulkEpisodeDownloads.kt).

## Manga and manhwa

We integrated the same rolling-window idea into the existing per-profile chapter library. Reading completion queues available upcoming chapters; completed offline chapters can also seed a persistent worker. The worker keeps the original provider, title and language, supports decimal chapter numbers and avoids guessing ambiguous scanlations.

The reader can replace a read chapter only when the immediate successor's files are complete and their image format and dimensions validate. Bookmarks, explicit protection, open readers and failed or paused downloads prevent removal. Partial downloads resume from saved pages. Manual deletion records are scoped to the profile and chapter, and prevent automatic requeueing until the chapter is manually downloaded again.

**Implementation:** [MangaSmartDownloads.kt](../../app/src/main/java/com/anilili/manga/MangaSmartDownloads.kt), [MangaOfflineStore.kt](../../app/src/main/java/com/anilili/manga/MangaOfflineStore.kt), [MangaOfflineWorker.kt](../../app/src/mobile/java/com/anilili/manga/MangaOfflineWorker.kt).

## Download policies

| Setting | Behaviour |
| --- | --- |
| Queue size | 1, 2, 3 or 5 upcoming items. |
| Storage | Separate 1–20 GB allowances; anime uses estimated admission sizes, manga checks the allowance while saving pages. Existing copies are not evicted to meet the limit. |
| Network and battery | Validated unmetered Wi-Fi by default, minimum 15% battery, optional charging-only mode. |
| New releases | Optional follow-up roughly every six hours for up to 14 days. Manga follow-ups originate from completed offline chapters. |
| Cleanup | Optional watched/read replacement; pauses, bookmarks and protected copies are respected where applicable. |

Manual transfers are separate from automatic policy. Transfer timing depends on Android scheduling, provider availability, free storage and network conditions. TV and unsupported offline adapters are outside the mobile feature.

## Validation

The mobile preview passed unit tests, lint and signed APK assembly. The regression tests cover anime queue and replacement policies, chapter order and manual-deletion isolation. The manga storage instrumentation test covers deletion persistence and explicit restoration. Device testing confirmed the manual-redownload fix; real transfer timing and provider failure recovery still depend on device conditions.

[Back to documentation](../README.md)
