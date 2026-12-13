# Smart Downloads

Mobile-only, opt-in rolling offline library, for content the viewer has permission to download.

- Reaching 60% playback of an in-app offline episode seeds a persistent WorkManager prefetch job for every supported window (1, 2, 3 or 5). Queue all available consecutive upcoming whole episodes without waiting for the current episode to end or each transfer to finish. Actual transfers remain serial. Episode end schedules separate completion work; only completion permits removal. Previously completed seeds are not automatically downloaded again. Do not skip catalogue gaps or specials. Network, storage and device restrictions can delay readiness.
- Replace watched downloads is a separate opt-in. The immediate next episode must be complete and, by default, have a saved subtitle for SUB (unless explicitly hard-subbed). Pending subtitles, failures, manual pauses, protected episodes, playback of the copy being removed and active exports prevent unsafe replacement. Cleanup reconciles independently after playback transitions and local video/subtitle state changes. Once the immediate successor is ready, later queued episodes do not delay deletion. Completion is recorded at episode end or an explicit next-episode action after the locally observed watched threshold. Persistent queue seeds retain the information needed to finish preparing upcoming episodes even after cleanup. Exported files are never deleted.
- Automatic transfers default to validated unmetered Wi-Fi and at least 15% battery. Charging-only is optional; mobile data requires changing the Wi-Fi setting. Manual transfers are not constrained by these preferences.
- Storage allowance is an admission estimate, 1–20 GB (default 5 GB), for automatic copies only. It includes known in-progress lengths or estimated reservations and preserves free-space headroom. It is not a strict byte cap; unknown stream sizes can exceed the estimate. Existing files are never evicted to make room.
- New episode tracking is opt-in: when the next candidate is absent, schedule a six-hour WorkManager follow-up, for up to 14 days, stopping at a known finale. Provider release timing and Android scheduling may vary.
- Automatic transfer failures can be retried within the worker's limited retry budget using the existing cache. Do not override user pauses or automatically retry manual downloads. Missing subtitle files retain the watched copy, rather than forcing deletion.
- Settings use the existing app theme and search index. Download rows distinguish automatic copies and show current-session worker statuses. Status text is not persisted across process death; scheduled jobs are.
- Downloads for You, TV and hard anime byte-quota enforcement are outside this preview.

## Device checks

Test that prefetch is absent at 59% and begins at 60% for each of the 1/2/3/5 queue options while the video is still playing; verify Ambient Cinema on downloaded episodes in FIT mode; verify SUB replacement with working and missing subtitles; ensure protected and manually paused copies remain; confirm charging and Wi-Fi gates, storage admission, retries, and release scheduling. Test light/dark/AMOLED and process restart. CI tests validate pure readiness and budget rules; real transfer behavior requires device testing.

## Manga and manhwa

Manga Smart Downloads uses the existing per-profile offline library and the same built-in adapters and access rules as manual reading. Settings → Downloads contains separate manga controls, including a 1–5 chapter window (1, 2, 3, or 5), a 1–20 GiB automatic manga allowance, Wi-Fi and charging preferences, and opt-in read-chapter replacement.

- Online reading completion queues upcoming eligible chapters already present in the loaded catalogue. Offline reading completion schedules a persistent WorkManager window, rechecking the original source, title, language and numeric chapter order. Decimal chapters are supported; ambiguous duplicate scanlations are not guessed.
- An offline chapter is replaced only when the upcoming chapter files are complete, nonempty, and their image bounds and format validate. Chapter/page bookmarks and explicit Keep chapter protection prevent deletion. An open reader, disabled replacement, profile changes, failed or paused downloads and missing files also prevent deletion.
- Automatic jobs resume from saved pages, check free space and the manga allowance before writing new pages, and defer on network/battery/charging restrictions. A transfer already fetching a page may finish that page before a policy change takes effect. Existing files are not evicted to meet the budget. Explicit manual resumes use the manual queue.
- Optional release follow-ups for completed offline chapters run approximately every six hours for up to 14 days; provider availability and Android scheduling affect timing. Online-only reading does not persist a release subscription. Local archives, unsupported adapters and TV are excluded.
- Download rows display automatic and waiting states, and per-chapter protection. Anime preferences and storage accounting remain separate.
- Unit tests cover chapter ordering, language and scanlation selection. Device validation of page integrity, protection, scheduling and retries is still required.
