---
id: 003.1
title: "Handoff: replace the test-only evaluated flow with an injected candidates flow"
wave: 003
depends_on: [001.2]
---

## Goal
Issue #420. `Handoff` holds `internal val evaluated: MutableStateFlow<List<RemotePlayback>?>`, set after every take-up pass and read only by `HandoffTest` to know a pass ran before asserting that nothing happened. Production code must not carry state only a test reads. Give `Handoff` a constructor seam instead, the flow of candidates it takes up from (production passes the real one by default), let `HandoffTest` drive that flow through a rendezvous channel so "the pass for X is done" is known without any state in `Handoff`, then delete `evaluated`. `HandoffTest` keeps no real-time waits and passes repeatedly with `--rerun`.

## Scope
In: `Handoff`'s constructor and take-up loop, `HandoffTest`.
Not in: take-up behaviour (no change to what is prepared, dismissed or paused), `App.kt` (it keeps calling `Handoff(library, player.controller)`), the sync transport, `HandoffCandidatesTest` (stays as 001.2 wrote it).

## Files
- `sharedLogic/src/commonMain/kotlin/sync/Handoff.kt`
- `sharedLogic/src/commonTest/kotlin/sync/HandoffTest.kt`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #420`, except the last commit of this plan, which ends with `Closes #420`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). (This plan adds none.)
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (a wrapper that takes the lock), with targeted tasks; never the full `check`, never a whole module's tests.
- No mocks (docs/testing.md); no `delay`/`Thread.sleep`/polling in `HandoffTest`. `withTimeout(GUARD_MILLIS)` around a suspension is a guard, not a wait, and stays.

### Where things are (as they will be once 001.2, #360, is merged; verify line numbers, they shift by a few)
`sharedLogic/src/commonMain/kotlin/sync/Handoff.kt`, package `io.gitlab.marcosfariasdev.tyba.sharedlogic.sync`:
- `public class Handoff(private val library: Library, private val controller: PlayerController)`; `private val sync get() = library.deviceSync`. Only production caller: `sharedUI/src/commonMain/kotlin/App.kt` l.354 `Handoff(library, player.controller).run { e -> notices.show(...) }`.
- Private state: `prepared: Prepared?`, `published`, `storedAt`, and from 001.2 `dismissed: String?` (key of a taken-up item the user closed or replaced; `takeUp` skips it, preparing another item clears it).
- Today's l.63-67, still there after 001.2:
  ```kotlin
  /**
   * The peer playbacks the last take-up pass looked at, set once that pass is done.
   * why: a test cannot tell "nothing happened" from "not looked at yet" without it; nothing in production reads it.
   */
  internal val evaluated = MutableStateFlow<List<RemotePlayback>?>(null)
  ```
- From 001.2, a top-level `internal fun handoffCandidates(live: Flow<Map<String, RemotePlayback>>, stored: Flow<RemotePlayback?>, on: Flow<Boolean>): Flow<List<RemotePlayback>>` (live playbacks plus the stored `HandoffPref` one as paused, a live one of the same device replacing it, empty while handoff is off), and the take-up launch in `run`:
  ```kotlin
  launch {
      handoffCandidates(sync.remote, library.pref(HandoffPref), sync.selection.handoff).collect { candidates ->
          takeUp(candidates)?.let { onEvent(HandoffEvent.Prepared(it)) }
          evaluated.value = candidates
      }
  }
  ```
- `takeUp(candidates)` returns at its first line (`newest ... ?: return null`) for an empty list, before reading or writing any state (001.2 keeps it so). This plan relies on that.

`sharedLogic/src/commonTest/kotlin/sync/HandoffTest.kt` (after 001.2):
- `private class Player(name, scope, now: AtomicLong, dispatcher)`: `library = testLibrary(clock = { now.get() }, syncHost = SyncHost(deviceName = name))`, `engine = FakeEngine()`, `controller = PlayerController(library, engine, scope)`, `events`, `handed` (comics handed to `UnplayableSink`), `private val handoff = Handoff(library, controller)`, `startHandoff()` launches `handoff.run` on the single-thread `dispatcher`, `suspend fun evaluated(what: (RemotePlayback) -> Boolean) = withTimeout(GUARD_MILLIS) { handoff.evaluated.first { c -> c?.any(what) == true } }`, `address()`.
- `pairedPair()` pairs two Players over real TLS on loopback and starts both handoffs.
- Tests and whether they use `evaluated`:
  - `theIdleDeviceTakesUpThePeersItemPausedAndCatchesUpOnPlay` (no): real pairing, end to end.
  - `aStoredPlaybackFromAPeerClockSlightlyAheadIsTakenUp`, `aStoredPlaybackFromAPeerClockFarAheadIsTakenUp` (001.2) (no): `HandoffPref` set, something happens.
  - `aHandedOffComicGoesToTheOpenerNotTheEngine` (yes, `b.evaluated { it.atMillis == at + 1_000 }`), `aHandedOffComicIsHandedOnceWhenStateChangesAfterwards` (yes), `aDeviceThatPlaysKeepsItsOwnItem` (yes, `b.evaluated { it.item.itemId == "theirs" }`), `aClosedTakeUpIsNotPreparedAgain` (001.2) (yes, `b.evaluated { it.positionMillis >= 700_000 }`).

