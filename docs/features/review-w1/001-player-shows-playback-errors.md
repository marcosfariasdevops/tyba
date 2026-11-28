---
id: 001.2
title: "Player: show engine errors, end mpv's endless spinner, a premature EOF is not the end"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #362 (end the commit message with `Closes #362`). There are three problems:
1. `Media3Engine` fills `EngineState.error` (`androidApp/src/main/kotlin/player/Media3Engine.kt`, `error = exo.playerError?...`, about line 393), but `PlayerController.onState` (`sharedLogic/src/commonMain/kotlin/player/Controller.kt`, about line 582) never reads it. For example, a 403 on an expired stream URL freezes the frame and shows no message.
2. In `desktopApp/src/main/kotlin/player/MpvEngine.kt`, a failed `loadfile` leaves mpv idle with no `path`, so `poll()` returns early at `if (prop("path") != loadedPath) return` forever. `loaded = true, buffering = true` then stays, and `PlayerScreen` (`sharedUI/.../player/PlayerScreen.kt` about line 437) spins forever.
3. When the connection drops, mpv reports `eof-reached` and `Controller.onEvent(EngineEvent.Ended)` (about line 605) marks the item finished and calls `next()`. On a live stream, EOF just freezes.

## Scope
In scope: `PlayerController.onState` and `onEvent`, `MpvEngine.poll()`, and tests.
Out of scope: `Media3Engine` already publishes `error`, so leave it unchanged. Also out of scope: `PlaybackError.kt` and `PlayerScreen.kt`. The error screen already offers Retry (`controller.open(n.item)`), which resolves the item again (a fresh stream URL) at its saved position. That covers URLs that expire mid-session too.

## Files
- `sharedLogic/src/commonMain/kotlin/player/Controller.kt`
- `sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt`
- `desktopApp/src/main/kotlin/player/MpvEngine.kt`
- `desktopApp/src/test/kotlin/player/MpvEngineErrorTest.kt`

## Steps
1. Read `Controller.kt` around `start()` (the catch that sets `NowPlaying.error` and emits `PlayerNotice.Failed`), `onState`, `onEvent` and `record`. Read `testing/src/commonMain/kotlin/FakeEngine.kt` (do not change it: tests set `e.state.value`/`update` and call `c.onState(...)` and `c.onEvent(...)` directly, as the existing tests at `endedAdvancesQueueAndPreviousGoesBack` do).
2. `onState`: after the `np.loading || np.error != null` guard and before the tick, handle `es.error`. If it is non-null and the engine is loaded, save the progress at the last good position (`record(np, es.positionMillis, es.durationMillis)` only when `es.started`), set `_nowPlaying` to `np.copy(error = es.error)`, emit `PlayerNotice.Failed(es.error)` and return. The existing guard then stops the same error from being reported on every tick.
3. `onEvent(EngineEvent.Ended)`: before the sleep-timer and loop branches, read `val s = engine.state.value`. If `!np.live && s.durationMillis != null && s.durationMillis - s.positionMillis > PREMATURE_END_MILLIS` (a new `private const val PREMATURE_END_MILLIS = 2_000L` with a `why:` comment: a dropped connection makes the engine report EOF before the real end), do not mark the item finished or advance. Record progress at `s.positionMillis`, set `np.error` to a constant English message such as `"The stream stopped before the end"`, emit `PlayerNotice.Failed`, and return. When `durationMillis` is null, keep today's behaviour: the end cannot be told from a drop, and existing tests end items with no duration.
4. `MpvEngine`:
   - Use the injected `nanoTime` for `loadedAtNanos` in `load()` (it uses `System.nanoTime()` now), so tests control time.
   - Failed load: at the `prop("path") != loadedPath` early return in `poll()`, before returning, check `loadedPath != null && prop("idle-active") == "yes" && nanoTime() - loadedAtNanos > LOAD_FAIL_GRACE_NANOS` (about 2 s, with a `why:` comment: mpv handles `loadfile` on its own thread and is idle for a moment after the call). If true, publish once per load generation (inside `synchronized(stateLock)`, checking `generation`) `_state.value.copy(buffering = false, playing = false, error = "mpv could not open the stream")`. mpv_kmp 0.1.0's `MpvEvent` has no end-file reason, so the poll is the way to see it.
   - Live EOF: where `eof` is computed, if `src.live && eof`, reopen once per load at the current position (call the existing `restart(at) {}` path used by `reopenAtSize` for live). Guard it with a flag reset in `load()`, so a reopen that hits EOF again does not loop more than once.
5. Tests in `ControllerTest` (use `setup()` and the `rss(...)` helper):
   - `anEngineErrorShowsOnNowPlayingAndAsANotice`: play `rss("a")`, set `e.state.update { it.copy(started = true, error = "HTTP 403") }`, call `c.onState(e.state.value)`, assert `c.nowPlaying.value!!.error == "HTTP 403"` and that `c.notices` emitted `PlayerNotice.Failed("HTTP 403")`. Collect with Turbine or `backgroundScope.launch` before triggering, as other notice tests in the file do.
   - `aPrematureEndIsNotFinished`: enqueue `rss("b")`, play `rss("a")`, set the state to `positionMillis = 100_000, durationMillis = 600_000`, call `c.onEvent(EngineEvent.Ended)`, then assert item `a` is still playing (`nowPlaying.item.itemId == "a"`), `l.row("a")?.finished != true`, and `nowPlaying.error != null`.
   - Keep `endedAdvancesQueueAndPreviousGoesBack` green (its position equals its duration).
6. `desktopApp/src/test/kotlin/player/MpvEngineErrorTest.kt`: a private `MpvPort` (name it e.g. `IdleMpv`; a class name starting with `Fake` must live in `:testing`) whose `load` leaves `path` unset and `idle-active = "yes"`. Copy the shape of `TestMpv` in `MpvEngineContractTest.kt`. Build `MpvEngine(CoroutineScope(UnconfinedTestDispatcher()), port, autoPoll = false, nanoTime = { now })`, load a `StreamKind.PROGRESSIVE` source (no HLS fetch), call `poll()` with `now` under the grace and assert no error, then past the grace and assert `state.value.error != null && !state.value.buffering`.
7. `./gradlew spotlessApply`, commit with `Closes #362`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*player.ControllerTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:test --tests '*MpvEngineErrorTest' --tests '*MpvEngineContractTest'
```

## Risks
- `ControllerTest` waits in real time in places and is slow; run the class once, not in a loop.
- A real end reported a little early by mpv (rounding of `duration`) must still count as the end, hence the 2 s margin.
- `EngineState.error` after a successful reload: both engines clear it on `load()` (`MpvEngine` builds a fresh `EngineState`, and Media3 clears `playerError` on prepare). Check this in `MpvEngine.load` so a retry is not reported as failed again.
