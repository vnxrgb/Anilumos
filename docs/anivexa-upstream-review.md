# Anivexa API upstream review

Reviewed revision: da5cb8104015dd27777ef92f7e1823813dae49ad (2026-12-12).
Reference: https://github.com/walterwhite-69/Anivexa-API

The current registry has 14 provider routes. AniLumos has 8 matching route identifiers: reanime, anikoto, animegg, anizone, kaa, animeonsen, anipm, animeheaven.

Six routes need independent review before integration: anihq, animenosub, pahenime, animesalt, animedunya, mmani. Pahenime is not treated as an alias for animepahe without evidence. MMani additionally requires content-rating review. Do not expose a new provider as playable without verified authorized playback and regression checks.

The upstream December 12 revision removed AniWaves. MKissa was removed November 23. These findings do not automatically delete AniLumos-specific integrations.

The November ReAnime catalogue fix motivates our independently implemented rejection of empty aliases. It is not a fix for Flixcloud HTTP 404. Existing domain fallback and identity checks are preserved.

No license was declared in the upstream repository metadata at review time, and no license file was found. Do not copy upstream extractor code without confirming reuse rights. The scheduled registry comparison is read-only; it neither adds sources nor imports executable code, and does not verify media playback.