### Why this seam
A take-up pass is one iteration of `collect` over the candidates flow, and `collect` asks for the next value only after the previous iteration returned. A `Channel<List<RemotePlayback>>()` (rendezvous) read with `consumeAsFlow()` hands a value over only when the collector asks for it, so after `send(x)` and then `send(emptyList())` returns, the pass for `x` is done, and the pass for the empty list changes nothing. No state in `Handoff`, no clock or polling. An injected dispatcher would not do: the pref flow is emitted from Room's threads, so idling the dispatcher says nothing about whether the value arrived. `evaluated`-style hooks and extra `HandoffEvent`s are what the issue rules out.

### 1. Test first (red)
In `HandoffTest.kt`:
- `Player` gets an optional `feed: Channel<List<RemotePlayback>>? = null`; `private val handoff = if (feed == null) Handoff(library, controller) else Handoff(library, controller, feed.consumeAsFlow())` (does not compile yet: red).
- Replace `evaluated(...)` with:
  ```kotlin
  /** Hands [candidates] to the take-up and returns once it has looked at them: the empty list after them is taken only when that pass is done. */
  suspend fun lookAt(vararg candidates: RemotePlayback) = withTimeout(GUARD_MILLIS) {
      val f = checkNotNull(feed)
      f.send(candidates.toList())
      f.send(emptyList())
  }
  ```
- A helper `private suspend fun fed(): Player = Player("Phone", scope, now, dispatcher, Channel()).also { players += it; it.startHandoff() }` (`dispatcher = threads.dispatcher.limitedParallelism(1)`, as `pairedPair()` uses). No pairing: these tests feed candidates directly, so they need no TLS.
- `private fun from(item: PlayItem, position: Long = 0, playing: Boolean = false, at: Long = now.get()) = RemotePlayback("other", "Tablet", item.toWire(), position, playing, at)`.
- Rewrite the four tests that used `evaluated` on a fed player, same assertions:
  - `aHandedOffComicGoesToTheOpenerNotTheEngine`: `b.lookAt(from(comic, 3, at = at))`; `b.handed.await { it.firstOrNull() }`; `Prepared("Tablet")`; `b.lookAt(from(comic, 3, at = at + 1_000))`; then `handed == listOf("ch1")`, `nowPlaying == null`, one `Prepared`.
  - `aHandedOffComicIsHandedOnceWhenStateChangesAfterwards`: same with `b.engine.setVolume(0.5f)` between the two looks.
  - `aDeviceThatPlaysKeepsItsOwnItem`: `b.controller.play(episode("mine"))`; `b.lookAt(from(episode("theirs"), playing = true))`; nowPlaying stays "mine", no `Prepared`.
  - `aClosedTakeUpIsNotPreparedAgain`: `b.lookAt(from(episode("e1"), 600_000))`; await nowPlaying e1 not loading and `Prepared("Tablet")`; `b.controller.close()`; await nowPlaying null; `b.lookAt(from(episode("e1"), 700_000, at = now.get() + 5_000))`; nowPlaying null, one `Prepared`; `b.lookAt(from(episode("e2")))`; await nowPlaying e2, two `Prepared`.
- Keep `theIdleDevice...` and the two stored-playback tests on `pairedPair()` and the default candidates: they cover the real wiring (sync remote, `HandoffPref`, the handoff switch) end to end.
- Remove the now unused imports (`first` if nothing else uses it). Add `kotlinx.coroutines.channels.Channel`, `kotlinx.coroutines.flow.consumeAsFlow`.
- Commit (`test(sync): ...`, `Refs #420`).

### 2. Handoff (green)
- Constructor:
  ```kotlin
  /**
   * ... (keep the class KDoc) [candidates]: the peer playbacks to take up from, one pass per value; the peers' live and stored
   * playbacks by default ([handoffCandidates]).
   */
  public class Handoff(
      private val library: Library,
      private val controller: PlayerController,
      private val candidates: Flow<List<RemotePlayback>> = handoffCandidates(library.deviceSync.remote, library.pref(HandoffPref), library.deviceSync.selection.handoff),
  )
  ```
  (a default may call an internal function; `App.kt` stays unchanged.) If Kotlin rejects the `internal` call from a public default, make the default `null` and resolve it in `run` (`candidates ?: handoffCandidates(...)`), still with no test-only state.
- In `run`: `launch { candidates.collect { c -> takeUp(c)?.let { onEvent(HandoffEvent.Prepared(it)) } } }`.
- Delete `evaluated`, its KDoc and the `MutableStateFlow` import.
- `grep -rn "evaluated" sharedLogic sharedUI` finds nothing in Handoff or its test.
- Commit (`refactor(sync): ...`, `Closes #420`).

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*HandoffTest' --tests '*HandoffCandidatesTest' --rerun
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm
! grep -n "evaluated" sharedLogic/src/commonMain/kotlin/sync/Handoff.kt sharedLogic/src/commonTest/kotlin/sync/HandoffTest.kt
```

## Risks
- A fed `Player` never pairs; `Handoff` still calls `sync.identity()`, `sync.name()`, `sync.publish(...)`, `sync.selection.handoff.first()` and `sync.pauseRequests`, which work on an unpaired `testLibrary` (the paired tests already call them before pairing completes). `AfterTest` calls `deviceSync.stop()` on every Player; it must be harmless on one that never started. If it is not, skip it for fed players.
- The feed's device id is "other", never this device's id, so the take-up does not drop it as its own.
- If 001.2 landed with a different shape (e.g. no `handoffCandidates`), build the default from the combine in `run` as 001.2 left it, moved into the default argument, and keep the rest of this plan.
- Run the acceptance twice if the first `--rerun` passes suspiciously fast: the point is that it never flakes; a failure on a rerun means a pass is still racing `onLocal` (both run on the single-thread dispatcher the test gives `startHandoff`).
