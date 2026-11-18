---
id: 004.6
title: Manual checklist - downloads section (manual, mux, archive after 30 s, offline, eviction)
wave: 004
depends_on: [003.1]
---

## Goal
The manual player checklist gets a downloads section (grill assumptions: manual download, mux of separate A/V, archive after 30 s, offline playback, eviction), covering what unit tests cannot: real ffmpeg and Media3 muxing, the Flatpak permission, the Android worker.

## Scope
In: `docs/player-checklist.md`.
Not in: running it (the user does, on real hardware), any code, other docs.

## Files
- `docs/player-checklist.md`

## Steps
1. Read `docs/player-checklist.md` and `docs/features/downloads/grill.md`. Add a `## Downloads` section after `## Features` (before `## Hardware`), same table style (columns: Case, Desktop Flatpak, Android; `n/a` where a case does not apply), terse rows:
   - Manual download from the feed menu, history menu, queue button and player button; "Download audio only".
   - Download quality setting ("Same as playback" by default) is honoured.
   - Separate A/V (DASH test stream through an extension) muxes into one file that plays in sync (desktop `.mkv` via ffmpeg, Android `.mp4` via the Media3 muxer).
   - HLS/DASH manifest-only item: desktop downloads it; Android shows "Download unavailable".
   - Live item: no download entry.
   - Archive as you go: off by default; the feed card's Turn on / Not now shows once; after 30 s of playing (pauses and seeks don't count) the item appears under Archive at the height being played; audio-only mode archives audio.
   - "Always archive" on a subscription: a later refresh queues only newly published items, with the toggle off.
   - Wi-Fi only: an archive download waits on mobile data; a manual one runs (Android).
   - Pause, resume, cancel, delete (file removed), pin; a failed download retries, then shows Failed with Retry.
   - Offline playback: airplane mode / network off, a downloaded item plays from the file with title, chapters, description and sidecar subtitles; the feed shows "Downloaded".
   - Eviction: with a small cap (Settings › Downloads), the oldest-watched archive item goes first; pinned and manual items stay; the header shows space used and the cap.
   - Location: desktop "Move to ~/Videos/tyba" works inside the Flatpak (`xdg-videos/tyba`); Android moves to the SD card volume.
   - Background: Android keeps downloading with the app in the background and shows a progress notification; desktop resumes unfinished downloads at the next launch.
   - Backup restore on another device: downloads show "File missing" with "Download again"; always-archive flags and pinned state survive.

## Acceptance
```sh
grep -q '^## Downloads' docs/player-checklist.md
grep -qi 'archive' docs/player-checklist.md
grep -qi 'xdg-videos' docs/player-checklist.md
grep -qi 'Download unavailable' docs/player-checklist.md
```

## Risks
- Docs only; do not touch code or other docs.
