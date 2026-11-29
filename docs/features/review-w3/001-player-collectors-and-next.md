---
id: 001.2
title: "Player: collectors survive a database error, an interrupted next or previous keeps the queue in step"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #364 (the last commit message ends with `Closes #364`). Two bugs in `sharedLogic/src/commonMain/kotlin/player/Controller.kt`:
1. The `init` block (about lines 199-210) runs `onState` and `onEvent` inside `engine.state.collect {}` / `engine.events.collect {}`. `onState` calls `record()` and `saveSession()` (Room writes, about lines 577-605); one Room failure throws out of the collector and ends progress saves for the rest of the process. In `start()` (about lines 290-300) `saveProgress()` and `saveSession()` run before the `try`, so a failing write makes a click on an item do nothing.
2. `next()` and `previous()` (about lines 556-578) call `navigation.nextItem` / `previousItem` inside `launchLoad`. `nextItem` moves the queue pointer in the database (`NavigationSource.advanceQueue`, `sharedLogic/src/commonMain/kotlin/player/Navigation.kt` about lines 148-158) and `previousItem` removes the back-stack entry (`played.removeLastOrNull()`) before `start()` runs. A second `launchLoad` (another next, previous, open, prepare, or the Ended event) cancels the first one after that move and before `start`, so the pointer points at an item that never became the playing one: an entry is skipped, and previous loses its back-stack entry.

## Scope
In scope: the two bugs above in `Controller.kt` (and `Navigation.kt` only if a helper there needs to change), with tests.
Not in scope: changing the queue's database rules in `library/Queue.kt`; other player behaviour.

## Files
- `sharedLogic/src/commonMain/kotlin/player/Controller.kt`
- `sharedLogic/src/commonMain/kotlin/player/Navigation.kt`
- `sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt`

## Steps
Commit per step with Conventional Commits headers (`fix(player): ...`, `test(player): ...`); `./gradlew spotlessApply` before each commit. Only `why:` comments. No mocks: real `testLibrary()`, `FakeEngine` (`testing`), and for navigation a small `NavigationSource` fake in the test file through `PlayerController`'s internal constructor (`PlayerController(library, engine, scope, systemLanguage, subtitleDir, navigationSource)`), shaped like `ListSource` in `sharedLogic/src/commonTest/kotlin/player/NavigationTest.kt`.

1. Tests first (red), in `ControllerTest`, all inside `runTest` with `backgroundScope`, no new real-time waits (no `delay` for absence, no new `until { }` polls; await a `StateFlow` with `first { }` or Turbine):
   - `aDatabaseErrorDoesNotStopProgressSaves`: play an RSS item, then make every write to `history` fail with a SQL trigger (`l.db.useWriterConnection { it.execSQL("CREATE TRIGGER fail_history_i BEFORE INSERT ON history BEGIN SELECT RAISE(ABORT, 'disk full'); END") }`, and the same `BEFORE UPDATE`). Drive the engine through `FakeEngine`'s state so the controller's own collector runs `onState` with a tick that records progress (do not call `c.onState` directly: the bug is in the collector). Then drop the triggers, drive one more recording tick and assert the history row has the new position.
   - `aFailedSaveDoesNotBlockTheNextItem`: play item `a`, install the failing triggers, `c.play(rss("b"))`: `b` is loaded (`e.loaded.last().url` is b's URL) and `nowPlaying` is `b`.
   - `anInterruptedNextKeepsThePointerOnThePlayingItem`: a fake `NavigationSource` over rows `a, b, c` (pointer on `a`) whose `advanceQueue` moves the pointer and then suspends on a `CompletableDeferred` gate. Play `a`, launch `c.next()` in `backgroundScope`, wait until the fake reports the move (a second `CompletableDeferred` it completes), call `c.previous()` (or `c.open(rss("x"))`) so a second load cancels the first, release the gate, join both. Assert the item at the fake's pointer equals `c.nowPlaying.value?.item` (or, for `open(x)`, that `b` was the playing item before `x`, so nothing was skipped silently: the fake's pointer is `b` and the controller showed `b`).
   - `anInterruptedPreviousKeepsTheBackStackEntry`: same idea for `previous()` with an empty queue and the back stack (`played`): play `a`, then `b` (so `a` is on the back stack), launch `previous()` with a gated `previousEntry`/`retreatQueue` that returns null so the back stack is used, interrupt with a second `previous()`, and assert the controller ends on `a` and did not drop it.
2. Collectors: wrap the body of each `init` collector that does I/O (`engine.state.collect { onState(it) }`, `engine.events.collect { onEvent(it) }`, the `navigation.source.queue` collector) so an exception is reported and the collection continues: `try { ... } catch (e: CancellationException) { throw e } catch (@Suppress("TooGenericExceptionCaught") e: Exception) { /* why: ... */ CrashReports.error("player", e) }` (use the same reporting helper other code in the module uses, `io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports`). One private helper (for example `private suspend inline fun guarded(block: suspend () -> Unit)`) used by every collector is fine.
3. `start()`: move `saveProgress()` and `saveSession()` so a failure there cannot stop the load: either inside the existing `try`, or wrapped by the same helper before it. The item must load even when the previous item's save fails.
4. Interrupted navigation:
   - `launchLoad` starts the new job with `prev?.cancelAndJoin()` (keep `loadJob?.cancel()` semantics: the last request wins) so the previous load has finished its non-cancellable part before the new one reads `_nowPlaying` or the queue.
   - `next()` / `previous()`: read `_nowPlaying.value` inside the `launchLoad` block, not before it.
   - Split `start()` into a short prelude (saves, `engine.pause()`, `navigation.left(current.item)` when pushing, `updateNavigation()`, `_nowPlaying.value = NowPlaying(item)`, `tunnelControl.beforeNewVideo()` when it is a new video) and the rest (resolve, plan, apply). In `next()` and `previous()`, run `navigation.nextItem(np)` / `navigation.previousItem(np)` together with that prelude inside `withContext(NonCancellable) { }`, then the rest normally. So the queue pointer (or back stack) moves only together with the item becoming `nowPlaying`, and a cancellation after that only stops the loading. `open`, `play`, `prepare` and parts keep calling `start()` unchanged (prelude + rest).
   - `handedOver(target)` (a comic opens in the reader) still stops before the prelude; keep that order.
5. Last commit: `fix(player): ...` with body ending `Closes #364`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*player.ControllerTest' --tests '*player.NavigationTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:lintAndroidMain
```

## Risks
- `cancelAndJoin` in `launchLoad` waits for the previous job; a previous job stuck in a non-cancellable section would delay the next load. Keep the `NonCancellable` part to the pointer move and the in-memory prelude (and the two small saves); never put `resolveMedia` in it.
- `ControllerTest` already polls with a 5 s `until` on real time in older tests; leave them (plan 004.3 rewrites them) but do not add new ones.
- Room flows in `testLibrary()` run on `Dispatchers.Unconfined` (docs/testing.md, "Hunting a bug" 3); a write and its flow emission are visible right after the call returns.
- The SQL trigger names must not start with `sync_` (`SyncStore.install` drops triggers with that prefix when sync starts).
