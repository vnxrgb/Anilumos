# Universal media — experimental foundation

Branch: feature/universal-media. This is not an enabled user-facing feature or a playable release.

## Architecture review

Reviewed ZPlay's `lib/services/scraper/stream_scraper.dart` and `lib/services/stream/stream_service.dart` on its main branch (https://github.com/VortexDevTech/ZPlay). The manager registers built-in sources, emits results progressively, isolates failures and cancels work. The broader service also supports addons and torrents. Neither addon loading nor torrent support is adopted here.

ZPlay is GPL-3.0; AniLumos retains AniLife's source-available license and separate component permissions. This implementation is independent Kotlin code, not copied or translated from ZPlay. Permission for a specific source and compatibility of any future reused code must be documented before enabling it.

## Scope

Shared mobile/TV Kotlin contracts distinguish movies from season/episode identities. The source engine provides bounded concurrency, cancellation, per-adapter deadlines, result events, deduplication, and validation of HTTPS media and subtitle origins against reviewed domains. It does not fetch media or execute remote code. Unit fixtures use example.org only; no commercial streaming service is registered.

Existing TmdbClient resolves AniList episode metadata and backdrops; it is not yet a movie/series catalog client. The existing Media3 player is not yet connected to UniversalStream. A future transport must validate redirects, manifests and subordinate media requests separately; initial URL validation alone is not a network security boundary.

## Remaining gates

- Identify an authorized source with documented access and playback terms; implement and verify its adapter.
- Implement movie/TV discovery with TMDB metadata, season lists and episode details.
- Integrate the source engine with the existing Media3 playback path and lifecycle; do not persist expiring stream URLs.
- Validate network origin/redirect rules, subtitles, quality switching, and fallback on both mobile and TV.
- Enable the movie/series UI only after end-to-end playback passes. Keep downloads disabled unless explicitly authorized.
- Compile and run tests for both flavors before any preview build.

No changes to main, release workflows, dependencies, existing screens or existing player behavior.

## Second development batch

UniversalCatalog adds TMDB popular/search, details, season and episode metadata with AppCache. It is not yet wired into AppGraph or the UI. The caller must supply a properly authorized TMDB token and follow TMDB attribution terms. No API key added to source.

