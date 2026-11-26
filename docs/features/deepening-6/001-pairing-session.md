---
id: 001.5
title: A pairing session module owns pairing state, the one-exchange claim, answers and the stored result
wave: 001
depends_on: []
---

## Goal
In `core/src/commonMain/kotlin/sync/SyncService.kt` the pairing state is three fields (`_pairing`, `answer`, `pairingBusy`, `:209-214`) mutated from four places mixed with connection handling: `openPairing`/`closePairing`/`pair`/`answer` (`:293-346`), the admission branches of `handle()` (`:496`, `:512-523`, and the catch at `:541`), and `runPairing`/`fail` (`:604-625`). The exchange itself (`exchangePairing`, `Pairing.kt:43`) and the admission rules (`admission`, `Admission.kt`) are already pure and tested, but the state around them is only reachable through two real `SyncService` nodes over TLS (`SyncServiceTest`).

Deepen it into one **pairing session** module (`core/src/commonMain/kotlin/sync/PairingSession.kt`) that owns the UI-visible pairing state flow, the one-exchange-at-a-time claim, answer routing, and the stored result of a successful pairing. `SyncService` hands it a connected `MessageChannel` and the peer's identity; its public interface to the UI (`pairing`, `openPairing`, `closePairing`, `pairTo`, `pair`, `answer`, `pairLink`) is unchanged.

## Scope
In scope:
- New `PairingSession.kt`: `PairingSession`, `PairingPeer`; `ANSWER_TIMEOUT_MILLIS` moves here (as the default of a constructor parameter).
- `SyncService.kt`: `_pairing`, `answer`, `pairingBusy`, `runPairing`, `fail` go; `pairing`, `openPairing`, `closePairing`, `pair`, `answer` and the pairing branches of `handle()` call the session.
- New `core/src/commonTest/kotlin/sync/PairingSessionTest.kt` over the in-memory `Pipe` (`core/src/commonTest/kotlin/sync/Pipe.kt`).

Behaviour to preserve (read from the current code; every item stays true):
1. `openPairing()` starts the service and shows `PairingState.Open`. `closePairing()` answers a shown code with "no" and clears the state (null).
2. This device answers a pairing request only while it shows Open and no exchange runs (`pairingOpen`, `:496`); that flag goes into its Hello and into `admission(...)`.
3. One exchange at a time, dialed or answered: `pair(...)` claims the slot first and returns doing nothing while it is taken; with no parseable address it releases the slot and fails with UNREACHABLE; else it shows `Connecting(first address)`, dials each address in turn (skipping one that leads to another device when a scanned link expects one), runs the exchange on the first that answers, fails with UNREACHABLE when none does, and always releases the slot at the end.
4. An answered request (`Admission.Pair(claim = true)`) takes the slot or, when it is taken, replies `Bye(BYE_PAIRING_CLOSED)` and ends; the slot is released after its exchange. A dialed one (`claim = false`) runs under the slot `pair` holds.
5. During the exchange the code shows as `Compare(code, peerId, peerName)`; `answer(peerId, accepted)` reaches only the exchange of that peer (an answer for another peer is ignored); no answer within 120 s (`ANSWER_TIMEOUT_MILLIS`) is a timeout; after this side said yes it shows `Waiting(peerName)`.
6. The exchange's failure shows as `Failed(reason)`. Success stores: this device's own `SyncDevice` row if it has none (its name, certificate text, now), the peer's `SyncDevice` row (name, Base64 of its certificate, now), the peer's `SyncPeer` row (kept if present; when this device dialed, `lastAddress` = the address dialed), sets `SyncOnPref` true, then shows `Paired(peerName)`.
7. A version mismatch on a pairing connection shows `Failed(VERSION)`; a peer not open for pairing shows `Failed(CLOSED)`; an unexpected exception on a dialed pairing connection shows `Failed(PROTOCOL)`.
8. `closePairing()` during Compare makes this side answer "no": the exchange ends with DECLINED and that failure is shown after the state was cleared (as today; the dialog is gone by then).
9. The socket's read timeout for pairing (`PAIRING_TIMEOUT_MILLIS`, 180 s) is set on the connection before the exchange (a socket concern, stays in `SyncService`).

Behaviour changes (list them in the commit body):
1. The 180 s socket read timeout is set before the slot is claimed on an answered request, so the `Bye(BYE_PAIRING_CLOSED)` reply is sent with it set (before: sent with the greeting timeout). Sending does not read; no visible difference.
No other change is intended.

