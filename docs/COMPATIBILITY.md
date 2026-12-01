# AniLumos compatibility

Stable releases target Android phones and tablets. The universal signed mobile APK is `Anilumos.apk` on [GitHub Releases](https://github.com/vnxrgb/Anilumos/releases/latest). TV builds are experimental and are distributed separately.

The v2.2.0 Gradle configuration sets a base minimum SDK of 22, with an API 26 minimum in a product flavor; consult [the current build configuration](../app/build.gradle.kts) for the exact APK requirement. Manga features and individual providers may have additional requirements. Build settings do not establish real-device compatibility.

When reporting a problem, include the version, device, Android version, form factor and whether it affects anime, manga or a particular provider. See [diagnostics](DIAGNOSTICS.md) and [error codes](ERROR_CODES.md).
