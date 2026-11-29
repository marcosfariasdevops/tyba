---
id: 001.2
title: "Handoff: no stale or dismissed take-ups, no pause on reconnect, peer clocks ahead"
wave: 001
depends_on: []
---

## Goal
Issue #360. Four handoff bugs (ADR 0028 "Handoff": a device with nothing playing takes up what a peer played in the last 6 hours, paused):
1. A received playback is re-stamped with the receiver's clock on every arrival, so a desktop paused last week is offered on every phone connect. The sender must send the playback's own age, and the receiver dates it with that age on its own clock.
2. Closing the item that was taken up clears `prepared`; the peer's next `Now` (every 5 s while it plays) prepares it again. Remember the dismissed key.
3. On disconnect a peer's live playback is marked `playing = false`, so the first `Now(playing)` after any reconnect counts as "the peer started playing" and bumps `pauseRequests` on both playing devices. Compare with what the peer told before the disconnect.
4. The take-up drops a playback dated more than 5 minutes ahead of this clock. A stored playback (`HandoffPref`, on the writer's clock) from a peer whose clock is ahead must still be taken up.

## Scope
In: the `Now` frame (one optional field), `SyncSession` (send the age, date the received playback), `PeerRecords` (no re-stamp, remember what each peer told across a disconnect), `Handoff` (dismissed key, clock-ahead window, live beats stored), tests.
Not in: `SYNC_PROTOCOL` (stays 4, see "Wire compatibility"), persisting the dismissed key across app restarts, the UI, ADRs (ADR 0028 only says "in the last 6 hours", which stays true). Not in, because sibling plans of wave 001 own them: `sync/SyncStore.kt`, `sync/SyncSchema.kt`, `HistoryRetention.kt`, `Startup.kt`, ADR 0028/0031 (plan for #361), `sync/Reach.kt` and the pairing UI (plan for #421). This plan touches none of them.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/Wire.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncSession.kt`
- `sharedLogic/src/commonMain/kotlin/sync/PeerRecords.kt`
- `sharedLogic/src/commonMain/kotlin/sync/AdmittedPeers.kt`
- `sharedLogic/src/commonMain/kotlin/sync/Handoff.kt`
- `sharedLogic/src/commonTest/kotlin/sync/WireTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncSessionTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/PeerRecordsTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/AdmittedPeersTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/HandoffTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/HandoffCandidatesTest.kt` (new)

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #360`, except the last commit of this plan, which ends with `Closes #360`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). (This plan adds none.)
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (a wrapper that takes the lock), with targeted tasks; never the full `check`, never a whole module's tests.
- No mocks (docs/testing.md): fakes from `:testing` (`FakeEngine`, `testLibrary`, `TestThreads`), the in-memory `Pipe` in `sharedLogic/src/commonTest/kotlin/sync/Pipe.kt`, Turbine for flows.

### Where things are today (verified on `feat/423-fix-batch`, base `957ab20d`)
All under `sharedLogic/src/commonMain/kotlin/sync/`, package `io.gitlab.marcosfariasdev.tyba.sharedlogic.sync`. The line numbers in the issue are from an older tree; the current ones are below.

`Wire.kt`
- l.16 `public const val SYNC_PROTOCOL: Int = 4`.
- l.63-65 `@Serializable @SerialName("now") public data class Now(val state: RemotePlayback?) : Message`.
- l.138-147 `public data class RemotePlayback(val deviceId: String, val deviceName: String, val item: WireItem, val positionMillis: Long, val playing: Boolean, val atMillis: Long)`, KDoc "[atMillis]: when [positionMillis] was read, on the sender's clock".
- l.149 `wireJson = Json { ignoreUnknownKeys = true; classDiscriminator = "type"; encodeDefaults = true }`.

`SyncSession.kt`
- l.82 in `greet`: `if (theirs.protocol == mine.protocol && theirs.dbVersion == mine.dbVersion) return Greeting.Ready(theirs)`, otherwise Bye(BYE_VERSION) + `Greeting.Mismatch` (UPDATE_THIS / UPDATE_PEER). So any protocol bump stops sync with every peer not yet updated.
- `internal class SyncSession(private val store: SyncStore, private val peers: SyncDao, private val clock: () -> Long, private val playback: Flow<RemotePlayback?>, ...)`.
- l.162 (sending): `val live = launch { if (selection.handoff) playback.collect { channel.send(Message.Now(it)) } else channel.send(Message.Now(null)) }`.
- l.237 (receiving, in `pull`): `is Message.Now -> if (selection.handoff) onRemote(m.state)`; `onRemote: (RemotePlayback?) -> Unit`.

`AdmittedPeers.kt`
- l.61 `private val local = MutableStateFlow<RemotePlayback?>(null)` (what this device plays, `publish(p)` sets it, it is the `playback` flow of the session), l.62 `private val paused = MutableStateFlow(0L)`, l.65 `val pauseRequests`.
- l.93 `onRemote = { heard(peerId, it) }`.
- l.148-152:
  ```kotlin
  // why: [RemotePlayback.atMillis] is read on the sender's clock; on arrival it becomes this device's, so a position can be carried forward here
  private fun heard(peer: String, received: RemotePlayback?) {
      val before = records.heard(peer, received)
      if (received != null && received.playing && before?.playing != true && local.value?.playing == true) paused.update { it + 1 }
  }
  ```

`PeerRecords.kt` (`internal class PeerRecords(private val library: Library, private val store: SyncStore, ioDispatcher: ...)`)
- l.80-81 `_remote: MutableStateFlow<Map<String, RemotePlayback>>`, `val remote` (read by `SyncService.remote`, l.257 of SyncService.kt, which Handoff reads).
- l.160-166 (bug 1, the issue's "PeerRecords.kt:152"):
  ```kotlin
  /** [peer] told what it plays (null: nothing); returns what it told before. */
  fun heard(peer: String, received: RemotePlayback?): RemotePlayback? {
      val before = _remote.value[peer]
      val state = received?.copy(atMillis = library.clock())
      _remote.update { if (state == null) it - peer else it + (peer to state) }
      return before
  }
  ```
- l.179-191 `suspend fun disconnected(peer: String, current: Boolean)`; l.188 (bug 3, the issue's ":177"): `_remote.update { m -> m[peer]?.let { m + (peer to it.copy(playing = false)) } ?: m }`. Called from SyncService.kt l.756.
- l.209-221 `suspend fun forget(peer: String)` clears `_status`, `_remote`, `_offers`, `_tunnels`, `counts`, `sent`.

`Handoff.kt` (`public class Handoff(private val library: Library, private val controller: PlayerController)`, used once in production: `sharedUI/src/commonMain/kotlin/App.kt` l.354 `Handoff(library, player.controller).run { e -> ... }`)
- l.42 `HANDOFF_WINDOW_MILLIS = 6 h`; l.44-45 `// why: atMillis is the sender's clock, ...` `private const val CLOCK_SKEW_MILLIS = 5 * 60 * 1000L`.
- l.59 `private var prepared: Prepared? = null`; l.69 `private data class Prepared(val key: String, val from: RemotePlayback, val handedOver: Boolean)`.
- l.63-67 `internal val evaluated = MutableStateFlow<List<RemotePlayback>?>(null)` (test-only; removed later by plan 003.1 for #420, leave it here and keep setting it).
- l.81-89, the take-up loop:
  ```kotlin
  launch {
      // why: a stored playback was read on another clock and may be hours old, so it never counts as still playing
      combine(sync.remote, library.pref(HandoffPref), sync.selection.handoff) { live, stored, handoff ->
          if (handoff) live.values + listOfNotNull(stored?.copy(playing = false)) else emptyList()
      }.collect { candidates ->
          takeUp(candidates)?.let { onEvent(HandoffEvent.Prepared(it)) }
          evaluated.value = candidates
      }
  }
  ```
- l.92-115 `onLocal(np, position, playing, started)`; l.93-95 (bug 2):
  ```kotlin
  val p = prepared
  // why: a comic goes to the reader and never becomes nowPlaying, so an empty player does not mean the user left it
  if (p != null && np?.item?.key() != p.key && !(p.handedOver && np == null)) prepared = null
  ```
  l.96-100: when the prepared item plays here, `prepared = null` and it seeks to `expected(p.from)` (catch-up).
- l.122-141 `takeUp(candidates)`; l.126 (bug 4, the issue's ":118"):
  `val newest = candidates.filter { it.deviceId != me && now - it.atMillis in -CLOCK_SKEW_MILLIS..HANDOFF_WINDOW_MILLIS }.maxByOrNull { it.atMillis } ?: return null`;
  then `idle` check (nothing plays, or only the prepared item, paused), `key = newest.item.toPlayItem().key()`, `if (p?.key == key) { prepared = p.copy(from = newest); return null }`, then `prepared = Prepared(key, newest, Opening.of(...) != Opening.Play)`, `controller.prepare(...)`, return the device name.
- l.144-147 `expected(p)`: `positionMillis + if (p.playing) (library.clock() - p.atMillis).coerceAtLeast(0) else 0`, capped at the duration.
- `PlayerController.close()` (`sharedLogic/src/commonMain/kotlin/player/Controller.kt` l.616): `engine.stop()` then `_nowPlaying.value = null`. That is "the user closed the player".

### Root causes (from the code above)
1. `PeerRecords.heard` replaces `atMillis` with `library.clock()` on every arrival. `AdmittedPeers.local` is a StateFlow, so a new session sends the current value on connect: a playback paused (published) a week ago arrives with "now" as its date and passes the 6 h window.
2. `onLocal` clears `prepared` when the player shows something else (or nothing); `takeUp` then sees an idle player and the same peer item and prepares it again on the next candidates emission.
3. `disconnected` keeps the entry with `playing = false` (right for the UI and for `HandoffEvent.PlayingElsewhere`), but `heard` returns that entry as `before`, so `AdmittedPeers.heard` sees false -> true.
4. Live playbacks are already dated on this clock (root cause 1 makes them so; after the fix they are dated from their age), so only the stored `HandoffPref` copy carries a foreign clock, and the `-CLOCK_SKEW_MILLIS` lower bound drops it when that clock is more than 5 min ahead. Once a future date is accepted, a stored copy could also outrank the same device's live playback in `maxByOrNull { it.atMillis }`; the live one is more precise (it plays, its position is carried forward), so it must win.

### Wire compatibility (decided: no protocol bump)
- Add one optional field: `Now(val state: RemotePlayback?, val ageMillis: Long? = null)`. `RemotePlayback` stays unchanged (it is also the `HandoffPref` format).
- A newer receiver of an older sender's `Now` (no `ageMillis`, decodes to null) dates the playback "now", exactly today's behaviour.
- An older receiver of a newer `Now` ignores `ageMillis` (`ignoreUnknownKeys = true`) and re-stamps as it does today.
- Do not change `SYNC_PROTOCOL`: `greet` requires equal protocols, so a bump would stop sync with every peer that is not updated yet, for a field both sides can ignore.

### 1. Tests first (red)
Write these, run them, see them fail (or not compile), commit (`test(sync): ...`, `Refs #360`).

`WireTest.kt`:
- `aNowFromAnOlderVersionHasNoAge`: `wireJson.decodeFromString(Message.serializer(), """{"type":"now","state":null}""") as Message.Now` has `ageMillis == null`.
- `aNowRoundTripsItsAge`: `Message.Now(null, ageMillis = 42)` encodes and decodes equal.

`SyncSessionTest.kt` (harness: `Side(id, peer, ..., now: AtomicLong = AtomicLong(System.currentTimeMillis()))`, `pair(a, b)`, `connect(a, b, pipe)`, `b.remote: Channel<RemotePlayback?>`, `pipe.fromA`, `pipe.relayFromA`):
- Change `changesAndPlaybackKeepFlowWhileConnected` to build both sides on one clock, `val clock = AtomicLong(System.currentTimeMillis())`, `pair(Side("a", peer = "b", now = clock), Side("b", peer = "a", now = clock))`, so the received playback still equals the sent one exactly (the age round trip is exact on a frozen shared clock).
- `aPlaybackArrivesDatedByItsAgeOnTheReceiversClock`: `bClock = AtomicLong(real)`, `aClock = AtomicLong(real + 3_600_000)` (A's clock an hour ahead). `a.playback.value = RemotePlayback("a", "A", item, 60_000, playing = false, atMillis = aClock.get() - WEEK)` with `WEEK = 7 * 24 * 3_600_000L`. Connect, receive the first non-null value from `b.remote`: its `atMillis == bClock.get() - WEEK`; the `Message.Now` in `pipe.fromA` with a non-null state has `ageMillis == WEEK`.
- `aNowWithoutAgeIsDatedOnArrival`: `pipe.relayFromA = { m -> listOf(if (m is Message.Now) m.copy(ageMillis = null) else m) }`, same setup as above: the received `atMillis == bClock.get()` (an older peer: today's behaviour).

`PeerRecordsTest.kt` (harness: `now` var clock, `records`, `member()`):
- `aPlaybackIsKeptAsItArrived`: `records.heard("p", playback(atMillis = 123))`; `records.remote.value["p"]?.atMillis == 123L` (no re-stamp; the session dates it).
- `aReconnectComparesWithWhatThePeerToldBeforeIt`: `member()`, `connected(...)`, `heard("p", playing)` returns null; `disconnected("p", current = true)`: `records.remote.value["p"]?.playing == false`; `connected(...)` again; `heard("p", playing)` returns a playback with `playing == true`.
- Extend `forgettingAPeerClearsEverythingStoredAndLive`: after `forget("p")`, `records.heard("p", playing)` returns null.

`AdmittedPeersTest.kt` (harness: `peers(id)`, `Pipe`, `soon { }`, `threads.dispatcher`, the existing `playbackCrossesAndPausesTheDeviceThatPlays` shows the setup):
- `aReconnectWhileBothPlayPausesNeither`: set up `a`, `b` as in `playbackCrossesAndPausesTheDeviceThatPlays`; both publish playing (positions 1_000 / 2_000); connect; barrier: each publishes a new position (1_500 / 2_500) and `soon` waits until the other side's `records.remote` shows it (a later `Now` is handled after the earlier one's pause check, so the counters are settled). Record `pa = a.admitted.pauseRequests.value`, `pb = b...`. `pipe.cut()`, cancel the two sync jobs, call `a.records.disconnected("b", current = true)` and `b.records.disconnected("a", current = true)` (SyncService does that in production); assert both remotes show `playing == false`. New `Pipe`, launch both `sync` again; barrier again with positions 3_000 / 4_000; assert `pauseRequests` unchanged on both (fails today: both bump).
- `aWeekOldPausedPlaybackIsDatedAWeekBack`: `b.admitted.publish(RemotePlayback("b", "B", item, 1_000, playing = false, atMillis = System.currentTimeMillis() - WEEK))`, connect, `soon { a.records.remote.value["b"] }`: `System.currentTimeMillis() - it.atMillis >= WEEK` and `< WEEK + 10_000` (real clocks: transit only adds).

`HandoffCandidatesTest.kt` (new, `commonTest/kotlin/sync`, Turbine inside `runTest`, against the new `handoffCandidates` below, fed by `MutableStateFlow`s):
- `aStoredPlaybackCountsAsPaused`: live empty, stored playing=true from "tablet" -> one candidate, `playing == false`.
- `aLiveEntryOfTheSameDeviceReplacesItsStoredOne`: live `mapOf("tablet" to live)`, stored from "tablet" -> exactly `listOf(live)`; a stored one from "phone" stays next to it.
- `handoffOffGivesNothing`: `on = false` -> `emptyList()`; turning it on emits the candidates.

`HandoffTest.kt` (harness: `Player`, `pairedPair()`, shared `now: AtomicLong`, `await`, `b.evaluated { }`):
- `aClosedTakeUpIsNotPreparedAgain`: `a.controller.play(episode("e1"))`, `a.engine.seekTo(600_000)`; b takes it up (await `b.controller.nowPlaying` e1 not loading, `Prepared("Desktop")`). `b.controller.close()`, await `b.controller.nowPlaying` null. `a.engine.seekTo(700_000)` (a publishes a position step), `b.evaluated { it.positionMillis >= 700_000 }`; assert `b.controller.nowPlaying.value == null` and exactly one `Prepared` in `b.events`. Then `a.controller.play(episode("e2"))`: b takes up e2 (await nowPlaying e2) and has two `Prepared`: the dismissed key blocks only that item.
- `aStoredPlaybackFromAPeerClockFarAheadIsTakenUp`: as `aStoredPlaybackFromAPeerClockSlightlyAheadIsTakenUp` with `atMillis = now.get() + 10 * 60_000` -> b prepares "stored" and gets `Prepared("Tablet")` (fails today).
- Make `Player.startHandoff()` run the handoff on one thread, as `Handoff`'s KDoc asks ("run it on the player's thread"): give `Player` a `dispatcher: CoroutineDispatcher` parameter, pass `threads.dispatcher.limitedParallelism(1)` from `pairedPair()`, and `scope.launch(dispatcher) { handoff.run { ... } }` (precedent: `SeriesSectionsTest` l.42). Otherwise `onLocal` and `takeUp` race on `prepared`/`dismissed` across the 8 pool threads.

### 2. Age on the wire (green for Wire, SyncSession, PeerRecords "kept as it arrived")
- `Wire.kt`: `public data class Now(val state: RemotePlayback?, val ageMillis: Long? = null) : Message` with KDoc: "[ageMillis]: how long before sending [RemotePlayback.atMillis] was, on the sender's clock; the receiver dates the playback that long before its own now. Null from a version before it was sent: the receiver dates it on arrival." Update the `RemotePlayback` KDoc: "[atMillis]: when [positionMillis] was read, on the clock of the device that holds it (the sender's when sent, the receiver's once received, see [Message.Now])".
- `SyncSession.kt` l.162: `playback.collect { channel.send(Message.Now(it, it?.let { p -> (clock() - p.atMillis).coerceAtLeast(0) })) }`.
- `SyncSession.kt` l.237: `is Message.Now -> if (selection.handoff) onRemote(m.state?.let { s -> s.copy(atMillis = clock() - (m.ageMillis ?: 0L).coerceAtLeast(0)) })` with `// why: the sender's clock may differ; its age, not its date, says how old the playback is`. Update the KDoc of `run`: "[onRemote]: the peer told what it plays, dated on this clock".
- `PeerRecords.heard`: drop the re-stamp, store `received` as given.
- `AdmittedPeers.kt` l.148: replace the comment with `// why: a playing peer that reconnects did not start playing; [PeerRecords.heard] answers with what it told before the disconnect` (it now explains step 3; the dating moved to SyncSession).

### 3. Reconnect (green for PeerRecords/AdmittedPeers reconnect tests)
In `PeerRecords`:
```kotlin
/** What each peer last told it plays, as told: a disconnect does not change it, so a reconnect is not taken for a start. */
private val told = MutableStateFlow<Map<String, RemotePlayback>>(emptyMap())

/** [peer] told what it plays (null: nothing); returns what it told before, also across a disconnect. */
fun heard(peer: String, received: RemotePlayback?): RemotePlayback? {
    _remote.update { if (received == null) it - peer else it + (peer to received) }
    return told.getAndUpdate { if (received == null) it - peer else it + (peer to received) }[peer]
}
```
(`kotlinx.coroutines.flow.getAndUpdate`). `disconnected` keeps setting `_remote` to `playing = false` and leaves `told` alone. `forget` also does `told.update { it - peer }`. `AdmittedPeers.heard` logic is unchanged.

### 4. Handoff (green for HandoffCandidatesTest, HandoffTest)
- Pull the candidates combine out into a top-level function in `Handoff.kt`:
  ```kotlin
  /**
   * What the take-up looks at (ADR 0028): the peers' live playbacks and the stored last one, while [on]. The stored one was read on
   * another clock and may be hours old, so it never counts as still playing, and a live playback of the same device replaces it.
   */
  internal fun handoffCandidates(live: Flow<Map<String, RemotePlayback>>, stored: Flow<RemotePlayback?>, on: Flow<Boolean>): Flow<List<RemotePlayback>> =
      combine(live, stored, on) { l, s, handoff ->
          if (!handoff) emptyList() else l.values + listOfNotNull(s?.takeIf { p -> l.values.none { it.deviceId == p.deviceId } }?.copy(playing = false))
      }
  ```
  and use it in `run`: `handoffCandidates(sync.remote, library.pref(HandoffPref), sync.selection.handoff).collect { candidates -> ... evaluated.value = candidates }` (keep `evaluated` as is; #420 removes it).
- Bug 4 in `takeUp`: delete `CLOCK_SKEW_MILLIS` and its comment;
  ```kotlin
  // why: a stored playback is dated on its writer's clock, which may be ahead of this one; a date ahead counts as now
  val newest = candidates.filter { it.deviceId != me && now - it.atMillis <= HANDOFF_WINDOW_MILLIS }.maxByOrNull { minOf(it.atMillis, now) } ?: return null
  ```
- Bug 2: add `/** The key of the last taken-up item the user closed or replaced before playing it: it is not taken up again until a peer plays something else. */ private var dismissed: String? = null`. In `onLocal` l.95, when that condition clears `prepared`, also set `dismissed = p.key` (block form, `// why: the peer's next Now must not bring back what the user closed`). In `takeUp`, after the `if (p?.key == key) { ... }` block: `if (key == dismissed) return null`, then `dismissed = null` before `prepared = Prepared(...)`. Do not set `dismissed` on the play branch (l.96-100).
- Keep `takeUp(emptyList())` free of side effects (it returns at the `newest` line); plan 003.1 relies on it.
- Commit (`fix(sync): ...`), last commit `Closes #360`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*WireTest' --tests '*SyncSessionTest' --tests '*PeerRecordsTest' --tests '*AdmittedPeersTest' --tests '*HandoffCandidatesTest' --tests '*HandoffTest' --tests '*SyncServiceTest'
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm
```

## Risks
- `SyncSessionTest` sides each read `System.currentTimeMillis()` at construction, so their clocks differ by a few ms; any test that compares a received `atMillis` exactly must share one `AtomicLong` (step 1). `SyncServiceTest` and `AdmittedPeersTest` only compare positions and pause counts, and run on real clocks; they must keep passing.
- The dismissed key lives in memory: after an app restart the same item can be offered once more if it is still inside the 6 h window. Accepted (the issue asks to remember it, not to persist it).
- A take-up and an `onLocal` pass may interleave around `controller.prepare` (`prelude` sets `nowPlaying` inside a launched job); an engine-state emission while `nowPlaying` is still null clears `prepared` and now also sets `dismissed`. That item is loading anyway, so the visible effect is the same as today (no catch-up seek on play); the single-thread dispatcher in the test keeps `HandoffTest` deterministic.
- A stored playback from a peer whose clock is far ahead stays "fresh" up to its date plus 6 h. `SyncStore` already holds back changes dated more than a day ahead (`clockAheadSeq`), so the worst case is about 30 h.
- `detekt` may flag `takeUp`'s complexity after the dismissed check; split the "idle" test into a small private function rather than suppress.
- Manual check (Flatpak + phone): pause on the desktop, wait past 6 h (or set the desktop clock), reconnect the phone: no "Taken up from Desktop" notice; close a taken-up item: it does not come back while the desktop keeps playing; toggle Wi-Fi on one of two devices that both play: neither pauses.
