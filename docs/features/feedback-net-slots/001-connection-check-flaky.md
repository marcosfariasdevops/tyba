---
id: 001.5
title: The sync test suite passes every run (ConnectionCheckTest, SyncSelectionTest)
wave: 001
depends_on: []
---

## Goal
Issue #225. `:core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.sync.*' --tests '*ControllerTest*' --tests '*OpeningTest*'` fails about 2 runs in 3 on dev. Two `ConnectionCheckTest` tests time out at 5 s in `Fixture.until` (which ones changes per run), and `SyncSelectionTest.turningOnATypeThatIsOnPullsNothingAgain` fails with `UncaughtExceptionsBeforeTest`, so an earlier test leaks an exception. Find the cause and fix it, in the code if the code is wrong, else in the tests. Wave 001's 001.2 cannot pass its acceptance until this is fixed.

## Scope
In: the cause of both failures and their fix.
Not in: raising timeouts as the fix (only after the cause is known, and only if the work is really that slow); `Handoff.kt`, `HandoffTest.kt` (001.2); `SourceRelay.kt`, `AdmittedPeers.kt` and `core/src/commonMain/kotlin/network/*` (001.4).

## Files
- `core/src/commonTest/kotlin/sync/ConnectionCheckTest.kt`
- `core/src/commonMain/kotlin/sync/ConnectionCheck.kt`
- `core/src/commonTest/kotlin/sync/SyncSelectionTest.kt`
- any other test under `core/src/commonTest/kotlin/sync/` found to leak the exception or block `Dispatchers.Default` (not `HandoffTest.kt`)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments: only `// why:`.

1. Reproduce: run the command from Goal with `--rerun` until it fails; read `core/build/test-results/jvmTest/*.xml` for the stack traces and the stdout/stderr of the test that ran just before `SyncSelectionTest` (the leaked exception is printed there or in the failure's suppressed exceptions).
2. Find who leaks: a test whose scope (often `CoroutineScope(Dispatchers.Default)` or a `Library` scope) outlives it and throws after it ends. Fix it by cancelling and joining that scope in the test's teardown, or fix the code that throws.
3. Find why `ConnectionCheck` rounds stall: check whether another test blocks `Dispatchers.Default` threads (`runBlocking` or blocking I/O on Default), or whether `ConnectionCheck` loses a state update (a race between `start` and the probe coroutines). Fix the cause.
4. Run the command from Goal with `--rerun` 5 times; all pass. The last commit message ends with `Closes #225`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.sync.*' --tests '*ControllerTest*' --tests '*OpeningTest*' --rerun
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.sync.*' --tests '*ControllerTest*' --tests '*OpeningTest*' --rerun
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.sync.*' --tests '*ControllerTest*' --tests '*OpeningTest*' --rerun
```

## Risks
- The leaking test may be outside `sync/`; if the fix needs a file listed under Not in, stop and report blocked.
