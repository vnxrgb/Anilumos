# Morphe ambient lighting integration

We ported Morphe's spatial ambient-light processing core into AniLumos's Media3 player and implemented the Android surface capture, geometry, settings and rendering integration.

## Rendering path

`VideoAmbientWash.kt` uses Android PixelCopy to sample the existing video surface. `MorpheAmbientRenderer.kt` processes the small frame on a worker dispatcher using the ported `AmbientLightMath.java` near and far linear-light grids. The resulting colors are drawn around the player. Sampling is tied to active playback; secure or invalid frames return no ambient light. Still-frame and low-memory handling reduce unnecessary work.

The port does not change video decoding or subtitle timing. The YouTube-specific controller and view hooks are not part of AniLumos. Offline playback now uses the same ambient integration.

**Code:** [AmbientLightMath.java](../../app/src/main/java/com/anilili/ui/watch/AmbientLightMath.java), [MorpheAmbientRenderer.kt](../../app/src/main/java/com/anilili/ui/watch/MorpheAmbientRenderer.kt), [VideoAmbientWash.kt](../../app/src/main/java/com/anilili/ui/watch/VideoAmbientWash.kt).

## Attribution

The original pixel-processing core is from [Morphe](https://github.com/MorpheApp/morphe-patches), copyright 2026 Morphe, under GPLv3 with its Section 7 terms. We changed the package and class accessibility and adapted the core to the existing AniLife player. The [Morphe notice](../../licenses/morphe/NOTICE), [GPLv3 license](../../licenses/morphe/GPL-3.0.txt) and packaged notices are retained. The combined application's licensing is described in [Copyright and licensing](../COPYRIGHT.md).

AniLumos is not affiliated with Morphe. The port shares the spatial processing core, not the YouTube-specific controller or complete visual implementation.

[Back to documentation](../README.md)
