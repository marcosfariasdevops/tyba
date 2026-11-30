---
id: 001.2
title: Fix the races behind the flaky ConnectionCheckTest and SyncServiceTest
wave: 001
depends_on: []
---

## Goal
Two `sharedLogic` jvm tests failed in CI under its one-worker, loaded test JVM while they pass alone:
- `ConnectionCheckTest.restartMidRunForgetsTheRoundBefore`: `TimeoutCancellationException` (run 766, 2026-11-29).
- `SyncServiceTest.aFullAddressLosesItsOldestSilentConnection`: `java.net.SocketTimeoutException at NioSocketImpl.java:277` (runs 736 and 762). Run 762 already had the client read timeout raised from 5 s to 10 s (commit 20b856c3), so it is not plain slowness.

Remove each race so the test is deterministic. Rules (issue #438): no retries, no longer timeouts or sleeps as the fix, no `@Ignore`. Fix the code instead of the test where the code is wrong.

## Scope
In: `sharedLogic/src/commonTest/kotlin/sync/ConnectionCheckTest.kt`, `sharedLogic/src/commonTest/kotlin/sync/SyncServiceTest.kt`, and `sharedLogic/src/commonMain/kotlin/sync/SyncService.kt` only if the diagnosis below shows a product bug.
Not in: any other test, Gradle files, CI.

## Files
- `sharedLogic/src/commonTest/kotlin/sync/ConnectionCheckTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncServiceTest.kt`
- maybe `sharedLogic/src/commonMain/kotlin/sync/SyncService.kt`

## Steps

### A. ConnectionCheckTest (cause known)
The test:
```kotlin
check.start(listOf("d"))
until { it.devices["d"]?.addresses != null }
val first = gate("a1")
renew("a1")
check.start(listOf("d"))
calledTimes("a1", 2)
```
`ConnectionCheck.start` (`sharedLogic/src/commonMain/kotlin/sync/ConnectionCheck.kt`) writes the device's addresses and then `launch`es one probe coroutine per address on the fixture's scope (an 8-thread pool, `TestThreads`). `until { addresses != null }` returns as soon as the addresses are written, before that probe coroutine has been dispatched. On a loaded JVM the second `check.start` then cancels the first round while its probe coroutine has not started yet; a coroutine cancelled before it starts never runs its body, so `dial("a1")` is called only once (by the second round) and `calledTimes("a1", 2)` times out after 5 s. There is a second, smaller race: the fixture's `dial` lambda counts the call (`calls.merge`) before it takes its gate (`gate(a).await()`), so a test that saw the call cannot know whether the first round waits on `first` or on the renewed gate.

Fix, test only (the product behaviour, "a restart cancels the round before and drops its late answers", is right):
1. In `Fixture`, take the gate before counting the call:
   ```kotlin
   { a ->
       // why: the gate is taken before the call is counted, so a test that saw the call knows which gate the call waits on
       val g = gate(a)
       calls.merge(a, 1, Int::plus)
       if (failing) throw IllegalStateException("boom")
       g.await()
   },
   ```
2. In `restartMidRunForgetsTheRoundBefore`, replace `until { it.devices["d"]?.addresses != null }` with `calledTimes("a1", 1)` and a `why:` comment: the first round's probe must be running (waiting on its gate) before the restart, or the restart cancels it before it starts. The rest of the test stays.
3. Read the other tests of the class for the same pattern (a gate taken or renewed, or a second `start`/`probe`, before the earlier call is known to run). `aTypedProbeRunsAndClears` already waits with `calledTimes` before its second `probe`; leave tests that are already ordered alone.

### B. SyncServiceTest.aFullAddressLosesItsOldestSilentConnection (diagnose first)
What the test does: node B starts; the test opens `MAX_UNADMITTED_PER_HOST` (4) TLS connections from 127.0.0.1 with `stranger(b)` (each generates a device identity, builds an `SSLContext` and completes a full TLS 1.3 handshake with a 10 s `soTimeout`), then a fifth (`newest`), reads B's `Hello` on `newest`, then reads `oldest` until EOF or a non-timeout `IOException` inside `runCatching`.

What the code does (`SyncService.kt`): `acceptLoop` accepts a socket, takes an unadmitted slot at once with `unadmitted.hold(host) { c.close() }` (before any handshake) and launches the handler on `runScope` (`Dispatchers.IO`). `UnadmittedSlots.hold` evicts the oldest holder of the same host when the host already holds 4, and closes it synchronously, on the accept loop. The handler runs the server handshake (`greetingTimeoutMillis`, 15 s), reads `dao.device(...)` and `name()` from Room, and sends its `Hello` (`greet`).

What the failure tells: the `SocketTimeoutException` is not the test's own "still open" assertion (the reads of `oldest` are inside `runCatching`, so a timeout there becomes an `AssertionError`). It came from a call outside `runCatching`: a client `startHandshake()` in `stranger()` or `SocketChannel(newest).receive()`. So B did not answer a new connection, a handshake or its hello, for 10 s. The eviction itself is not what timed out.

1. Reproduce under load and get the full trace. CI shows only the top frame, the XML report has the whole trace:
   ```sh
   pids=; for c in $(seq "$(nproc)"); do timeout 900 sh -c 'while :; do :; done' & pids="$pids $!"; done
   for i in $(seq 20); do tyba-gradle :sharedLogic:jvmTest --tests '*SyncServiceTest' --rerun -q || break; done
   kill $pids
   ```
   then read `sharedLogic/build/test-results/jvmTest/TEST-io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncServiceTest.xml`. If it does not fail, run the whole `io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.*` package under the same load (more tests in the JVM before it, as in CI). To see what B is doing at the stall, temporarily wrap the test body so that on `SocketTimeoutException` it prints `Thread.getAllStackTraces()` to stderr before rethrowing (the XML report keeps stderr). Remove that wrapper before committing.
2. Decide from the trace and the thread dump:
   - If B's accept loop is stuck (for example inside `SSLSocket.close()` of the evicted connection, called synchronously from `UnadmittedSlots.hold` on the accept loop), that is a product bug: a slow close lets one silent host stall every new connection. Fix it in `SyncService.kt` by closing evicted connections off the accept loop (for example `hold` returns the evicted slots and `acceptLoop` launches their `close()` on `ioDispatcher`, or the close callback passed to `hold` launches it), and keep `UnadmittedSlots` thread-safe.
   - If B's handler for the new connection waits on something shared (Room's single in-memory connection held by another coroutine, `Dispatchers.IO` threads all blocked, the `lifecycle` mutex), fix that wait in the code.
   - If the dump shows B is only slow (all threads runnable, busy in TLS or key generation, or a GC pause), the test depends on B finishing five TLS handshakes in time, which is not what it tests. Then rewrite the test so it does not need TLS, keeping its intent ("the fifth connection from one address evicts that address's oldest"): open the five connections as plain TCP sockets (`java.net.Socket("127.0.0.1", port)`, as `idleConnectionsDoNotHoldOffPairing` does). A plain TCP connection holds a slot from `accept` on, exactly like a silent host, and Linux's accept queue is FIFO, so B takes the slots in connect order. Set `soTimeout = 10_000` on the oldest (still under the 15 s greeting timeout, so a read timeout still means B kept it), drop the `Hello` read on `newest` (B serving a new connection is covered by `idleConnectionsDoNotHoldOffPairing` and the pairing tests), read the oldest until -1 or a non-timeout `IOException` (B's close may first send a few bytes of a TLS alert, which the byte loop skips), and close all sockets in a `finally`. Update the `why:` comments, and the `why:` on `stranger()`'s `soTimeout` if `stranger()` is no longer used by this test.
