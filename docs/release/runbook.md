# AniLumos stable release runbook

[Documentation home](../README.md)

1. Validate a signed mobile preview from the intended source revision.
2. Obtain maintainer approval and merge the tested changes into main.
3. Increase the Android version code and set the release version consistently in Gradle and [the stable workflow](../../.github/workflows/anilumos-stable.yml). Never reuse an existing release tag.
4. Keep the package `com.anilumos.app` and existing signing identity. Required OAuth and signing configuration belongs in the protected release environment.
5. Update the stable release trigger only when ready to publish. The workflow runs unit tests, lint, builds the universal mobile APK, verifies its signature, alignment, package and version, then publishes the APK on GitHub.
6. Verify the published release and test an in-place update. Record untested hardware and known limitations rather than describing them as passing.

Preview builds remain separate; TV builds are experimental. If a release fails, inspect its workflow logs. If a published release needs correction, issue a higher version code instead of overwriting signed assets.

See [data and releases](../development/DATA_AND_RELEASES.md), [security incident response](../security/incident-response.md) and the [historical upstream release runbook](https://github.com/vnxrgb/Anilumos/blob/cb4f22ece5973c7df27482779aa789ea203172f7/docs/release/runbook.md) for legacy recovery context. Do not use the upstream publication path for AniLumos stable releases.

---

[Back to documentation](../README.md)
