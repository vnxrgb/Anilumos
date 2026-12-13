# Smart Downloads

Mobile-only, opt-in rolling offline library, for content the viewer has permission to download.

- Finishing an in-app offline episode seeds a WorkManager job. Prepare the next 1, 2, 3 or 5 consecutive whole episodes, using the existing resolver, download resolution, audio/variant and offline cache. Do not skip gaps or specials.
- Replace watched downloads is a separate opt-in. The immediate next episode must be complete and, by default, have a saved subtitle for SUB (unless explicitly hard-subbed). Pending subtitles, failures, manual pauses, protected episodes, active playback and exports prevent unsafe replacement. The old episode remains until the requested window is prepared or the worker reaches a safe stopping point. Exported files are never deleted.
- Automatic transfers default to validated unmetered Wi-Fi and at least 15% battery. Charging-only is optional; mobile data requires changing the Wi-Fi setting. Manual transfers are not constrained by these preferences.
- Storage allowance is an admission estimate, 1–20 GB (default 5 GB), for automatic copies only. It includes known in-progress lengths or estimated reservations and preserves free-space headroom. It is not a strict byte cap; unknown stream sizes can exceed the estimate. Existing files are never evicted to make room.
- New episode tracking is opt-in: when the next candidate is absent, schedule a six-hour WorkManager follow-up, for up to 14 days, stopping at a known finale. Provider release timing and Android scheduling may vary.
- Automatic transfer failures can be retried within the worker's limited retry budget using the existing cache. Do not override user pauses or automatically retry manual downloads. Missing subtitle files retain the watched copy, rather than forcing deletion.
- Settings use the existing app theme and search index. Download rows distinguish automatic copies and show current-session worker statuses. Status text is not persisted across process death; scheduled jobs are.
- Downloads for You, TV, manga, and hard byte-quota enforcement are outside this preview.

## Device checks

Test the 1/2/3/5 queue options; verify SUB replacement with working and missing subtitles; ensure protected and manually paused copies remain; confirm charging and Wi-Fi gates, storage admission, retries, and release scheduling. Test light/dark/AMOLED and process restart. CI tests validate pure readiness and budget rules; real transfer behavior requires device testing.
