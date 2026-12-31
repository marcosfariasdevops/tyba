# App performance

How Tyba's runtime speed and memory are measured, what the numbers are, and what was found to cost frame time. Build speed is in [build performance](build-performance.md).

## Measuring

### Desktop: perf journeys

The verify-tyba journeys (`.agents/skills/verify-tyba`) run the real `App` offscreen on a seeded library and time each frame on the UI thread. Each writes `perf.txt` beside its evidence:

| Journey | Times |
|---|---|
| `perf-scroll-desktop` | The Feed (600 uploads) and Library > History (240 rows): 30 and 20 flings down (cold) and back up (warm), with the heap after each |
| `perf-reader-desktop` | Fixture Comic paged (page turns forward, back, forward again) and Fixture Webtoon vertical (ten screens down and up) |
| `perf-player-desktop` | Opening the player from a card, cold and then twice warm |
| `perf-tabs-desktop`, `perf-tabs-phone` | Four rounds of tab switches and a feed scroll |

```sh
.agents/skills/verify-tyba/scripts/journey.sh .agents/skills/verify-tyba/journeys/perf-scroll-desktop.journey
JOURNEY_JFR=1 .agents/skills/verify-tyba/scripts/journey.sh .agents/skills/verify-tyba/journeys/perf-scroll-desktop.journey jfr-scroll
jfr view hot-methods build/verify/jfr-scroll/journey.jfr
jfr print --events jdk.NativeMethodSample build/verify/jfr-scroll/journey.jfr   # Skia's drawing is native
```

Read a label's `cpu` (the UI thread's CPU time) rather than its wall time: the machine is shared with the CI runner, and the CPU time moves far less. Compare two checkouts with at least two runs each, one journey at a time. `heap` lines give the heap after a full collection, the process's resident memory and the image memory cache; Skia keeps decoded images outside the heap, so the resident memory and the cache are the ones that move.

What the numbers are not: the journey draws with Skia's software rasteriser on a test clock, while the app draws on the GPU. Drawing therefore weighs more here than in the app, and a cost that is drawing (a blur, a large layer) shows larger than a user sees it. Image decoding runs on Coil's threads and is not in the frame times. The player's engine is a fake, so playback is not measured.

### Android: macrobenchmarks

`baselineprofile` holds `StartupBenchmark`, `FeedScrollBenchmark`, `TabSwitchBenchmark` and `LibraryScrollBenchmark` (History), each without and with the baseline profile, on the Gradle managed device `pixel6Api34`:

```sh
tyba-gradle :baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest
```

The emulator starts from a fresh install, with no subscriptions or history, so the scroll benchmarks measure an empty screen until the journey seeds content; startup and tab switches are meaningful as they are. The emulator needs about 3 GB on top of Gradle, so run it only while no CI job runs (tyba-gradle waits for that). There is no reader benchmark: a fresh install has no comic source, and this repository holds no source code ([ADR 0004](adr/0004-extension-trust.md)).

## Current numbers

Desktop, 2026-11-30, UI thread CPU time (two runs where a range is given):

| Journey | Label | CPU | p95 frame |
|---|---|---|---|
| perf-scroll-desktop | Feed, 30 flings back up (warm) | 5.8–6.4 s | 26–29 ms |
| | History, 20 flings back up (warm) | 3.3 s | 20–21 ms |
| perf-reader-desktop | 5 page turns (warm) | 0.9–1.1 s | 23 ms |
| | Vertical, 10 screens down | 0.6 s | 3 ms |
| perf-player-desktop | Open the player, cold (first 10 frames) | 0.5–0.6 s | 105–120 ms |
| | Open the player, warm (first 10 frames) | 0.2 s | 28–29 ms |

First composition of the App (cold JVM): 1.2–2.0 s. Memory after scrolling both grids: resident 420–470 MB, heap 38 MB, image cache 1 MB. After the reader: resident 520–540 MB, image cache 73–76 MB.

## Rules for frame time

