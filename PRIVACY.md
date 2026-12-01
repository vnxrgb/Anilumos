# AniLumos privacy policy

AniLumos does not send advertising analytics or general usage telemetry. Network requests are made for features used or enabled in the app, including anime and manga catalogues, reading and playback sources, subtitles, optional account syncing, update checks and diagnostics.

## Local data and accounts

App preferences, account tokens, library information, reading progress and bookmarks are stored in Android application storage. Downloaded manga chapters and download state are stored in profile-specific app storage; chapters can be deleted from the app. The app stores journal and viewing information for its local features. Optional account integrations may transmit relevant activity to the chosen account service when enabled.

Backups and exports are created at your request. Keep exported files private, especially if they include account information, viewing or reading history, or personal notes.

## Diagnostics

Diagnostic events are collected locally. When an official build has a diagnostics service configured and there is no previous stored choice, automatic diagnostic uploads are enabled by default, but reports are not scheduled until the one-time notice is acknowledged. You may turn automatic uploads off in Settings at any time; previous explicit choices are respected. If no upload service is configured, local export remains available.

Automatic uploads send at most one redacted report per day. Enabling uploads starts a new collection window; disabling uploads cancels scheduled work and removes staged reports. Manual uploads, approved crash reports and exports are also available. Screenshots are attached only if selected by the user.

Reports can include device and app configuration, performance, playback and networking diagnostics, and crash details. The app redacts sensitive fields before export, but review reports and screenshots before sharing. Diagnostic detail can be set to Standard or Enhanced.

The documented diagnostics service retention is 30 days; the configured service operator controls server-side retention. The app's local report ZIPs are cached temporarily, and reports shared through another application follow that application's policies. See [diagnostics documentation](docs/DIAGNOSTICS.md) for details.

## Third-party services

External services may receive IP addresses, request information, search queries, title or chapter identifiers, and account-related data needed for enabled integrations. Their privacy policies and terms apply. AniLumos does not operate the third-party anime streams or manga reading sources.

## Privacy and security concerns

Report security or privacy vulnerabilities privately using [GitHub Security Advisories](https://github.com/vnxrgb/Anilumos/security/advisories/new). Do not include private account data or unredacted logs in public issues. See [security policy](SECURITY.md).
