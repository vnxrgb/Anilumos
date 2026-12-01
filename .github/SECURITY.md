# AniLumos security policy

## Supported releases

Security fixes target the [latest stable AniLumos release](https://github.com/vnxrgb/Anilumos/releases/latest) for Android phones and tablets. Older builds, previews and experimental TV builds are not guaranteed ongoing fixes. Install signed builds from the official project release channels.

AniLumos is independently maintained and based on AniLife. Report vulnerabilities affecting AniLumos to this project.

## Reporting vulnerabilities

Use a private [GitHub Security Advisory](https://github.com/vnxrgb/Anilumos/security/advisories/new), not a public issue. Include the affected version or commit, Android version, device, reproduction steps and impact. Redact credentials, cookies, private media URLs, viewing and reading history, personal notes and identifiers.

Coordinate disclosure so users can receive a fix before technical details become public. Response and remediation times are not guaranteed.

## Credentials and release integrity

Treat exposed secrets as compromised. Revoke or rotate them at the provider, update protected build configuration, and invalidate affected sessions where possible. Never post secret values in GitHub issues, pull requests or logs.

Keep APK signing keys, OAuth client secrets, bot tokens and private update credentials out of the application and public repository. Stable APKs must retain the existing package and signing identity for verified in-place updates. See the [release runbook](../docs/release/runbook.md) and [incident response](../docs/security/incident-response.md).

## Third-party code

Required upstream and third-party licenses and notices remain in place. See [COPYRIGHT.md](../docs/COPYRIGHT.md), [LICENSE](../LICENSE) and [NOTICE](../NOTICE).
