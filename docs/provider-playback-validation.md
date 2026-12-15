# Provider playback validation

A catalogue result, returned source URL, successful unit test, or APK build is not a playback pass.

## Release gate

Use only provider-authorized playback/test content. For each affected provider (ReAnime, MKissa/AllAnime, Knob, AnimeAV1), record source revision, catalogue results, episode and audio variant, source resolution, observed playback progress, subtitle rendering, and fallback results. Mark unavailable or untested variants explicitly. Test on mobile and TV where supported. Do not merge a provider restoration claim with an unverified playback row.

The diagnostic analyzer reports catalogue availability, source outcomes and provider-attributed progress separately. Progress is an observation of player position advancing, not proof of decoded frames, subtitles, sustained playback or content authorization. Older archives lacking provider-attributed progress remain unverified. No live source requests are made by this offline analyzer.

Run locally:

```sh
cd infrastructure/diagnostics-space
python3 -m unittest test_analyze_report
python3 analyze_report.py /path/to/diagnostic.zip
```

Keep diagnostic archives private. Never commit user reports, raw playback URLs, or credentials. The scheduled upstream audit remains review-only and does not publish builds or merge candidates.
