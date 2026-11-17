# Player manual checklist

Run by hand on real hardware; not automated (PRD § Testing). Shortcuts: `docs/features/player/grill.md` §9.

## How to run

- Desktop: `mst flatpak` (or `sh scripts/flatpak.sh`).
- Android: `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:installDebug`.
- Media: a PeerTube repo from `tyba-extensions` for extension items; an RSS podcast feed for MP3; the public test streams named in `spikes/desktop-player-mpv/src/main/kotlin/Main.kt` (GPAC separate A/V, Akamai DASH, Unified Streaming live HLS), reached through a dev extension or a local fixture.

## Core cases

| Case | Desktop Flatpak | Android |
|---|---|---|
| DASH separate A/V in sync (`avsync` small; no 7 s offset on desktop, EDL path) | [ ] | [ ] |
| Live HLS opens at the edge | [ ] | [ ] |
| Live HLS: DVR seek back, "Live" returns to the edge | [ ] | [ ] |
| Live HLS: no speed control, no resume | [ ] | [ ] |
| Podcast MP3 plays the enclosure | [ ] | [ ] |
| Podcast MP3 resumes after 10 s | [ ] | [ ] |
| Podcast MP3 marked finished in the last 5 % | [ ] | [ ] |

## Features

| Feature | Desktop Flatpak | Android |
|---|---|---|
| Entry from the feed and the item menu | [ ] | [ ] |
| Quality: Auto vs fixed; the default-quality setting | [ ] | [ ] |
| Audio track: system language, then original | [ ] | [ ] |
| Subtitles on/off (and `c`) | [ ] | [ ] |
| Chapters on the seek bar and in the list | [ ] | [ ] |
| Segments (fixture extension): skip toast + Undo, ask, ignore | [ ] | [ ] |
| Speed 0.25-3x, remembered | [ ] | [ ] |
| Resume; History tab: grouping, search, remove, clear with confirm | [ ] | [ ] |
| Pause history records nothing | [ ] | [ ] |
| Queue: add, play next, reorder, clear, auto-advance | [ ] | [ ] |
| Queue: Shift+N / Shift+P; notification next/previous | [ ] | [ ] |
| Background audio and mini-player | [ ] | [ ] |
| Lock-screen/notification controls | n/a | [ ] |
| Auto PiP on Home with video | n/a | [ ] |
| Audio-only mode | [ ] | [ ] |
| Every shortcut of grill §9 | [ ] | [ ] (hardware keyboard) |
| Screenshot: `~/Pictures/tyba/` inside the Flatpak (xdg-pictures) / `Pictures/tyba` | [ ] | [ ] |
| Theater and fullscreen | [ ] | [ ] |
| Stats overlay values | [ ] | [ ] |

## Hardware (open from ADR 0001)

Not blocking step 5 (grill §10).

- [ ] VA-API hwdec with `--device=dri`
- [ ] An OpenGL render path
- [ ] 1080p CPU cost
- [ ] HiDPI and fractional scaling

## Result log

| Date | Device | Build | Pass/fail | Notes |
|---|---|---|---|---|
| | | | | |
