# Native additional provider work

This revision removes the optional hosted Anivexa adapter and its build configuration. Three additional routes use ordinary direct on-device catalogue and playback interfaces: AnimeDunya (standard HLS and subtitles, sub only), AnimeNoSub (published player embeds; strict title/audio matching, no offset guessing), and Pahenime (exact AniList identity, public player embed, sub only until audio behavior is verified).

No localhost service or separately hosted API is needed. No protected-media decoding or proxy is introduced. Fixture tests do not establish live playback. AniHQ, AnimeSalt and MMani remain unimplemented. Do not claim native playback, downloads, or full subtitle/audio parity for embed routes without device validation. 
