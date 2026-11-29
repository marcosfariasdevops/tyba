---
id: 004.2
title: "Tests: sync tests on an injected clock and events instead of sleeps"
wave: 004
depends_on: [001.1, 002.1, 003.1]
---

## Goal
Part of Forgejo issue #382 (the last commit message ends with `Refs #382`; plan 004.3 closes the issue). Sync tests in the pull-request gate wait on real time:
- `sharedLogic/src/commonTest/kotlin/sync/SyncSessionTest.kt`: `anIdleSideHoldsItsChangesUntilItIsActiveAgain` (about line 127) shows a change is held with `delay(500)`; the file's `until { }` helper (about line 95) polls every 20 ms for up to 5 s; `Side.now` defaults to `System.currentTimeMillis()`; another test reads `System.currentTimeMillis()` (about line 520).
- `sharedLogic/src/commonTest/kotlin/sync/HandoffTest.kt`: the library clock is `System.currentTimeMillis()`, playback timestamps are `System.currentTimeMillis() + 1_000`, and three absence checks wait `delay(200)`, `delay(300)` and `delay(500)` (about lines 106-140).
- `sharedLogic/src/commonTest/kotlin/sync/TunnelTest.kt`: nodes are built with `dialEveryMillis = 100` (about lines 36-40) so the dial loop races the test every 100 ms, and `soon { }` polls every 50 ms.

Make them deterministic: an injected clock the test moves, events instead of sleeps for absence, explicit dial triggers instead of a fast dial loop. Plans 001.1, 002.1 and 003.1 changed these files and the code under them; build on what is on the branch.

## Scope
In scope: the three test files and their helpers; a test-only seam in sync production code only where a test cannot observe an event otherwise (for example an `internal` flow or counter that says an input was processed), with a `why:` comment.
Not in scope: `SyncServiceTest`, `AdmittedPeersTest`, `ConnectionCheckTest`, `ReachableTest` (not named in the issue); real TLS on loopback stays real (it is I/O, not a wait), and so do guard timeouts around event waits.

## Files
- `sharedLogic/src/commonTest/kotlin/sync/SyncSessionTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/HandoffTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/TunnelTest.kt`
- `sharedLogic/src/commonMain/kotlin/sync/Handoff.kt`

## Steps
Commit per test file (`test(sync): ...`); `./gradlew spotlessApply` before each commit. Keep every existing assertion. No mocks.

1. A clock the test owns: SQLite stamps local changes with its own `'now'` in the sync triggers (`SyncSchema.kt` `TICK`), and `SyncStore.apply` rejects a change more than a day ahead of the injected clock (`MAX_FUTURE_MILLIS`), so a test clock must stay near real time: take `System.currentTimeMillis()` once per test as the start, keep `val now = AtomicLong(start)`, pass `clock = { now.get() }` to `testLibrary(...)`, `SyncStore(...)` and `Side`, and move it only by `now.addAndGet(...)`. That reads the wall clock once to seed, never to wait or assert.
2. `SyncSessionTest`:
   - Run the session tests in `runTest` where the `Pipe` (in-memory, `sharedLogic/src/commonTest/kotlin/sync/Pipe.kt`) and Room on `Dispatchers.Unconfined` allow it, so `pingEveryMillis`, `idlePingEveryMillis` and `idleFlushEveryMillis` (`delay`s in `SyncSession`) run on virtual time; `advanceTimeBy` replaces waiting for them.
   - `anIdleSideHoldsItsChangesUntilItIsActiveAgain`: after `a.idle.value = true`, wait for `Message.Pace(IDLE_PING_EVERY_MILLIS)` in `pipe.fromA` with an event (make the relay hook complete a `CompletableDeferred` or send on a `Channel` when it sees it); `a.add("x")`; `runCurrent()`; assert B has nothing (the push loop is parked on the idle flush, which is virtual time now); then `a.idle.value = false` and await B's catch-up (`b.awaitCaughtUp()`, a `Channel.receive`).
   - Replace the `until { }` helper with event waits (`caughtUp.receive()`, a relay signal, or a Room `Flow.first { }`); delete it when unused. The test at about line 360 (`withTimeout(5_000) { while (...) b.caughtUp.receive() }`) is already event-driven; keep it. The one at about line 462 polls `pipe.fromB` with `delay(10)`: use a relay signal instead.
   - The test at about line 520 that reads `System.currentTimeMillis()`: derive from the test clock.
3. `HandoffTest`: the `Player` class takes the test clock; `RemotePlayback(... atMillis = now.get() + 1_000)`. For each absence check (`delay(200)`, `delay(300)`, `delay(500)`): wait for a positive signal that the input was processed, then assert nothing else happened. If `Handoff` (`sharedLogic/src/commonMain/kotlin/sync/Handoff.kt`) gives no such signal, add one with the smallest seam: for example an `internal val handled: StateFlow<Long>` it bumps after each `HandoffPref`/remote value it has evaluated, or emit through the existing event callback. The real-TLS pairing helper `soon { }` (30 s guard, 50 ms poll) may become a `StateFlow.first { }` on `pairing`/`status`.
4. `TunnelTest`: build nodes without `dialEveryMillis = 100` (the default, 15 s). Where a test needs a node to dial now, call `sync.networkChanged()` (resets the backoff and kicks the dial loop) or `sync.catchUp(...)`; pairing already kicks it (a new `sync_devices` row wakes the dial loop). Replace `soon { }` polls of `offers`/`tunnels`/`pairing` with `StateFlow.first { }` under a guard `withTimeout`.
5. Run each changed class five times (`--rerun`) to show it is stable. Last commit body ends with `Refs #382`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncSessionTest' --tests '*sync.HandoffTest' --tests '*sync.TunnelTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektTestJvm :sharedLogic:detektMainJvm
! grep -nE 'delay\((200|300|500)\)|dialEveryMillis = 100' sharedLogic/src/commonTest/kotlin/sync/SyncSessionTest.kt sharedLogic/src/commonTest/kotlin/sync/HandoffTest.kt sharedLogic/src/commonTest/kotlin/sync/TunnelTest.kt
```

## Risks
- A clock seeded far from real time makes `SyncStore.apply` reject every local change as clock-ahead; seed it from the wall clock once (step 1).
- `SyncSession` launches its pinger, sender and live collector as children of the session's scope; under `runTest` a session left running keeps the test from finishing. Cut the `Pipe` (`pipe.cut()`) at the end of each test, or run sessions in `backgroundScope`.
- `Handoff` runs against a real `PlayerController` and real sockets in `HandoffTest`; a seam in `Handoff.kt` must not change behaviour (default no-op or a flow nobody else reads).
