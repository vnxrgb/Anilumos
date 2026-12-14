# Platform compatibility

[Documentation home](../README.md) · [Support](../../.github/SUPPORT.md)

## Release channels

| Platform | Minimum SDK configured in v2.2.0 | Status |
| --- | --- | --- |
| Android phones and tablets | Android 8.0 (API 26) | Stable mobile |
| Android TV / compatible TV devices | Android 5.1 (API 22) | Experimental; current CI has a known minimum-SDK dependency conflict |

The TV SDK setting is not a verified compatibility guarantee. See [Gradle configuration](../../app/build.gradle.kts). Individual providers may have additional requirements.

## Installation

Download the universal signed mobile APK, `Anilumos.apk`, from [GitHub Releases](https://github.com/vnxrgb/Anilumos/releases/latest). Test builds are distributed separately. The stable application ID is `com.anilumos.app`; some previews share that identity and may replace the stable installation.

## Reporting issues

Include the version, device, Android version, form factor and whether the issue affects anime, manga or a specific provider. See [diagnostics](DIAGNOSTICS.md) and [error codes](../ERROR_CODES.md).

---

[Back to documentation](../README.md)
