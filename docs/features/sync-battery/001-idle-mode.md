---
id: 001.2
title: Idle mode, paced pings, batched sends and lighter locks
wave: 001
depends_on: []
---

## Goal
Refs #226. While the app is off screen and nothing plays, a sync connection pings every 4 min instead of every 30 s and sends local changes in batches (every 2 min, or at once when it becomes active again). Each side tells the other its ping interval, so the read timeout follows it. The Android keep-alive service stops holding the Wi-Fi radio awake and holds the multicast lock only for 60 s after start and after each network change.

## Scope
In scope: `SyncHost.onScreen`, `Message.Pace`, `SYNC_PROTOCOL` 4, `MessageChannel.readTimeout`, idle handling in `SyncSession`, the idle flow in `AdmittedPeers`, `MainActivity` setting `onScreen`, lock changes in `SyncKeepAliveService`.
Not in scope: dial backoff (001.1), network policy (002.1). The desktop never sets `onScreen`, so it is never idle.

## Files
- `core/src/commonMain/kotlin/sync/SyncHost.kt`
- `core/src/commonMain/kotlin/sync/Wire.kt`
- `core/src/commonMain/kotlin/sync/SyncSession.kt`
- `core/src/commonMain/kotlin/sync/AdmittedPeers.kt`
- `core/src/commonTest/kotlin/sync/SyncSessionTest.kt`
- `core/src/commonTest/kotlin/sync/WireTest.kt`
- `androidApp/src/main/kotlin/MainActivity.kt`
- `androidApp/src/main/kotlin/reach/SyncKeepAliveService.kt`

## Steps
Context: read `AGENTS.md`, `docs/features/sync-battery/grill.md`, `docs/adr/0028-device-sync.md`, `docs/adr/0038-android-reachable.md`, `SyncSession.kt` whole, `Wire.kt`, `AdmittedPeers.kt`, `SyncHost.kt`, `core/src/commonTest/kotlin/sync/Pipe.kt` and the `Side` helper at the top of `SyncSessionTest.kt`. Do not edit `SyncService.kt` (another plan of this wave owns it). `:core` uses explicit API mode. Comments: only `// why:` plus KDoc. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step with `Refs #226`.

1. `SyncHost`: `// why: Android sets it from the activity's start and stop; the desktop leaves it on, so it never idles (ADR 0092)` then `public val onScreen: MutableStateFlow<Boolean> = MutableStateFlow(true)`.
2. `Wire.kt`: `SYNC_PROTOCOL = 4` and extend its KDoc with "4: pace (ADR 0092)". Add `@Serializable @SerialName("pace") public data class Pace(val pingEveryMillis: Long) : Message`, with KDoc: "How often the sender pings from now on; the receiver waits [readTimeoutFor] that long before it gives the connection up."
3. `SyncSession.kt`:
   - Constants: `internal const val IDLE_PING_EVERY_MILLIS = 240_000L`, `internal const val IDLE_FLUSH_EVERY_MILLIS = 120_000L`, `internal fun readTimeoutFor(pingEveryMillis: Long): Int = (pingEveryMillis * 2 + 30_000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()`.
   - `MessageChannel`: add `/** How long [receive] waits for a frame before the connection counts as gone. */ fun readTimeout(millis: Int) {}` (default no-op, so `Pipe` needs no change). `SocketChannel` overrides it with `runCatching { socket.soTimeout = millis }`.
   - `SyncSession` constructor: add `idle: Flow<Boolean> = flowOf(false)`, `idlePingEveryMillis: Long = IDLE_PING_EVERY_MILLIS`, `idleFlushEveryMillis: Long = IDLE_FLUSH_EVERY_MILLIS`.
   - In `run`, inside `coroutineScope`: `val idleNow = idle.distinctUntilChanged().stateIn(this)`. Replace the pinger with `launch { idleNow.collectLatest { i -> val every = if (i) idlePingEveryMillis else pingEveryMillis; channel.send(Message.Pace(every)); while (true) { delay(every); channel.send(Message.Ping) } } }`. Pass `idleNow` to `push`.
   - `pull`: `is Message.Pace -> channel.readTimeout(readTimeoutFor(m.pingEveryMillis))`.
   - `push`: inside `collect`, before the delta loop on every round except the first, run `if (idleNow.value) withTimeoutOrNull(idleFlushEveryMillis) { idleNow.first { !it } }`. The flow is conflated, so changes made while held go out together. The first round (catch-up and full pages) is never held.
4. `AdmittedPeers`: `private val idle = combine(library.syncHost.onScreen, local) { on, p -> !on && p?.playing != true }`, passed as `idle = idle` to `SyncSession`.
5. `MainActivity.onStart`: `syncHost.onScreen.value = true` next to `deviceSyncAllowed`. `onStop`: `syncHost.onScreen.value = false` at once, without the 60 s grace.
6. `SyncKeepAliveService`:
   - Wi-Fi lock: on API >= 29 take none (`// why: since Android 10 a Wi-Fi lock does nothing for an app in the background, and low latency kept the radio awake while it did`). Below 29 use `WifiManager.WIFI_MODE_FULL` (deprecated, `@Suppress("DEPRECATION")`).
   - Multicast lock: `holdMulticast()` acquires it and (re)starts a `MainScope()` job that releases it after `MULTICAST_WINDOW_MILLIS = 60_000L` (`// why: mDNS finds and announces in the first seconds; afterwards the last and manual addresses keep dialing working`). Call it in `onStartCommand` and from a `ConnectivityManager.NetworkCallback` registered with `registerDefaultNetworkCallback` in `onCreate` (`onAvailable` and `onLinkPropertiesChanged`). Unregister and cancel the job in `onDestroy`, then release both locks as today.
7. Tests:
   - `WireTest.aPaceRoundTrips` (encode, decode, equal).
   - `SyncSessionTest`: give `Side` optional `idle: MutableStateFlow<Boolean> = MutableStateFlow(false)`, `pingEveryMillis` and `idleFlushEveryMillis` used when it builds `SyncSession`. Tests:
     - `bothSidesTellTheirPace`: both directions carry `Message.Pace(PING_EVERY_MILLIS)`; read `pipe.fromA` / `pipe.fromB`.
     - `goingIdleSendsTheIdlePace`: set idle true; a `Pace(IDLE_PING_EVERY_MILLIS)` follows.
     - `anIdleSideHoldsItsChangesUntilItIsActiveAgain`: idle, flush 60 s; add a subscription after catch-up; within 500 ms the peer has not got it; set idle false; it arrives.
     - `anIdleSideFlushesAfterTheFlushTime`: flush 300 ms; the change arrives within 2 s while still idle.
     - `aPaceSetsTheReadTimeout`: wrap `pipe.b` in a delegating `MessageChannel` that records `readTimeout` calls; expect `readTimeoutFor(PING_EVERY_MILLIS)`.
     - `readTimeoutOutlastsTwoIdlePings`.
   - Every existing `SyncSessionTest` and `SyncServiceTest` test must still pass.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*SyncSessionTest*' --tests '*WireTest*' --tests '*SyncServiceTest*' --tests '*HandoffTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain :androidApp:compileDebugKotlin
```

## Risks
- The protocol bump means peers on protocol 3 show "update" until every device is updated (ADR 0028 "Versions"). Database 38 from 001.4 already forces that.
- A peer that dies silently while the other side is idle is noticed only after `readTimeoutFor(4 min)`, about 8.5 min. Writes still fail sooner.
- `stateIn(this)` must be inside `coroutineScope`, so it is cancelled with the session.
