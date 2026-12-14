---
name: verify-tyba
description: Drive the Tyba desktop app (Compose Multiplatform, Linux) the way a user does and capture proof. Use it to show that a UI change works in the real App, to reproduce a UI bug, or to check a feature end to end before opening the pull request. Main path is a scripted journey offscreen (real App, seeded fixture library, PNG, semantics tree and library DB as evidence). A second path opens the real Flatpak window on a throwaway data dir, for the window frame, tray and mpv playback.
---

# Verify Tyba

Tyba's surface is a desktop window (Compose for Desktop on XWayland) plus an Android build. Nothing outside the JVM can drive the window on this machine: there is no xdotool, ydotool or AT-SPI bridge for Compose on Linux. So the scripted path runs the real `App` composable offscreen through Compose's test driver. It clicks by visible text, content description and test tag, exactly what a user sees. The Android app is not covered here.

| Path | What is real | What is not | Use it for |
|---|---|---|---|
| **Journey** (`scripts/journey.sh`) | `App`, navigation, every screen, `Library` on a real SQLite file, the signed `fake-channel` and `fake-sources` extensions running in the JS runtime | Player engine (`FakeEngine`, which reports itself as playing at 12:34), download host, network (the start-up refresh is off), window frame and tray | Proving almost any UI feature, plus its DB side effects |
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

A journey is a text file with one command per line. `#` starts a comment, and so does ` #` after a command. Optional header lines come first: `size phone|tablet|desktop` (default desktop: 1440×900; phone is 411×891 at 2x) and `seed showcase|showcase+bulk|showcase+chapter|empty` (default showcase; `showcase+bulk` adds 600 feed uploads for a long scroll; `showcase+chapter` adds a finished 3-page download of Fixture Comic chapter 1, for the offline reader; `empty` seeds nothing). Every action waits up to 5 s for its target and fails the run if the target never appears.

