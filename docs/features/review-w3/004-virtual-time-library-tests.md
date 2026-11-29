---
id: 004.1
title: "Tests: library and chat tests on virtual time and events instead of sleeps"
wave: 004
depends_on: []
---

## Goal
Part of Forgejo issue #382 (the last commit message ends with `Refs #382`; plan 004.3 closes the issue). These tests in the pull-request gate wait on real time:
- `sharedLogic/src/commonTest/kotlin/library/StartupTest.kt`: `startsOncePerLibrary` and `autoBackupWaitsForAFolder` (about lines 85-105) use `delay(300)` to show something did not happen, and `withTimeout(10_000) { while (written.isEmpty()) delay(10) }` polls.
- `sharedLogic/src/commonTest/kotlin/library/AutoCategoryTest.kt` (about line 218) and `sharedLogic/src/commonTest/kotlin/library/FeedTest.kt` (about line 214): `delay(300)` before counting feed emissions, to show no more come.
- `sharedLogic/src/commonTest/kotlin/library/RefreshTest.kt` (about lines 236-245): `TestCoroutineScheduler.runUntil` loops `runCurrent()` with `Thread.sleep(5)` and a 10 s wall-clock deadline.
- `sharedLogic/src/commonTest/kotlin/extension/ChatTest.kt` `sessionRuns` (about lines 160-180): `while (c.inboxes.isEmpty()) delay(1)` spins, and `delay(1_000) // let the batch window pass` relies on the session's timer lining up with the test's.

Make each one deterministic: `runTest` virtual time (`advanceTimeBy`, `runCurrent`, `advanceUntilIdle`), Turbine for flows and for absence (`expectNoEvents()` once the producer has finished), and explicit signals (`CompletableDeferred`, `Channel`) from fakes. No test may assert on elapsed wall-clock time or wait a fixed real duration.

## Scope
In scope: only the tests named above (and the helpers in the same files). Production code changes only where a test cannot reach virtual time otherwise, by injecting a dispatcher or a clock as a parameter with today's value as default (detekt's `InjectDispatcher` pattern); say why in a `why:` comment.
Not in scope: other tests with real-time waits (`TunnelControlTest`, `TunnelControlProviderTest`, `TunnelRotationTest`, `ReachableTest`, `PrefStateTest`, `SeriesSectionsTest`); the sync tests (004.2); the player and download tests (004.3).

## Files
- `sharedLogic/src/commonTest/kotlin/library/StartupTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/AutoCategoryTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/FeedTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/RefreshTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/ChatTest.kt`
- `sharedLogic/src/commonMain/kotlin/library/Startup.kt`

## Steps
Commit per test file (`test(library): ...`, `test(extension): ...`); `./gradlew spotlessApply` before each commit. Keep each test's meaning: what it asserts must stay asserted. Read `docs/testing.md` ("Flows and properties", "Hunting a bug" 3: `testDatabase()` runs Room queries on `Dispatchers.Unconfined`, so a write and the flow emission it causes happen on the caller).

1. `StartupTest`: find how `startupTest { scope -> }` builds its scope. Run `Library.start(scope, ...)` on the `runTest` scheduler (a `TestScope`'s `backgroundScope`, or a scope from `StandardTestDispatcher(testScheduler)`). If `start` launches its timers on a hard-coded dispatcher, add a dispatcher (or the scope already passed in) as a parameter in `Startup.kt` with today's value as default. Then:
   - `startsOncePerLibrary`: the clock lambda already advances by the backup interval per call; after `advanceUntilIdle()` (or `advanceTimeBy` past one interval and `runCurrent()`), `written.size == 1` with no sleep.
   - `autoBackupWaitsForAFolder`: `advanceTimeBy` well past the 20 ms interval and `runCurrent()`; assert nothing written; set the folder; `advanceTimeBy` one interval; assert one written.
   - The `withTimeout(10_000) { ... first { it.running } }` waits in `aRefreshReportedFromAScreenOutlivesTheScreen` are event waits and may stay if they await a flow, not a poll.
2. `AutoCategoryTest` and `FeedTest`: replace the hand-made `launch { flow.collect { emissions.incrementAndGet() } }` + `delay(300)` with Turbine: `l.feed(...).test { ... }` started before the work, consume items until the expected final size, then (the categorisation or refresh call has returned, so every write and its emission are done) `expectNoEvents()` and count what was received for the existing bound (`<= 2 + n / WRITE_BATCH + 2`). If emissions arrive from Room on another thread in these tests, collect on the test dispatcher and call `runCurrent()` before `expectNoEvents()`.
3. `RefreshTest`: replace `runUntil` (the `Thread.sleep(5)` loop) at each call site with a signal: the test's fake source or `MockEngine` handler completes a `CompletableDeferred` (or sends on a `Channel`) at the point the test waits for, and the test awaits it, then `runCurrent()`/`advanceUntilIdle()`. If the round's database calls resume on the test dispatcher from Room's threads, build the library with the test database helper that runs queries on `Dispatchers.Unconfined` (`testLibrary()` does) so there is no thread hop to wait for. Delete `runUntil` when unused.
4. `ChatTest.sessionRuns`: give `Scripted` a `Channel<Unit>` (or a `CompletableDeferred`) it signals when it creates an inbox, and await it instead of `while (c.inboxes.isEmpty()) delay(1)`. For the batch window, await the `ChatEvent.Messages` event the collector expects (or `advanceTimeBy` the window when the session's timer runs on the test scheduler); do not rely on `delay(1_000)` matching a timer on another dispatcher.
5. Run each changed test class five times in a row (`--rerun` re-runs the task) to show it is stable, then commit. Last commit body ends with `Refs #382`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.StartupTest' --tests '*library.AutoCategoryTest' --tests '*library.FeedTest' --tests '*library.RefreshTest' --tests '*extension.ChatTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektTestJvm
! grep -nE 'Thread\.sleep|delay\(300\)' sharedLogic/src/commonTest/kotlin/library/StartupTest.kt sharedLogic/src/commonTest/kotlin/library/AutoCategoryTest.kt sharedLogic/src/commonTest/kotlin/library/FeedTest.kt sharedLogic/src/commonTest/kotlin/library/RefreshTest.kt
```

## Risks
- `Library.start` may launch work on `library.scope` (a real dispatcher); if so the dispatcher parameter in `Startup.kt` is the smallest change; keep its default so production does not change.
- A Turbine `expectNoEvents()` is only meaningful once the producer is done; call it after the work under test returned, never as a timer.
- Some of these tests use `runBlocking` today; switching one to `runTest` changes which dispatcher `launch` uses. Use `backgroundScope` for collectors so `runTest` does not wait for them.
