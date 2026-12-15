# Optional Anivexa-compatible provider client

The six additional upstream provider identifiers are registered only in builds configured with an authorized Anivexa-compatible HTTPS API base URL:

```sh
./gradlew :app:assembleMobileDebug -PauthorizedAnivexaApiUrl=https://your-authorized-service.example
```

Alternatively supply AUTHORIZED_ANIVEXA_API_URL in the build environment. This URL is public build configuration, not a secret. Do not put credentials in it.

The adapter uses the documented catalogue and watch contract, preserves episode identity, accepts standard HTTPS HLS/DASH/MP4 sources and subtitle metadata, and does not import upstream extractors or implement protected stream decoding. No service has been deployed or verified by this change. The default build exposes none of these six providers. The existing native providers remain unchanged. MMani is conservatively subject to the existing adult-provider filter until its content policy is verified. Language coverage, downloads, provider-specific skip timings and device compatibility remain unverified. This is an in-app API client, not a fully standalone native port.

Before enabling it in a release, validate service authorization, response schema, actual playback, subtitles, content policy, language routing, and mobile/TV compatibility using authorized fixtures. Upstream revision reviewed: da5cb8104015dd27777ef92f7e1823813dae49ad.
