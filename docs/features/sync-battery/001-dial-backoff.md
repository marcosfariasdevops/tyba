---
id: 001.1
title: Dial backoff per member
wave: 001
depends_on: []
---

## Goal
Refs #226. Stop dialing an unreachable group member every 15 s. Each member's wait doubles after each failed dial, from 15 s up to 15 min. It resets on a network change, on a new mDNS find of that member, on a member-list change, and on Sync now / catch-up.

## Scope
In scope: a pure `DialBackoff` class tested with a fake clock; using it in `SyncService.dialLoop` / `dialPeer` / `handle`; a public `SyncService.networkChanged()` that platforms call (002.1 wires Android to it).
Not in scope: network policy (002.1), idle pings (001.2), anything on Android.

## Files
- `core/src/commonMain/kotlin/sync/DialBackoff.kt` (new)
- `core/src/commonMain/kotlin/sync/SyncService.kt`
- `core/src/commonTest/kotlin/sync/DialBackoffTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/sync-battery/grill.md`, `docs/adr/0028-device-sync.md`, and in `SyncService.kt`: `dialLoop`, `dialPeer`, `connect`, `handle`, `syncNow`, `catchUp`, `remove`. `:core` uses explicit API mode (`public` on every public declaration). Comments: only `// why:` comments plus KDoc on public or internal API. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step; commit messages say `Refs #226`.

1. `DialBackoff.kt`, package `io.gitlab.marcosfariasdev.tyba.core.sync`:
   ```kotlin
   internal const val DIAL_BASE_MILLIS = 15_000L
   internal const val DIAL_MAX_MILLIS = 15 * 60_000L
   /** When each member may be dialed again after failed dials (ADR 0092): 15 s after the first failure, doubling up to 15 min. Thread-safe. */
   internal class DialBackoff(private val clock: () -> Long, private val base: Long = DIAL_BASE_MILLIS, private val max: Long = DIAL_MAX_MILLIS) {
       fun due(id: String): Boolean            // true with no failure recorded, or once now >= its next time
       fun failed(id: String)                  // failures+1; next = now + min(base * 2^(failures-1), max)
       fun succeeded(id: String)               // forgets id
       fun reset(id: String)                   // forgets id
       fun resetAll()
       /** Millis until the soonest of [ids] is due; 0 if one is due now; null when none has a wait. */
       fun nextDueIn(ids: Collection<String>): Long?
   }
   ```
   Back it with a `ConcurrentHashMap<String, Entry(failures: Int, nextAt: Long)>`. Guard the shift against overflow (`coerceAtMost(max)` before shifting past ~20).
2. `SyncService`: add `private val backoff = DialBackoff(library.clock)`.
   - `dialLoop`: dial only peers where `!sessions.containsKey(id) && backoff.due(id)`. Before dialing, compare the device ids in `discovery.found.value` with `seenFound` from the previous round, and `backoff.reset(id)` for every member newly found. When `dao.observeDevices()` differs from `all`, call `backoff.resetAll()` (in the `merge` branch: when the wait ends because devices changed, reset at the top of the next round; the simplest way is to compare `all` with the previous round's list). Wait time: `withTimeoutOrNull(backoff.nextDueIn(notConnectedIds)?.coerceIn(1_000, dialEveryMillis) ?: dialEveryMillis)`, so a member whose wait ends is dialed on time. The wait still ends early on found / devices / kick as today.
   - `handle` returns `Boolean`: true once the peer was admitted and `register` kept the connection (set a local `admitted = true` right after `register` succeeds). At that point call `backoff.succeeded(c.peerId)`; an accepted connection counts too.
   - `dialPeer`: if no address connects, call `backoff.failed(id)` then `records.unreachable(id)` as today. If `handle` returned false (version mismatch, not paired there, dropped), call `backoff.failed(id)`.
   - `syncNow()` and `catchUp()`: call `backoff.resetAll()` before `kick.trySend(Unit)`.
   - `remove(deviceId)`: `backoff.reset(deviceId)`.
   - New `/** The platform's network changed (ADR 0092): every member is dialed again now. */ public fun networkChanged() { backoff.resetAll(); kick.trySend(Unit) }`.
3. `DialBackoffTest` (fake clock `var now = 0L`): `aFirstFailureWaitsFifteenSeconds`, `eachFailureDoublesTheWaitUpToFifteenMinutes` (15, 30, 60, 120, 240, 480, 900, 900 s), `successForgetsTheFailures`, `resetAllMakesEveryMemberDue`, `nextDueInIsTheSoonestWait` (two members, null with none failed, 0 when one is due), `aNeverFailedMemberIsDue`.
4. All `SyncServiceTest` tests must pass unchanged (they dial members that answer, so no backoff applies).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*DialBackoffTest*' --tests '*SyncServiceTest*' --tests '*ReachableTest*' --tests '*ConnectionCheckTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain
```

## Risks
- `handle` is used by pairing too. Only the non-pairing path in `dialPeer` reads its result; pairing ignores it.
- A member that is down for hours is tried every 15 min. A network change or Sync now brings it back at once.
- `PeerStatus.unreachable` still flips on each failed round, so the status view is unchanged.