Not in scope (siblings own these in wave 001; do not edit them): `ConnectionCheck.kt` (001.4); `Pairing.kt` and `Admission.kt` (only call `exchangePairing`, `admission`, `greets`); `SyncSession.kt`, `Wire.kt`, `AdmittedPeers.kt`, `PeerRecords.kt`; the connection logic of `SyncService.kt` (`connect`, `register`, `relay`, the admit path, `dialLoop`, `acceptLoop`); `ui/`; `GLOSSARY.md`; `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/sync/PairingSession.kt`
- `core/src/commonMain/kotlin/sync/SyncService.kt`
- `core/src/commonTest/kotlin/sync/PairingSessionTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #202` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read `SyncService.kt:100-130,160-346,486-545,600-626`, `Pairing.kt`, `Admission.kt`, `Pipe.kt`, `PairingTest.kt` and the pairing tests of `SyncServiceTest.kt` (`pair(...)` helper at `:50-60`, `:208-226`, `:260-283`, `:318-330`).

2. `PairingSession.kt` (package `io.gitlab.marcosfariasdev.tyba.core.sync`), all `internal`:
   ```kotlin
   private const val ANSWER_TIMEOUT_MILLIS = 120_000L

   /** The other device of a pairing exchange, as its connection names it. */
   internal data class PairingPeer(val id: String, val name: String, val certificate: X509Certificate)

   /**
    * Pairing as the pairing screen sees it (ADR 0030): whether this device is open for it, the one exchange that may run, the code shown and the
    * user's answer, and what a successful pairing stores. [SyncService] hands it connections; it never dials or reads a socket.
    */
   internal class PairingSession(
       private val library: Library,
       /** This device's name for its own row. */
       private val name: suspend () -> String,
       private val answerTimeoutMillis: Long = ANSWER_TIMEOUT_MILLIS,
   ) {
       val state: StateFlow<PairingState?>
       fun open()
       fun close()
       /** A peer may pair with this device now: it shows Open and no exchange runs. */
       val acceptsRequest: Boolean
       /** Takes the one exchange slot; false when it is taken. */
       fun claim(): Boolean
       fun release()
       fun connecting(address: String)
       fun fail(reason: PairingFailure)
       /** The user's answer for [peerId]'s code; ignored when another peer's code is shown. */
       fun answer(peerId: String, accepted: Boolean)
       /** Answers a peer's request on [channel]: takes the slot, else replies Bye(BYE_PAIRING_CLOSED); then [exchange]; frees the slot. */
       suspend fun answerRequest(channel: MessageChannel, me: DeviceIdentity, peer: PairingPeer)
       /** Runs the exchange on [channel] under a slot already taken; [address]: the one dialed, when this device dialed. Shows and stores the outcome. */
       suspend fun exchange(channel: MessageChannel, me: DeviceIdentity, peer: PairingPeer, dialed: Boolean, address: String?)
   }
   ```
   Move into `exchange` the body of `runPairing` (`:606-622`) without the `soTimeout` line: `exchangePairing(channel, dialed, me.certificate, peer.certificate, ask = { … withTimeoutOrNull(answerTimeoutMillis) { asked.await() } }, onAccepted = { state = Waiting(peer.name) })`, then the stores of behaviour item 6 (the `dao` is `library.db.sync()`; `name()` for this device's row; `library.clock()`; `library.set(SyncOnPref, true)`). `answerRequest`: `if (!claim()) channel.send(Message.Bye(BYE_PAIRING_CLOSED)) else try { exchange(channel, me, peer, dialed = false, address = null) } finally { release() }`. `close()`: complete the pending answer with false, then state null. `acceptsRequest` = `state.value == PairingState.Open && !busy.get()`. Use an `AtomicBoolean` for the slot and a `@Volatile` field for the pending answer (connections run on `Dispatchers.IO` threads). Commit.

3. `SyncService.kt`:
   - `private val pairingSession = PairingSession(library, ::name)`; `public val pairing: StateFlow<PairingState?> = pairingSession.state`.
   - `openPairing()`: `start(); pairingSession.open()`. `closePairing()`: `pairingSession.close()`. `answer(peerId, accepted)`: `pairingSession.answer(peerId, accepted)`.
   - `pair(...)`: `start(); if (!pairingSession.claim()) return`; empty targets -> `pairingSession.release(); pairingSession.fail(PairingFailure.UNREACHABLE); return`; `pairingSession.connecting(targets.first().first)`; the launch loop as today with `pairingSession.fail(UNREACHABLE)` and `finally { pairingSession.release() }`.
   - `handle()`: `val pairingOpen = pairingSession.acceptsRequest`; Mismatch -> `if (a.pairingFailed) pairingSession.fail(PairingFailure.VERSION)`; PairingClosedThere -> `pairingSession.fail(PairingFailure.CLOSED)`; `is Admission.Pair` ->
     ```kotlin
     c.socket.soTimeout = PAIRING_TIMEOUT_MILLIS
     val peer = PairingPeer(c.peerId, c.peerName, c.peerCert)
     if (a.claim) pairingSession.answerRequest(c.channel, me, peer) else pairingSession.exchange(c.channel, me, peer, dialed = c.dialed, address = address)
     return
     ```
     the catch: `if (pairing) pairingSession.fail(PairingFailure.PROTOCOL)`.
   - Delete `_pairing`, `answer` (the field), `pairingBusy`, `runPairing`, `fail`, `ANSWER_TIMEOUT_MILLIS`, and the imports nothing uses (`CompletableDeferred`, `AtomicBoolean`, `withTimeoutOrNull` if unused elsewhere in the file: `awaitCaughtUp` uses `withTimeoutOrNull`, keep it then).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*SyncServiceTest*' --tests '*PairingTest*' --tests '*AdmissionTest*'`; every existing test passes unchanged. Commit.

4. `PairingSessionTest.kt` (package `io.gitlab.marcosfariasdev.tyba.core.sync`). Two sides: `val la = testLibrary(); val lb = testLibrary()`, identities `a = DeviceIdentity.generate()`, `b = DeviceIdentity.generate()`, sessions `sa = PairingSession(la, { "A" })`, `sb = PairingSession(lb, { "B" }, answerTimeoutMillis = …)`; peers `PairingPeer(b.id, "B", b.certificate)` for A and `PairingPeer(a.id, "A", a.certificate)` for B (check `DeviceIdentity`'s members in `Identity.kt`). The dialer side runs `sa.claim(); sa.exchange(pipe.a, a, peerB, dialed = true, address = "10.0.0.2:4100")`, the listener `sb.open(); sb.answerRequest(pipe.b, b, peerA)`, each in `async` under `runBlocking`; wait for states with `withTimeout(5_000) { sx.state.first { it is PairingState.Compare } }`. Cases:
   - `bothAcceptingPairsAndStoresEachOther`: both show `Compare` with the same code and the other's id; `sa.answer(b.id, true)`, `sb.answer(a.id, true)`: both end `Paired`; `la.db.sync().device(b.id)` and `lb.db.sync().device(a.id)` exist, each side has its own row too; A's `SyncPeer` for B has `lastAddress == "10.0.0.2:4100"`, B's for A has none; `la.prefValue(SyncOnPref)` and `lb.prefValue(SyncOnPref)` are true.
   - `saidYesShowsWaitingUntilThePeerAnswers`: A answers yes first: A shows `Waiting("B")` until B answers.
   - `noAnswerInTimeIsATimeout`: `answerTimeoutMillis = 200` on B, nobody answers B, A answers yes: B ends `Failed(TIMEOUT)`, A `Failed(DECLINED)`; nothing stored on either side.
   - `aBrokenCommitmentIsAMismatch`: `pipe.relayFromA = { m -> if (m is Message.Reveal) listOf(Message.Reveal(Base64.encode(newNonce()))) else listOf(m) }`: B ends `Failed(MISMATCH)`.
   - `aSecondRequestWhileBusyIsRefused`: `sb.open(); assertTrue(sb.claim())` (an exchange runs); `sb.acceptsRequest` is false; `sb.answerRequest(pipe.b, b, peerA)` returns at once and `pipe.fromB` holds exactly `Message.Bye(BYE_PAIRING_CLOSED)`; the state is still `Open`; after `release()`, `acceptsRequest` is true.
   - `onlyOpenAcceptsRequests`: a new session: `acceptsRequest` false; `open()` -> true; `close()` -> false and state null.
   - `anAnswerForAnotherPeerIsIgnored`: during B's Compare, `sb.answer("someone-else", true)` changes nothing (still Compare); then the right answer proceeds.
   - `closingDuringTheCompareDeclines`: during B's Compare, `sb.close()`: B's exchange answers no, B ends `Failed(DECLINED)` (the state shows the failure after the clear, behaviour item 8), A ends `Failed(DECLINED)`.
   - `theClosedThereFailureShows`: `sa.fail(PairingFailure.CLOSED)` -> `Failed(CLOSED)` (the wiring of `Admission.PairingClosedThere` is covered by `SyncServiceTest.pairingNeedsTheOtherSideOpen`).
   Close both libraries' scopes at the end if the tests in this package do (`SyncServiceTest` stops its nodes; `testLibrary()` here needs nothing but the end of `runBlocking`). Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*PairingSessionTest*'`; commit.

5. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*PairingSessionTest*' --tests '*PairingTest*' --tests '*AdmissionTest*' --tests '*SyncServiceTest*' --tests '*ReachableTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*DevicesCheckTest*' --tests '*DevicePageTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -nE '_pairing|pairingBusy|fun runPairing|private var answer' core/src/commonMain/kotlin/sync/SyncService.kt
grep -q 'internal class PairingSession(' core/src/commonMain/kotlin/sync/PairingSession.kt
```

## Risks
- `exchangePairing` blocks on `channel.receive()`; over `Pipe` a test that never answers would hang. Every test that waits on a peer has the 5 s `withTimeout` or a short `answerTimeoutMillis`.
- `SyncServiceTest` runs real TLS sockets and takes tens of seconds; it stays the end-to-end check of the wiring (Bye on busy, CLOSED when the other side is shut, scanned links, a third device joining).
- The UI reads `sync.pairing` as a `StateFlow<PairingState?>`; keep that exact public type.
