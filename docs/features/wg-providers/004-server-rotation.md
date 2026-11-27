---
id: 004.1
title: Server rotation - each new video, every N minutes after playback, random at start
wave: 004
depends_on: [003.1]
---

## Goal
Issue #255 (grill Q7, ADR 0094). Three rotation settings move the tunnel to a random other server, inside the location filter or among the imported files:
- before each new video's stream is resolved, waiting for the tunnel to settle;
- every N minutes, only once no video is open (a paused video counts as open);
- once at app start.

## Scope
In: rotation in `TunnelControl.kt`; the player hook in `Controller.kt`; a `tunnel` parameter on `testLibrary`; tests.
Not in: UI (004.2).

## Files
- `sharedLogic/src/commonMain/kotlin/network/TunnelControl.kt`
- `sharedLogic/src/commonMain/kotlin/player/Controller.kt`
- `testing/src/commonMain/kotlin/TestLibrary.kt`
- `sharedLogic/src/commonTest/kotlin/network/TunnelRotationTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`; KDoc on public and internal API. Tests: no mocks, no network, `FakeTunnel` and `FakeEngine` from `:testing`.

API in place (package `...sharedlogic.network`):
- Prefs (002.1): `TunnelRotateVideoPref`, `TunnelRotateMinutesPref` (Int, 0 = off), `TunnelRotateStartPref`, `TunnelSourcePref`, `TunnelProviderCurrentPref`, `TunnelServersPref`, `TunnelCurrentPref`, `TunnelOnPref`.
- `TunnelControl` (003.1): `providerCandidates()`, the `switching` mutex, `SETTLE_MILLIS` (20 s), `state`.
- 001.2: `List<ProviderServer>.randomOther(hostname, random)`.

1. `TunnelControl.kt`:
   - Fix from 003.1: `TunnelProviderCurrentPref` starts as `""`, and `current("")` picks the first candidate, so a reordered relay list could restart a tunnel that never switched. When a PROVIDER target reaches `Up` and `TunnelProviderCurrentPref` is empty, write the up server's hostname to it (no restart: the target is unchanged). Add a test in `TunnelRotationTest.kt`: with an empty current hostname, after Up the pref holds the started hostname, and a reordered relay list does not start the tunnel again.
   - `private val playing = MutableStateFlow(false)`.
   - `public fun playbackActive(active: Boolean)`: KDoc "True while an item is open in the player and has not ended; a timed switch waits for false (ADR 0094)."
   - `internal var minuteMillis: Long = 60_000L` and `internal var random: kotlin.random.Random = Random.Default`, both for tests.
   - `internal suspend fun rotate(): Boolean`: under `switching`, only when the state is `Up`.
     - PROVIDER: `candidates.randomOther(currentHost, random)` (needs 2+ candidates), then set `TunnelProviderCurrentPref`.
     - FILES: a random index other than the current one (2+ servers), then set `TunnelCurrentPref`.
     - Then wait up to `SETTLE_MILLIS` for `Up(name)` or `Failed(name, _)`. Return true when it moved.
     - Factor the "set the pref and wait for the new name" part shared with `switchAfterBlock`.
   - `public suspend fun beforeNewVideo()`: returns at once unless `TunnelOnPref` and `TunnelRotateVideoPref` are both on; else `rotate()`. KDoc: called by the player before a new item's stream is resolved.
   - In `start()`:
     - In the launched coroutine, before `run()`: if `TunnelRotateStartPref` and `TunnelOnPref`, pick a random server the same way but only set the pref, without waiting (nothing is up yet).
     - Launch a second coroutine for the timer: `combine(pref(TunnelOnPref), pref(TunnelRotateMinutesPref)) { on, m -> if (on) m else 0 }.distinctUntilChanged().collectLatest { m -> if (m <= 0) return@collectLatest; while (true) { delay(m * minuteMillis); playing.first { !it }; rotate() } }`.
     - Add a `// why:` that a timed switch never cuts playback.
   - Commit.
2. `Controller.kt` (`PlayerController`):
   - In `init`, add `scope.launch { combine(nowPlaying, engine.state) { np, s -> np != null && !s.ended }.distinctUntilChanged().collect { library.tunnelControl.playbackActive(it) } }`.
   - In `private suspend fun start(...)`: before `_nowPlaying.value = NowPlaying(item)`, compute `val newVideo = current == null || current.item.source != item.source || current.item.itemId != item.itemId`. Right after setting the loading `NowPlaying` and before the `coroutineScope { ... library.resolveMedia(...) }` block, call `if (newVideo) library.tunnelControl.beforeNewVideo()`.
   - Add a `// why:` that the server must change before the stream URL is resolved, because the URL may be bound to the exit IP, and that parts and reloads of the same item keep the server.
   - Imports: `kotlinx.coroutines.flow.distinctUntilChanged` if missing.
   - Commit.
3. `TestLibrary.kt`: add `tunnel: Tunnel? = null` as the last parameter of `testLibrary` and pass it to `Library(..., tunnel = tunnel)`. Commit.
4. `TunnelRotationTest.kt` (library as in `TunnelControlTest`: `Library(testDatabase(), http = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }), tunnel = tunnel)`; seed 3 provider servers or 3 imported files; set `tunnelControl.random = Random(7)` and `minuteMillis = 20` before `start()`):
   - With rotate-video on, `beforeNewVideo()` moves to a different server and returns after it is Up. With it off, nothing starts.
   - Rotation stays inside the filter (filter "ca" with 2 ca servers: it never picks de).
   - Timed, 1 "minute" (20 ms): with `playbackActive(true)` no switch happens over 300 ms; after `playbackActive(false)` a switch happens.
   - Rotate at start: with the pref on, the first `started` server is chosen by the seeded random (assert it is a valid candidate and that the pref was written before the first start).
   - FILES source: rotation picks another imported file.
   - Not Up (`failNext`): `rotate()` returns false.
   - Commit.
5. `ControllerTest.kt`:
   - Add a test with `testLibrary(tunnel = FakeTunnel())` and two imported files (`importTunnelServer`), `TunnelOnPref` and `TunnelRotateVideoPref` on, `l.tunnelControl.start()`, waiting until Up.
   - Then `c.play(rss("a"))` starts the second server; `c.play(rss("b"))` starts another; a reload of the same item (`playPart` or a quality change, whichever the tests already drive) starts none.
   - Use the existing `until { }` helper for waits. Reset `AppNetwork.tunnelHooks` is not needed (not set).
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.*' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControllerTest'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- `ControllerTest` runs under `runTest` virtual time while Room and the tunnel use real time; wait with `until { }` (it switches to `Dispatchers.Default`).
- `beforeNewVideo` with the tunnel off must cost one or two pref reads only; every controller test goes through it.
- A paused player left open holds the timer forever; that is the decision (ADR 0094), not a bug.
