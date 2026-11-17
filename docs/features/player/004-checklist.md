---
id: 004.4
title: Manual player checklist (desktop Flatpak and Android)
wave: 004
depends_on: [003.1]
---

## Goal
The PRD's manual player checklist (DASH with separate A/V, live HLS, podcast MP3), extended with this batch's features and the hardware items left open by the spike (grill §10, assumptions: written as a doc, not automated).

## Scope
In: `docs/player-checklist.md`, one link from `docs/PRD.md` § Testing.
Not in: running it (the user does, on real hardware), any code.

## Files
- `docs/player-checklist.md`
- `docs/PRD.md`

## Steps
1. Write `docs/player-checklist.md`, terse (house style: see `docs/PRD.md`, `spikes/desktop-player-mpv/RESULT.md`). Sections:
   - **How to run**: desktop `mst flatpak` (or `sh scripts/flatpak.sh`), Android `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:installDebug`; test media: an extension repo from `tyba-extensions` (PeerTube) for extension items, an RSS podcast feed for MP3, the public test streams named in `spikes/desktop-player-mpv/src/main/kotlin/Main.kt` (GPAC separate A/V, Akamai DASH, Unified Streaming live HLS) reached through a dev extension or a local fixture.
   - **Core cases** (a table, one row per case, a column per platform: Desktop Flatpak, Android): DASH separate A/V in sync (|avsync| small, no 7 s offset on desktop: EDL path), live HLS (opens at the edge, DVR seek back, "Live" returns to the edge, no speed, no resume), podcast MP3 (plays the enclosure, resume after 10 s, finished in the last 5 %).
   - **Features**: entry from the feed and item menu; quality Auto vs fixed and the default setting; audio track by system language then original; subtitles on/off and `c`; chapters on the seek bar and list; segments with a fixture extension (skip toast + Undo, ask, ignore); speed 0.25–3× remembered; resume and History tab (grouping, search, remove, clear with confirm, pause history records nothing); queue (add, play next, reorder, clear, auto-advance, Shift+N/Shift+P, notification next/previous); background audio and mini-player on both; Android lock-screen/notification controls, auto PiP on Home with video, audio-only mode; every shortcut of grill §9; screenshot (desktop `~/Pictures/tyba/` inside the Flatpak, Android `Pictures/tyba`); theater and fullscreen; stats overlay values.
   - **Hardware (open from ADR 0001)**: VA-API hwdec with `--device=dri`, an OpenGL render path, 1080p CPU cost, HiDPI and fractional scaling. Mark these as "not blocking step 5" (grill §10).
   - **Result log**: a small table to fill (date, device, build, pass/fail, notes).
2. `docs/PRD.md` § Testing: change the player bullet to end with "([checklist](player-checklist.md))".

## Acceptance
```sh
test -f docs/player-checklist.md
grep -q 'player-checklist.md' docs/PRD.md
grep -qi 'live HLS' docs/player-checklist.md
grep -qi 'xdg-pictures\|Pictures/tyba' docs/player-checklist.md
```

## Risks
- Docs only; do not touch code or other docs.