OpenFilmTestSource provides an opt-in Big Buck Bunny MP4 fixture, CC BY 3.0, credited to the Blender Foundation (https://peach.blender.org/about/). The source URL is documented publicly but live delivery has not been verified. UniversalPlayback maps streams into Media3 sources with a new dedicated OkHttp client and rejects unreviewed origins, including subordinate requests. Redirects are disabled. The existing player has not been connected yet. No public commercial catalog or TV series adapter is registered. Unit tests verify identity and fixture selection, not actual playback. Existing stable UI and releases unchanged.

## Experimental discovery-to-playback screen

Debug builds only: Settings → About → Movies & TV series (experimental). The open film can be tested without a token; optional TMDB discovery accepts a user-provided read-access token for the current screen session. The catalog lists movies and series, search results, pages, details, seasons and episode metadata. Missing streams are explicitly reported. Two documented Big Buck Bunny sample URLs are available for fallback; live delivery is not yet confirmed. Credit and CC BY 3.0 license link are shown. The native Media3 test player uses a separate reviewed-origin transport and normal playback controls. It is not the full Anime PlayerSurface; Ambient Cinema, custom controls, persistent library/history and commercial playback remain unimplemented. No user plugin, release credential or server added. Debug APK artifacts are uploaded by the existing CI only on this branch after lint/build success; debug builds use a separate application ID and debug signature. No stable or preview repository release is published.

## Discovery entry points

Debug builds now expose Movies & TV series from the handheld logo's existing media dropdown, and a labeled play action in the TV top navigation. Both open the same themed universal screen; the Settings entry remains available. The app remains intentionally gated to debug builds and does not advertise commercial title playback. No changes to anime/manga mode state, stable releases or upstream code licensing. The separate test player does not yet use the full existing PlayerSurface, and general discovery still requires an optional user TMDB token.

## Internet Archive catalog adapter

The default experimental catalog now queries Internet Archive's documented Advanced Search and Metadata Read APIs (https://archive.org/developers/). It lists declared public-domain/selected permissive CC records in feature_films and classic_tv, then checks the actual item metadata, access restrictions, license, and available MP4 files before resolving streams. Classic TV records are individual archived broadcasts, not grouped seasons of a commercial catalog. The adapter uses the existing metadata cache, no API key, no plugins, and native playback. Direct archive data-node hosts are restricted to Archive subdomains, with redirects disabled. The catalog is intentionally limited to these archival collections; depositor rights declarations are not independent proof of copyright. Live API responses and playback have not been verified in this environment. TMDB discovery remains separate and optional; ZPlay commercial-site adapters and existing Ambient Cinema integration remain outstanding.

## Native Cinemeta discovery (ZPlay reference)

ZPlay's addon manager seeds Cinemeta, whose official manifest advertises movie/series catalog and meta resources. The native Kotlin CinemetaCatalog reads these metadata resources directly without installing an addon. Discovery is now the default view, with movie/series switching, search, artwork, details, seasons and episodes. Internet Archive and the open-film fixture remain separately available under Open media. IMDb IDs are independent of TMDB and Archive identities. Mainstream entries are explicitly discovery-only because no verified production playback adapter is configured. The metadata client uses the existing cache; no token or server introduced. This does not reproduce ZPlay's commercial third-party playback adapters, nor integrate Ambient Cinema. Live endpoint behavior and build/device playback require validation.


## Native movie/TV stream resource integration

The experimental screen now connects a compiled-in direct HTTP source to Cinemeta IMDb movie/episode IDs and the reviewed-origin Media3 test player. Configure `UNIVERSAL_STREAM_ENDPOINT` (or Gradle property `universalStreamEndpoint`) with the base URL of an operator-authorized Stremio-compatible stream resource; configure `UNIVERSAL_MEDIA_HOSTS` (or `universalMediaHosts`) with comma-separated, reviewed media/subtitle hosts. Both values are public in APKs: do not include private credentials, tokens or signed configuration URLs. An empty/invalid configuration leaves discovery-only behavior intact. No runtime addon installation or remote code. The response must provide direct MP4/HLS/DASH URLs with recognizable path suffixes, not embed pages, torrents or proxy-header sessions. Redirects and unreviewed media origins remain blocked. Downloads remain disabled. The screen also handles sources arriving after an earlier playback failure. Unit fixtures exercise routing and URL/format validation. No actual Vortex provider has been enabled: a direct authorized endpoint and delivery hosts still need to be supplied; the full PlayerSurface, history, Ambient Cinema and release exposure are separate work. No release or dependency changes.


## Main synchronization and local viewing library

Merged the latest main changes into the experiment without updating main. Added independent local movie/episode history with resume and completion filtering, My List, periodic progress checkpoints, and the existing Morphe ambient sampler/wash in the experimental Media3 screen. These are not AniList/MAL entries and do not store stream URLs. CI can now read the two public stream configuration repository variables. Full PlayerSurface integration and real provider endpoints remain outstanding; no claim of live playback, signed release, or on-device verification.


## Hosted provider playback experiment

Seven independent hosted-player URL adapters (ModiPlay, Nxsha, PrimeSrc, YTHD, VixSrc, VidCore, VidRock) are registered on the debug-only universal screen. Direct native results remain preferred; hosted pages use the existing EmbedWebView instead of being passed to Media3. They do not provide native Ambient Cinema or downloadable files. The debug screen accepts a TMDB ID to test the adapters without an API credential. For normal Cinemeta discovery set the public repository variable `UNIVERSAL_TMDB_PROXY` to the exact HTTPS metadata proxy endpoint implementing TMDB's `find` resource via `path` and `external_source` query parameters. The operator must control or be authorized to use that endpoint; no private tokens are embedded or reused. Missing/ambiguous ID mappings return no source. No claim of live provider playback, permissions verification, or signed preview. Hosted player navigation, TV focus, and fallback require device testing. Source URLs were independently expressed from publicly documented routing conventions in the Vortex source; no extraction code copied. The original license constraints still apply.


## Catalog-to-playback and release-signed preview

Normal movie and series catalog entries now expose playback. Exact IMDb-to-TMDB ID mapping uses the optional authorized metadata proxy first, then the public Wikidata CC0 identifier dataset (P345, P4947, P4983), with the existing metadata cache and no secret token. Missing or ambiguous IDs are not guessed; source lookup remains best-effort, and manual TMDB-ID testing remains available. Added source lookup retry and expanded playback layout. A release-signed opt-in preview is enabled by `-PuniversalMediaPreview=true`; its application ID is `com.anilumos.app.universalpreview`, distinct from stable. The default production build still excludes universal-media navigation. No stable release changes. Hosted playback uses the existing embed player; direct native streams retain the separately reviewed Media3 transport. Live provider/device verification and full shared native PlayerSurface integration remain outstanding.
