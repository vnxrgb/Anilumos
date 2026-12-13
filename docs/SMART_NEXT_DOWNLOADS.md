# Smart Downloads: Download Next Episode (mobile preview)

This implementation is separate from the deleted bulk-prefetch experiment. Both Download Next Episode and Replace watched downloads are off by default.

- Settings > Downloads enables scheduling the immediately following whole episode when a downloaded episode actually reaches its end. WorkManager retains unique work across process restarts, subject to Android scheduling and existing provider/download service restrictions. Network, battery and space are checked before admission. Only authorized, natively downloadable sources are eligible; interactive challenges are not launched.
- Automatic downloads use the app offline library, never automatic MP4 export. Automatic transfer records carry an origin marker, and the existing download manager stops those records when automatic downloads are disabled or unmetered Wi-Fi/adequate battery conditions are lost. Manual requests are unaffected. Android network callbacks and battery broadcasts trigger reevaluation; transfers already in flight may need time to stop.
- Replacement is separately opt-in. A completed watched in-app copy is removed only after the exact next episode is available, when the previous player is closed and no export is pending/running. Exported device files are never removed. Use the episode menu's Keep this episode option to prevent smart replacement. A finale, missing episode, failed source, user pause or insufficient storage does not delete the watched copy.
- No initial bulk queue, Downloads for You recommendation downloads, automatic manga chapters, in-app mini-player, or scheduled discovery of unreleased episodes.
- Settings and episode protection are local. Device tests must verify background restrictions, network handover, download-service behavior, replacement races, and offline subtitles. Existing manual download, playback, and backup flows must be regression-tested.

Also in this preview: new diagnostics filename/header/folder branding, invalid ambient-frame rejection, and prior-source retention when source resolution fails. The uploaded crash stack is obfuscated, so the exact NaN origin is not confirmed.
