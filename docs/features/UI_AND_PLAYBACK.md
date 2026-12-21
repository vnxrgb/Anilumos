# Interface and cinematic playback

[Documentation home](../README.md) · [Architecture](../development/TECHNICAL_GUIDE.md)

We built the visual layer on AniLife's Compose and Media3 foundations. The sections below describe the original integration and subsequent offline playback work. [Contribution and license details](../COPYRIGHT.md).

## Contents

- [Optical Glass](#optical-glass)
- [Artwork ambient effects](#artwork-ambient-effects)
- [Ambient Cinema](#ambient-cinema)
- [Player controls, skip timing and Up Next](#player-controls-skip-timing-and-up-next)
- [Responsive layout and accessibility](#responsive-layout-and-accessibility)

<a name="optical-glass-ui"></a>

## Optical Glass

We separated translucent neutral surfaces from live optical effects to avoid unnecessary backdrop sampling. GlassSurface.glassCard provides rounded translucent Material surfaces with a fine rim; OpticalGlass samples a supplied LayerBackdrop only for floating chrome, avoiding a scrolling surface sampling itself. Its implementation uses Kyant Backdrop blur, optional lens refraction and highlight. On Android below API 31, disabled effects or absent backdrop, it falls back to a clipped solid surface and border. Lens refraction is conditional on API 33 and later. Navigation backing colors and opacity protect contrast against variable artwork.

GlassMaterialControls exposes Liquid, Frosted and Smoked preferences, opacity, blur and border controls through SettingsStore. Live optical glass is limited to floating navigation; other controls retain neutral surfaces, so presets have different effects depending on the component. GlassSection supports per-area glass preferences including Navigation, Home, Details, Browse, Popups and Refresh. 

**Code:** [OpticalGlass.kt](../../app/src/main/java/com/anilili/ui/components/OpticalGlass.kt) · [GlassSurface.kt](../../app/src/main/java/com/anilili/ui/components/GlassSurface.kt) · [FloatingNavigationBar.kt](../../app/src/main/java/com/anilili/ui/components/FloatingNavigationBar.kt) · [NavigationGlassContrast.kt](../../app/src/main/java/com/anilili/ui/components/NavigationGlassContrast.kt) · [GlassMaterialControls.kt](../../app/src/main/java/com/anilili/ui/settings/GlassMaterialControls.kt) · [GlassSection.kt](../../app/src/main/java/com/anilili/data/settings/GlassSection.kt) · [SettingsStore.kt](../../app/src/main/java/com/anilili/data/settings/SettingsStore.kt).

**Dependencies:** Compose/Material3 and Kyant Backdrop.

## Artwork ambient effects

HomeAmbient and DetailAmbient are distinct from video ambient lighting. They load a small 64×64 non-hardware artwork bitmap through Coil, derive colors for the relevant background, and use transparent/fallback state when artwork cannot be loaded. Home uses its list state for its presentation; Details adapts to selected artwork. These effects do not sample the playback video.

**Code:** [HomeAmbient.kt](../../app/src/main/java/com/anilili/ui/home/HomeAmbient.kt) · [DetailAmbient.kt](../../app/src/main/java/com/anilili/ui/detail/DetailAmbient.kt) · [DetailScreen.kt](../../app/src/main/java/com/anilili/ui/detail/DetailScreen.kt) · [HomeScreen.kt](../../app/src/main/java/com/anilili/ui/home/HomeScreen.kt).

## Ambient Cinema

We integrated Morphe's GPLv3 spatial ambient-light math into the Media3 player. NativeVideoAmbientSampler uses Android PixelCopy to obtain a small 96×54 frame from the playback surface, performs color processing via MorpheAmbientRenderer on a worker dispatcher, and exposes a palette for VideoAmbientWash and fullscreen side ambient rendering. The palette is scoped to episode/stream identity in WatchScreen. PlayerAmbientSampling provides a separate small-frame tint helper and expects failure on secure video surfaces. Failed samples leave the dark fallback visible without interrupting playback. The renderer runs independently of captions and playback timing. In v2.3.0, we also connected the offline player to the same ambient rendering path.

**Code:** [VideoAmbientWash.kt](../../app/src/main/java/com/anilili/ui/watch/VideoAmbientWash.kt) · [MorpheAmbientRenderer.kt](../../app/src/main/java/com/anilili/ui/watch/MorpheAmbientRenderer.kt) · [AmbientLightMath.java](../../app/src/main/java/com/anilili/ui/watch/AmbientLightMath.java) · [PlayerAmbientSampling.kt](../../app/src/main/java/com/anilili/ui/watch/PlayerAmbientSampling.kt) · [WatchScreen.kt](../../app/src/main/java/com/anilili/ui/watch/WatchScreen.kt).

**Provenance:** [Morphe integration notes](MORPHE_AMBIENT_PORT.md) and [required notice](../../licenses/morphe/NOTICE). Original integration work is distinct from Morphe's renderer; GPLv3 obligations apply to covered combined work.

## Player controls, skip timing and Up Next

- TimedSkipPopup animates a countdown only while in a supplied time window and playing; leaving the window resets its state. Timing metadata is obtained by existing and additional segment integrations. ManualSkipButtonPolicy provides a fixed-length fallback where position and duration are valid, only drawn with the controls by the player. Unknown duration is not a usable skip timeline.
- PlayerFillerSkip represents a target and callback for a positively identified filler episode with an available next non-filler target. WatchViewModel evaluates next indexes and season advancement according to skip preferences. Unknown or mixed classifications are not automatically treated as filler.
- NextEpisodeCard presents the next episode, play-now and cancel actions. Its trigger logic is intended for the end of the file, not the beginning of an outro window, so post-credit scenes can play. Autoplay and cancellation behavior are coordinated with existing player state. Afterglow is the separate terminal-series experience.
- PlayerLiquidGlass and the player layout components provide the presentation layer; Media3, source selection and stream playback remain inherited foundations.

**Code:** [TimedSkipPopup.kt](../../app/src/main/java/com/anilili/ui/watch/TimedSkipPopup.kt) · [ManualSkipButtonPolicy.kt](../../app/src/main/java/com/anilili/ui/watch/ManualSkipButtonPolicy.kt) · [AutoSkipCountdown.kt](../../app/src/main/java/com/anilili/ui/watch/AutoSkipCountdown.kt) · [PlayerFillerSkip.kt](../../app/src/main/java/com/anilili/ui/watch/PlayerFillerSkip.kt) · [NextEpisodeCard.kt](../../app/src/main/java/com/anilili/ui/watch/NextEpisodeCard.kt) · [NextEpisodeCountdown.kt](../../app/src/main/java/com/anilili/ui/components/NextEpisodeCountdown.kt) · [PlayerLiquidGlass.kt](../../app/src/main/java/com/anilili/ui/watch/PlayerLiquidGlass.kt) · [WatchViewModel.kt](../../app/src/main/java/com/anilili/ui/watch/WatchViewModel.kt).

**Tests:** [manual skip](../../app/src/test/java/com/anilili/ui/watch/ManualSkipButtonPolicyTest.kt), [filler skip](../../app/src/test/java/com/anilili/ui/watch/FillerSkipTest.kt), [next episode trigger](../../app/src/test/java/com/anilili/ui/watch/NextEpisodeTriggerTest.kt), [ambient tint](../../app/src/test/java/com/anilili/ui/watch/PlayerAmbientTintTest.kt).

## Automatic source recovery and subtitles

We extended automatic source selection to use recorded provider speed. Playback failures can trigger recovery within AniKoto before the player moves to another provider. The resolver checks available server and domain candidates, keeps subtitle tracks paired with their stream, and respects rate-limit cooldowns. Offline downloads retain supported subtitle tracks alongside the episode. Availability depends on the provider and the stream.

**Code:** [AnivexaClient.kt](../../app/src/main/java/com/anilili/data/remote/AnivexaClient.kt) · [MiruroRepository.kt](../../app/src/main/java/com/anilili/data/MiruroRepository.kt) · [WatchViewModel.kt](../../app/src/main/java/com/anilili/ui/watch/WatchViewModel.kt) · [EpisodeDownloads.kt](../../app/src/main/java/com/anilili/playback/EpisodeDownloads.kt).

## Responsive layout and accessibility

AppDeviceProfile derives phone/tablet/TV layout from window width, device signals and preferences. The device profile uses navigation rail at 600 dp or TV and expanded layout at 840 dp or TV, with different padding and low-memory effect policies. Shared device profiles and chrome components keep phone and tablet layouts responsive. TV remains experimental. Layout checks cover portrait, landscape, resized tablet windows, UI scale, theme readability and system-bar contrast.

**Code:** [AppDeviceProfile.kt](../../app/src/main/java/com/anilili/ui/adaptive/AppDeviceProfile.kt) · [UiScale.kt](../../app/src/main/java/com/anilili/ui/adaptive/UiScale.kt) · [FloatingNavigationBar.kt](../../app/src/main/java/com/anilili/ui/components/FloatingNavigationBar.kt) · [NavigationGlassContrast.kt](../../app/src/main/java/com/anilili/ui/components/NavigationGlassContrast.kt) · [Theme.kt](../../app/src/main/java/com/anilili/ui/theme/Theme.kt) · [MainActivity.kt](../../app/src/main/java/com/anilili/MainActivity.kt).

---

[Back to documentation](../README.md)
