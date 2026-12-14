# Platform compatibility

[Documentation home](../README.md) · [Support](../../.github/SUPPORT.md)

## Release channels

| Platform | Configured minimum SDK | Status |
| --- | --- | --- |
| Android phones and tablets | Android 8.0 (API 26) | Stable mobile |
| Android TV / Fire TV (ARM) | Android 6.0 (API 23) | Public beta |

The TV minimum SDK is a build requirement, not a guarantee of playback or compatibility with every Android 6.0 or Fire OS device. Fire OS 5 (API 22) is below the configured minimum. See [Gradle configuration](../../app/build.gradle.kts). Individual providers may have additional requirements.

## Installation

Choose the APK for your device from [GitHub Releases](https://github.com/vnxrgb/Anilumos/releases): `Anilumos.apk` for mobile and tablet, or `Anilumos_tv.apk` for TV. Both use the application ID `com.anilumos.app` and separate update tracks.

## Reporting issues

Include the version, device, Android version, form factor and whether the issue affects anime, manga or a specific provider. See [diagnostics](DIAGNOSTICS.md) and [error codes](../ERROR_CODES.md).

---

[Back to documentation](../README.md)
