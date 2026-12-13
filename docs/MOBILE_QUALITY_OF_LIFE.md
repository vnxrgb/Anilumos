# Mobile quality-of-life preview

This experimental branch adds an explicit mini-player, smart episode downloads, and extends the existing settings search. Stable main is unchanged.

- Mini-player: open a native episode in the windowed player, wait for video, then use the mini-player icon. The floating texture surface uses the existing service player, not another decoder; drag, pause, expand or close. Progress is saved locally. WebView, external, Cast and downloaded-player handoffs are not supported in this first pass. Ambient rendering is not mounted in the mini-player. Automatic episode advancement and full tracking/subtitle-selection parity while minimized still need work.
- Smart Downloads: disabled by default. While actively watching a native episode, queue up to the next 1, 3 or 5 eligible anime episodes through the existing offline queue. Enable only for content you are authorized to download. Unmetered Wi-Fi, charging and low-battery checks gate automatic enqueueing and automatic media transfers (checked periodically while the download manager is alive); manual transfers are unaffected. Storage limits are conservative estimates, not hard quotas. Automatic chapter downloads and scheduling newly released episodes when the app is closed are not implemented. Auto-delete is separately opt-in and removes only completed automatically downloaded episodes that reached their end in the offline player, on leaving that player.
- Search: the original settings search already supports matching keywords and opening/highlighting the target row. New smart download controls are indexed; no duplicate settings search is introduced.

## Device verification checklist

1. On phone/tablet, start a native stream, minimize in windowed mode, browse Home/Search/My List, drag, pause, expand, close. Confirm audio/video and resume position, subtitles, no second decoder, no audio leak, and PiP/background behavior.
2. Enable Smart Downloads on an authorized test title; verify counts, no duplicate requests, network/charging/battery policy, storage estimates, manual queue independence and auto-delete opt-in. Test on Wi-Fi and with network transitions. Do not assume an unavailable provider can download.
3. Search for smart, Wi-Fi, battery, storage and delete. Tap each result, confirm row spotlight, test clear/back and all three themes.
4. Run mobile unit tests and lint; physical-device playback and UI parity remain required before merging.