- Drawing dominates a scroll: Skia's native drawing takes about half of the UI thread's samples on the warm Feed, so cutting composition work alone buys little.
- Never put a blur modifier on a list item: it re-runs on every frame for every item on screen (about a third of the scroll's CPU time and 150 MB of resident memory on the Feed's music and podcast cards). Blur an image once, in the image request (`BackdropBlur` in `app/ui-core/src/commonMain/kotlin/core/BackdropBlur.kt`), so the memory cache keeps the blurred copy. SFW mode's blur of artwork is one too (`ImageRequest.masked()` there); its blur of short texts is still a modifier.
- A `remember` over a whole screen state runs again with every part of it. While something plays, its progress is stored every 5 s and changes the collection's state each time, so the lists of Library are remembered over what they read alone (`rememberAllLists` in `sharedUI`'s `tracking/ReadyMadeLists.kt`); `ListRebuildsTest` holds both sides, what makes them again and what does not.
- The player's page recomposes on every tick of the position (four a second). What it hands to a long list under it stays the same object: `remember` it and reach the newest callback through `rememberUpdatedState`, as `CommentsBelow.kt` in `feature/player` does; `CommentsStayComposedTest` holds it.
- Preload with the request and the size the screen draws with (`PagePreload.kt`): a bare request decodes at the original size (38–41 MB of image cache for nine Fixture Comic pages) and, for slices and cropped or split pages, under a key the drawn request never hits.
- Keep the bytes of images that are large or many (covers, thumbnails of a list) out of a flow, a state and a list row: each collector gets a copy of its own, and a ViewModel on a back stack keeps its last state after it stops collecting. Hold what names the image and read the bytes in the image request, with a memory cache key that changes with the image (`KeptImages.kt` in `app/ui-core/src/commonMain/kotlin/core/`); a request without one decodes the image again on every draw.
- The reader's crop-border scan reads sampled pixels one at a time (about 1.2 ms per 1000x1500 page, 0.6 ms per 800x12000 strip, on Coil's thread); batching is not worth it.
- Opening the player cold spends its first frames on class loading and the first composition of the player screen; no app function stands out.

## Rules for database writes

- A list write that can take thousands of rows goes to its DAO in chunks of `SAVEPOINT_ROWS` (100), inside one `immediateTransaction`, as `FeedWrites` and `PlaylistRepository` do. Restoring a backup (`BackupTables.nonWeb.kt`) still writes each table in one call. A DAO opens a savepoint for each call, and SQLite's cost per row grows with the savepoint: with 15,000 stored feed rows, a round that rewrites them all took 2.4 s in one call per batch and 1.3 s in chunks, and with device sync on, whose triggers add writes to each row, 10.9 s and 1.1 s (JVM, 2026-12-26). A larger page cache does not help, and the bundled SQLite is built to keep that journal in memory, so no pragma changes it.
- A write over a selection of entries reads what it needs of their work once, not once for each entry. Marking read or unread goes through `HistoryWrites` (`core/sharedLogic/src/nonWebMain/kotlin/work/WorkMarks.nonWeb.kt`), made in the transaction, which keeps the marks of a work of several sources in step with each row it writes, so an entry finds what the ones before it changed.

## Memory diagnostics

- Settings > About & diagnostics > Diagnostics holds Crash reports and **Memory**. What no coroutine caught reaches the platform's own handler, which saves a crash report; Android then ends the app, and the desktop and iOS go on. A sample every 10 s, always on, on every platform: `/proc/self/status` where it exists (resident size and its anonymous, file and shared parts, peak, swap, threads), the Java heap, and platform figures (desktop: memory outside the heap and direct buffers, plus process size from the OS on Windows and macOS; Android: PSS by kind and the native heap).
- Markers in the same history: app start, screen opened (route name only), playback opened and closed, first video frame with the decoder (mpv, Media3), Android trim requests, and one the user adds. Setup facts: version, OS, Flatpak or not, JVM flags, CPUs, RAM, GPU vendor and driver from `/sys/class/drm`, Compose render API, mpv hardware decoding.
- Stored in `<data dir>/diagnostics/memory.log`: about 6 hours (2500 one-line entries), so a run that ended or crashed is still there at the next start. **Copy report** gives this run's figures (now, min, max), each marker with the resident size before it and the most within a minute after, and one row a minute for 90 minutes; **Share/Save** writes the whole history. Nothing leaves the device unless the user copies or exports it.
- The timeline shows swap and resident plus swapped, since a page swapped out leaves the resident figure without being freed.
- Native memory tracking is a desktop switch: it leaves `diagnostics/native-tracking` and the Flatpak launcher adds `-XX:NativeMemoryTracking=summary` at the next start. Samples then carry the JVM's committed total and larger categories, and `outside-jvm` (resident minus that total) estimates what native libraries hold. The Windows and macOS launchers (`jpackage`) ignore the switch; the page says when a restart has not applied it. The Flatpak launcher skips AOT training while tracking is on. The runtime image includes `jdk.management` and `jdk.jfr` for this.

## Native heap trim

- On the desktop the resident size can climb past 1.2 GB while the Java heap stays at 40–120 MB: glibc keeps freed memory in the arenas of threads that come and go (mpv decoder threads, QuickJS runs, image decodes). Capping the arenas with `MALLOC_ARENA_MAX=2` was tried and is not used: it moves the memory into fewer arenas without returning it.
- The desktop app starts with `-XX:TrimNativeHeapInterval=30000` in the Compose `jvmArgs`, so the Flatpak and jpackage installers carry it. HotSpot calls `malloc_trim` every 30 s on its own thread: each trim returned 3–230 MB (about 70 MB on average) in 4–23 ms, and the resident size settled at about 780 MB in the measured runs.
- Only glibc can trim: on Windows and macOS HotSpot turns the flag off and logs a warning at start, so `app/desktopApp/build.gradle.kts` passes it only to the Linux launcher.
- The remaining baseline (about 400 MB native, 380 MB JVM) is not growth.
