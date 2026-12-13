# Contributing to AniLumos

Report bugs or propose changes through [GitHub Issues](https://github.com/vnxrgb/Anilumos/issues). Keep pull requests focused and discuss changes to application identity, security boundaries, providers, signing or updates before implementing them.

## Licensing and attribution

Only contribute material you have the right to submit. The inherited [AniLife license](../LICENSE), including its contribution terms where applicable, and third-party licenses remain in effect. The [AniLumos GPLv3 license](../LICENSE-ANILUMOS) covers only independently owned original contributions as identified in [COPYRIGHT.md](../docs/COPYRIGHT.md). Earlier MIT grants remain valid. Retain applicable notices and identify the license and rights for new contributions; contributing does not grant permission to redistribute the entire application under GPLv3.

## Development setup

- JDK 17
- Android SDK 36 and Build Tools 35.0.1
- The checked-in Gradle wrapper

Run relevant checks from the repository root:

```sh
./gradlew :app:testMobileDebugUnitTest :app:lintMobileDebug :app:assembleMobileDebug --max-workers=2 --no-configuration-cache
```

On Windows, use `gradlew.bat` in place of `./gradlew`. For TV changes, run the corresponding `TvDebug` tasks separately. TV builds are experimental; the existing TV manifest minimum SDK conflict must be resolved separately before claiming a passing TV build.

Mobile requires Android 8.0 (API 26). Preserve the stable application ID `com.anilumos.app`, internal source namespace `com.anilili`, signing identity and supported ABIs unless an approved migration changes them. See [compatibility](../docs/development/COMPATIBILITY.md).

## Configuration and pull requests

Follow [developer configuration](../docs/development/CONFIGURATION.md) and the [technical guide](../docs/development/TECHNICAL_GUIDE.md). Never commit signing material, credentials, private configuration or personal diagnostic reports. Optional integrations should remain safe when unconfigured.

Describe the change, affected features, security and compatibility implications, tests performed and unverified device or provider coverage. Keep stable publication separate from pull requests; see the [release runbook](../docs/release/runbook.md). Do not publish an APK as a side effect of a documentation-only change.
