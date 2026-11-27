---
id: 003.1
title: TunnelControl serves the provider source, block switching inside the filter
wave: 003
depends_on: [002.1]
---

## Goal
Issue #255 (ADR 0094). With the source set to the provider, the tunnel connects to the current provider server inside the location filter, switches round robin inside the filter after 3 refusals, fails closed when the filter matches nothing, and refreshes the relay list through the tunnel once it is up.

## Scope
In: `TunnelControl.kt` (`run`, `apply`, `canSwitch`, `switchAfterBlock`, `removeTunnelServer`), `FakeTunnel` (record configs), tests.
Not in: rotation (004.1), UI (003.2), `Network.kt` (done in 002.1).

## Files
- `sharedLogic/src/commonMain/kotlin/network/TunnelControl.kt`
- `testing/src/commonMain/kotlin/FakeTunnel.kt`
- `sharedLogic/src/commonTest/kotlin/network/TunnelControlProviderTest.kt` (new)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`; KDoc on public and internal API. Read ADR 0092 and 0094. Tests: no mocks, no network, `FakeTunnel` from `:testing`; follow `TunnelControlTest.kt` (`Library(testDatabase(), tunnel = tunnel).also { it.tunnelControl.start() }`, `withTimeout(10_000) { state.first(match) }`, `@AfterTest` resetting `AppNetwork`).

API from 002.1 (package `...sharedlogic.network`, file `TunnelProviders.kt`):
- Prefs: `TunnelSourcePref` (`TunnelSource.FILES`/`PROVIDER`), `TunnelProviderPref` (`ProviderAccount?`), `TunnelRelaysPref` (`ProviderRelays(fetchedAtMillis, servers)`), `TunnelFilterPref` (`ServerFilter`), `TunnelFreeOnlyPref`, `TunnelProviderCurrentPref` (hostname).
- Functions: `ProviderAccount.config(server)`, `ProviderRelays.candidates(account, filter, freeOnly)`, `Library.refreshProviderRelays()`.
- From 001.2: `List<ProviderServer>.current(hostname)` and `.next(hostname)`.

1. `TunnelControl.kt`:
   - Replace the `TunnelServer?` the `run()` flow emits with a private sealed `Target`:
     - `data class File(val server: TunnelServer)`;
     - `data class Provider(val account: ProviderAccount, val server: ProviderServer)`;
     - `data object NoMatch` (provider source, no server in the filter).
     - `null` means off.
   - `run()` combines (nesting `combine`s as needed) `TunnelOnPref`, `TunnelSourcePref`, `TunnelServersPref`, `TunnelCurrentPref`, `TunnelProviderPref`, `TunnelRelaysPref`, `TunnelFilterPref`, `TunnelFreeOnlyPref` and `TunnelProviderCurrentPref`:
     - off gives null;
     - FILES: the existing index logic gives `File` (null when no servers);
     - PROVIDER with no account gives null;
     - PROVIDER otherwise: `relays.candidates(...)`, then `.current(hostname)`, as `Provider`, or `NoMatch` when empty.
     - Keep `distinctUntilChanged().collectLatest { apply(it) }`.
   - `apply(target)`:
     - null: as today (stop, idle, route null).
     - `NoMatch`: stop the tunnel, `route = TunnelRoute(null)`, `state = TunnelState.Failed(null, "No server matches the chosen location")`. This is fail closed.
     - `File`: as today (parse the config in the try).
     - `Provider`: name = hostname, config = `account.config(server)`.
     - After `Up` for a `Provider`: `library.scope.launch { library.refreshProviderRelays() }` (it checks the 24 h rule itself and goes through the tunnel). Add a `// why:` that the first fetch left the tunnel and later ones go through it (ADR 0094).
   - Add `internal suspend fun providerCandidates(): List<ProviderServer>`, read from the prefs, empty unless the source is PROVIDER with an account. 004.1 uses it.
   - `canSwitch`: tunnel `Up` and (FILES: `servers.size >= 2`; PROVIDER: `providerCandidates().size >= 2`).
   - `switchAfterBlock()`:
     - FILES: as today.
     - PROVIDER: `next = candidates.next(currentHostOrFirst)`, then `library.set(TunnelProviderCurrentPref, next.hostname)`, then wait up to `SETTLE_MILLIS` for `Up(next.hostname)` or `Failed(next.hostname, _)`.
     - Same `switching` mutex.
   - `removeTunnelServer`: turn `TunnelOnPref` off only when no server is left and the source is FILES (a provider source keeps the tunnel on).
   - Commit.
2. `FakeTunnel.kt`: add `public val configs: MutableList<WireGuardConfig> = CopyOnWriteArrayList()` and append each started config (keep `started` names). Commit.
3. `TunnelControlProviderTest.kt` (seed prefs directly with `library.set`; a `WindscribeAccount` with made-up 32-byte base64 keys; 3 `ProviderServer`s: `ca-1`, `ca-2` in "ca", `de-1` in "de"):
   - Source PROVIDER, on, empty filter: Up on `ca-1`. `tunnel.configs.last()` has endpoint `ca-1`'s IP, the account port and the PSK.
   - Filter `ServerFilter("de")`: moves to `de-1` (`started == [ca-1, de-1]`).
   - `switchAfterBlock()` with an empty filter goes `ca-1 → ca-2 → de-1 → ca-1` and stores the hostname each time.
   - Filter `ServerFilter("fr")`: state `Failed(null, ...)` and `route == TunnelRoute(null)`. The tunnel stays on and the route stays non-null, so requests fail closed.
   - A relay list replaced by one with the same servers in another order does not restart (current is by hostname).
   - Source FILES with two imported files ignores the provider (existing behaviour); switching source to PROVIDER starts the provider server.
   - `canSwitch` is false with one candidate.
   - `removeTunnelServer` of the last file with source PROVIDER leaves `TunnelOnPref` true.
   - The existing `TunnelControlTest` still passes.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:compileKotlinJvm :desktopApp:compileKotlin
```

## Risks
- `combine` emits on every pref change. Keep `Target` a data type so `distinctUntilChanged` holds a running tunnel on unrelated changes (e.g. another file imported).
- `refreshProviderRelays` in tests uses the library's `http` (real `appHttpClient` by default). Give the test library `http = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) })` so nothing leaves the machine.
