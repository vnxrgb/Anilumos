# AniLumos compatibility

Stable releases target Android phones and tablets. The universal signed mobile APK is `Anilumos.apk` on [GitHub Releases](https://github.com/vnxrgb/Anilumos/releases/latest). TV builds are experimental and are distributed separately.

The v2.2.0 mobile flavor requires Android 8.0 (API 26) or newer because of the manga engine. The experimental TV flavor retains API 22 (Android 5.1). See [the current build configuration](../app/build.gradle.kts). Individual providers may have additional requirements. Build settings do not establish real-device compatibility.

When reporting a problem, include the version, device, Android version, form factor and whether it affects anime, manga or a particular provider. See [diagnostics](DIAGNOSTICS.md) and [error codes](ERROR_CODES.md).
