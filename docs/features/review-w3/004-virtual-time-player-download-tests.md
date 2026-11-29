---
id: 004.3
title: "Tests: player and download tests wait on flows, not 5 s polls"
wave: 004
depends_on: [001.2]
---

## Goal
Last part of Forgejo issue #382 (the last commit message ends with `Closes #382`; siblings 004.1 and 004.2 cover the library, chat and sync tests). These tests poll real time:
- `sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt`: the `until { }` helper (about line 134: `threads.run { withTimeout(5_000) { while (!cond()) delay(10) } }`) is used about 40 times; three more inline polls read settings (about lines 691, 822, 823); one test waits `threads.run { delay(300) }` to show a cancelled load did not finish (about line 939).
- `sharedLogic/src/commonTest/kotlin/download/ManagerTest.kt` (about line 106) and `sharedLogic/src/commonTest/kotlin/download/ChapterTest.kt` (about line 137): the same 5 s `until { }` poll over Room state.

Replace the polls with waits on the flow that changes (`StateFlow.first { }`, Turbine), under a guard timeout that never decides the result, and the absence check with a signal. Plan 001.2 added tests to `ControllerTest` in the same style; keep them as they are.

## Scope
In scope: the three test files, `FakeEngine` (`testing/src/commonMain/kotlin/FakeEngine.kt`) where a test polls one of its plain fields, and `docs/testing.md`'s note on `player.ControllerTest` real-time waits.
Not in scope: production player or download code, other tests.

## Files
- `sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt`
- `sharedLogic/src/commonTest/kotlin/download/ManagerTest.kt`
- `sharedLogic/src/commonTest/kotlin/download/ChapterTest.kt`
- `testing/src/commonMain/kotlin/FakeEngine.kt`
- `testing/src/jvmTest/kotlin/FakeEngineContractTest.kt`
- `docs/testing.md`

## Steps
Commit per file (`test(player): ...`, `test(download): ...`, `test(testing): ...`, `docs(testing): ...`); `./gradlew spotlessApply` before each commit. Keep every assertion. No mocks.

1. Sort the `until { cond }` call sites in `ControllerTest` by what `cond` reads:
   - `c.nowPlaying.value...` -> `c.nowPlaying.first { cond }` (it is a `StateFlow`).
   - `e.state.value...` -> `e.state.first { ... }`.
   - A Room row or setting (`l.db.settings().get(...)`, `l.row(id)`) -> the DAO's or pref's flow (`l.pref(SomePref).first { }`, or the history DAO's observe flow) with `first { }`. `testDatabase()` runs queries on `Dispatchers.Unconfined` (docs/testing.md, "Hunting a bug" 3), so many of these need no wait at all: assert right after the call that writes; drop the wait where the test passes without it.
   - A plain field of `FakeEngine` (`silenceSkipped`, `volumeNormalized`, `navigation`, `loaded`, `seeks`) -> make that field observable in `FakeEngine` (for example `public val silenceSkippedFlow: StateFlow<Boolean>` next to it, or turn `loaded` into a `MutableStateFlow<List<MediaSource>>` with a `loaded` getter kept for the existing reads) and wait on it. Keep `FakeEngineContractTest` passing; extend it if a new member needs a contract.
   - A local flag set by a fake (`fetched` in the slow-extension test) -> a `CompletableDeferred<Unit>` the fake completes.
   Keep one small helper if useful, for example `private suspend fun <T> StateFlow<T>.await(p: (T) -> Boolean): T = threads.run { withTimeout(10_000) { first(p) } }`; the timeout only guards a hang.
2. The `threads.run { delay(300) }` absence check (about line 939, the test where `next()` is cancelled by `open(rss("c"))` while a slow extension resolves): after `gate.complete(Unit)`, wait for the cancelled job to finish (join the `backgroundScope.launch { c.next() }` job) instead of sleeping, then assert as today.
3. `ManagerTest` and `ChapterTest`: replace `until { }` with `first { }` on the downloads flow the condition reads (`downloads()`/the DAO's observe flow), or assert directly where the write is synchronous; delete the helper when unused.
4. `docs/testing.md`, section Nightly, the mutation-testing bullet: `player.ControllerTest` no longer waits on real time, so remove it from the sentence that says those tests' real-time waits turn hanging mutants into slow TIMED_OUT results (keep `HandoffTest` and `LoopbackRedirectTest`, which still run real sockets). Do not change the measured numbers.
5. Run each changed class five times (`--rerun`) to show it is stable. Last commit body ends with `Closes #382`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*player.ControllerTest' --tests '*download.ManagerTest' --tests '*download.ChapterTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :testing:jvmTest --tests '*FakeEngineContractTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektTestJvm :testing:detekt
! grep -nE 'while \(!cond\(\)\) delay|delay\(300\)' sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt sharedLogic/src/commonTest/kotlin/download/ManagerTest.kt sharedLogic/src/commonTest/kotlin/download/ChapterTest.kt
sh scripts/check/docs.sh
```

## Risks
- `FakeEngine` is used by many tests in `sharedLogic` and `sharedUI`; keep its existing public members and their behaviour, add observable ones beside them.
- The extension runtime's timeout runs on real time (the comment on `until` says so); a wait on a flow under a guard timeout is fine, the guard must be generous (10 s) and never the thing the test checks.
- `:testing:detekt` may not exist under that name; if Gradle says so, use the module's detekt tasks listed by `./gradlew :testing:tasks --group verification`.