3. Write the cause you found and the fix into the commit body (one or two sentences), so the next flake hunt starts from it.

### C. Commit
`tyba-gradle spotlessApply`, then commit A and B separately, e.g. `test(sync): wait for the first round's probe before ConnectionCheckTest restarts it` and `test(sync): ...` or `fix(sync): ...` for B depending on where the fix landed.

## Acceptance
```sh
sh -c 'for i in 1 2 3 4 5 6 7 8 9 10; do tyba-gradle :sharedLogic:jvmTest --tests "*ConnectionCheckTest" --rerun -q || exit 1; done'
sh -c 'for i in 1 2 3 4 5 6 7 8 9 10; do tyba-gradle :sharedLogic:jvmTest --tests "*SyncServiceTest.aFullAddressLosesItsOldestSilentConnection" --rerun -q || exit 1; done'
sh -c 'pids=; for c in $(seq "$(nproc)"); do timeout 900 sh -c "while :; do :; done" & pids="$pids $!"; done; rc=0; for i in 1 2 3 4 5; do tyba-gradle :sharedLogic:jvmTest --tests "*ConnectionCheckTest" --tests "*SyncServiceTest.aFullAddressLosesItsOldestSilentConnection" --rerun -q || { rc=1; break; }; done; kill $pids; exit $rc'
tyba-gradle :sharedLogic:jvmTest --tests '*SyncServiceTest' --tests '*ConnectionCheckTest' --rerun
tyba-gradle :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm :sharedLogic:detektMainAndroid
tyba-gradle :sharedLogic:spotlessCheck
```

## Risks
- The loaded runs heat the shared machine; `tyba-gradle` already waits while a CI job runs, keep the hogs' `timeout` so they never outlive the check.
- If B's cause is in product code, a change to `SyncService.kt` touches pairing and sync; run the whole `SyncServiceTest` class (last acceptance line) and keep `ADR 0028`'s rules (a stranger learns only the name, slots per address and overall).
- `sync.*` is not in the nightly PIT run, so nothing else measures these tests' strength; do not weaken an assertion to make the test pass.
