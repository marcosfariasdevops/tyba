---
name: verify-tyba
description: Drive the Tyba desktop app (Compose Multiplatform, Linux) the way a user does and capture proof. Use it to show that a UI change works in the real App, to reproduce a UI bug, or to check a feature end to end before opening the pull request. Main path is a scripted journey offscreen (real App, seeded fixture library, PNG, semantics tree and library DB as evidence). A second path opens the real Flatpak window on a throwaway data dir, for the window frame, tray and mpv playback.
---

# Verify Tyba

Tyba's surface is a desktop window (Compose for Desktop on XWayland) plus an Android build. Nothing outside the JVM can drive the window on this machine: there is no xdotool, ydotool or AT-SPI bridge for Compose on Linux. So the scripted path runs the real `App` composable offscreen through Compose's test driver. It clicks by visible text, content description and test tag, exactly what a user sees. The Android app is not covered here.

| Path | What is real | What is not | Use it for |
|---|---|---|---|
| **Journey** (`scripts/journey.sh`) | `App`, navigation, every screen, the Room database on a real SQLite file, the signed `fake-channel` and `fake-sources` extensions running in the JS runtime | Player engine (`FakeEngine`, which reports itself as playing at 12:34), download host, network (the start-up refresh is off), window frame and tray | Proving almost any UI feature, plus its DB side effects |
| **Live** (`scripts/live.sh`) | The installed Flatpak: window, tray, mpv, network | You cannot click inside it from a script. Only screenshots. It runs the **installed** build, not this checkout | Proving the window launches, how it looks, and playback by eye |

All paths below are relative to the repo root. Helpers live in `.agents/skills/verify-tyba/scripts/`. Evidence goes to `build/verify/<run>/`. Back it up before `./gradlew clean`, which deletes `build/`.

## Launch

Journey: there is no server. Each run builds, seeds a fresh library and starts and stops its own App:

```sh
.agents/skills/verify-tyba/scripts/journey.sh .agents/skills/verify-tyba/journeys/browse-subscribe.journey [run-name]
```

- The first run in a fresh worktree compiles for about 1 to 2 minutes. Later runs take 10 to 20 s.
- The script runs Gradle through `scripts/dev/tyba-gradle`, so it waits for a running CI job and queues behind other agents' builds on `/tmp/tyba-gradle.lock`. Use it rather than `./gradlew :desktopApp:shots`, which does neither.
- Ready means `transcript.txt` has its first `journey …` line. The run is over when it prints `PASS` (exit 0) or `FAILED` (exit 1). With no transcript, compilation failed: read `build/verify/<run>/gradle.log`.

Live, real window (run in the background; it stays in the foreground while the window is open):

```sh
.agents/skills/verify-tyba/scripts/live.sh start mycheck
```

- Ready means `live.sh doctor mycheck` exits 0. That takes about 5 s. On first launch the window shows an empty Feed ("No subscriptions yet") and the "Archive what you watch?" card.
- To try **this checkout** live, it must first be built into the Flatpak with `live.sh install` (several minutes). That **replaces the user's installed Tyba**, so ask the user before running it. `./gradlew :desktopApp:run` is no substitute: on this host it crashes at start with `UnsatisfiedLinkError: Unable to load library 'mpv'`, because libmpv exists only inside the Flatpak.

## Doctor

- Journey: nothing persists between runs, so there is nothing to check before one. If a run misbehaves, read `gradle.log` and the `FAIL` line in `transcript.txt`, then look at `FAILED-line-<n>.png` and `FAILED-line-<n>.tree.txt` next to them.
- Live: `live.sh doctor <name>` (read-only). It finds the instance by the data dir in its environment, so it never matches the user's own Tyba. It prints the pids, the installed Flatpak version and date, the checkout HEAD, and whether `tyba.db` exists in the throwaway dir. It exits 1 on DOWN, NOT READY or CRASH REPORTS. If the build date is older than the commits you are checking, the live window is not showing your change.

## Drive

[Journey commands, handles, seed data and driver extensions](journeys.md).

## Evidence

[Artifacts, DB checks, performance metrics and proof standards](evidence.md).

## Cleanup

- Journey: nothing to do. Each run deletes its own scratch (`.work/`, thumbnails), and no process outlives it. Remove old runs with `rm -rf build/verify/<run>` only when nobody needs that proof any more.
- Live: `live.sh stop <name>` kills only the processes whose environment has this run's data dir, deletes `build/verify/live-<name>/data`, and keeps the screenshots in `build/verify/live-<name>/`. Never `pkill tyba`, `flatpak kill <app id>` or kill by name: the user may have their own Tyba open. Run stop after every failed attempt too.

## Helpers

| Script | Invocation |
|---|---|
| `scripts/journey.sh` | `journey.sh <file.journey> [run-name]`. Exit 0 on pass, 1 on a failed step or build, 2 on usage. Prints the transcript and the evidence dir |
| `scripts/sql.py` | `python3 -I sql.py <run-dir or .db> "<SELECT …>"`. Read-only, tab-separated with a header row |
| `scripts/live.sh` | `live.sh start|doctor|stop <name>`, `live.sh shot <name> <label>`, and `live.sh install` (replaces the user's Flatpak; ask first) |
| `journeys/*.journey` | Starter journeys (30), mapped to feature files in `features/README.md`; the `perf-*` ones are described under Evidence |