| Command | Does |
|---|---|
| `click <text>` | Clicks the first clickable node whose text is exactly `<text>` (buttons, tabs, chips, menu items, list rows) |
| `desc <description>` | Clicks the node with that content description (icon buttons: `More` on a card, `More options` on a bar, `View`, `Back`, `Manage groups`; FABs by `tag create-fab`) |
| `card <title part>` | Clicks a media, channel or playlist card. Cards carry their title in the merged content description, not in text |
| `tag <testTag> [n]` | Clicks by test tag (`chips-more`, `key-add-<Action>`, `key-recorder`); with `n`, the n-th node with that tag (`tag link-tab-member 2`) |
| `nth <n> <text>` | Clicks the n-th clickable node whose text is exactly `<text>` (several `Link` buttons) |
| `more <title part>` | Opens the `More` menu of the card whose description contains the text |
| `type <text>` / `submit <text>` | Types into the last text field on screen; `submit` also presses Enter |
| `clear` | Empties the last text field (a prefilled search) |
| `fill <label>\|<text>` | Types into the field labelled `<label>` when a form has several (a group's `Name`) |
| `settings [category]` | Opens Settings (gear or rail item), then a category such as `Extensions`, `Language`, `Devices`, `Data & backup`, `Keyboard shortcuts` or `About` |
| `library <section>` | Library tab (Back to the section list first on a phone), then `Updates`, `Queue`, `History`, `Bookmarks`, `Downloads` or `Playlists` |
| `subscriptions` | The Subscriptions button in the **Feed** top bar (run `click Feed` first when elsewhere) |
| `chip <label>` | A Feed/Subscriptions filter chip, opening the overflow when needed |
| `scroll <text>` | Scrolls the list that holds `<text>` (a text, or part of a card's description) until it shows |
| `expect <text>` / `expect-card <title part>` (alias `expect-desc`) | Fails unless the text or card shows within 5 s |
| `absent <text>` | Fails if any text or description still contains it |
| `ctrl-k` | Presses Ctrl+K (opens Browse and its search) |
| `custom <testTag> <label part>` | Runs the custom accessibility action whose label contains the text, on the node with that tag (a reorderable row's `Move … up`, since a journey cannot drag) |
| `slide <testTag> <value>` | Sets a slider to a value through its accessibility action (the library dialog's `score-slider`: 0 is no score, then the scale's steps) |
| `middle` | Clicks the middle of the window (the comic reader shows or hides its bars) |
| `hover` | Moves the mouse over the middle of the window (brings back the player's hidden controls) |
| `key <name>` | Presses a key on the window: `Right`, `Left`, `Down`, `Up`, `PageDown`, `PageUp`, `Space`, `Home`, `End`, `Escape` (the comic reader turns pages with them) |
| `wait <ms>` | Advances the UI clock |
| `frames <label> <text>` | Clicks the tab or button with that text and times each of the next 60 frames (composition, layout and drawing) under `<label>` |
| `frames-card <label> <title part>` | The same for a media card (opening the player) |
| `fling <label> <n>` | Scrolls the largest list `n` times by most of its height and times each frame under `<label>`; a negative `n` scrolls back up |
| `turns <label> <key> <n>` | Presses the key `n` times and times each page turn's frames under `<label>` (the comic reader) |
| `heap <label>` | Records the heap in use after a full collection and the process's resident memory (Skia keeps decoded images outside the heap) |
| `shot <label>` | Writes `NN-<label>.png` and `NN-<label>.tree.txt` (the semantics tree with every text, description, role and action) |

Finding handles: after any `shot`, `grep -n "Text = \|ContentDescription = " build/verify/<run>/NN-<label>.tree.txt` lists what you can click. Starter journeys are in `journeys/`; `features/README.md` maps each to its feature file, and `features/` lists, per feature, the paths and the seed data they rely on.

Seed data (`seed showcase`, from `testing/src/jvmMain/kotlin/Showcase.kt`): subscriptions such as "Retro Bytes", "Linus Tech Notes" and "Fake Channel"; groups "Retro", "Podcasts" and "Night shift"; and feed, history, bookmarks, queue, downloads and playlists, including "Retro computing", "Synced starters", "Liked" and "Disliked". The fake-channel extension answers Browse searches: `cats` returns "cats 1…4", made by the unsubscribed channel "Shorts Only". Its media-link fixtures (three works titled "Fixture Comic" and the channel "Fake Channel Clips") are described once, in [features/media-links.md](features/media-links.md).

Steps run on the Swing event thread, as the App does, because zoomimage (the comic reader's zoom) refuses any other thread on desktop.

To check something no journey command covers (a key chord, a hover), add a command to `desktopApp/src/test/kotlin/verify/Journey.kt` (`step`). Build it on the helpers in `desktopApp/src/test/kotlin/shots/ShotsNav.kt` so it stays a user action. Never call into `Library` from a journey.

## Evidence

`build/verify/<run>/` holds `journey.txt` (a copy of what ran), `transcript.txt` (one line per step with ok/FAIL and timing), the PNG and tree pairs, `final.png`, `final.tree.txt`, `gradle.log`, and `library.db` (plus `-wal` and `-shm`; keep the three together). A journey with `frames`, `fling`, `turns` or `heap` also writes `perf.txt`: the first composition's time, each `heap`, and per label the frames, total wall time, the UI thread's CPU time, worst, 95th percentile and frames over 16 ms. The perf journeys (`journeys/perf-*.journey`) time tab switches, the Feed and History scrolls, the reader and opening the player; [performance](../../../docs/performance.md) has the method and the current numbers. Run one at a time; the CPU time is steadier than the wall time on a shared machine. `JOURNEY_JFR=1 journey.sh …` also records the steps with JFR into `journey.jfr` (read it with `jfr view hot-methods` or `jfr print --events jdk.NativeMethodSample`).

Side effects: query the library the journey left behind, read-only:

```sh
python3 -I .agents/skills/verify-tyba/scripts/sql.py build/verify/<run> "SELECT name FROM sqlite_master WHERE type='table'"
```

Proof standards:
- Drive the user's path: what they click, starting from where they would start. Never use internal setters, `e.library.*` calls or test-only routes.
- Capture the action and the result: a `shot` before the decisive click and one after it, not just the final screen.
- Re-observe a mutation from a second view (subscribe in Browse, then find it in Subscriptions) **and** in `library.db` (`subscriptions`, `group_members`, `playlist_items`, `settings`, …).
- Look at the PNGs yourself before you claim anything. A PASS only means every target appeared.
- The fake engine, download host and offline start-up are the only stand-ins, and each sits at a production boundary: mpv, the filesystem and muxer, the network. A claim about playback, real downloads or a live source needs the live path or the user's Flatpak test, so say that, and do not count a journey as proof of it.
- Live screenshots (`live.sh shot <name> <label>`) capture the **active** window. Check that the PNG shows Tyba before you cite it.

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
