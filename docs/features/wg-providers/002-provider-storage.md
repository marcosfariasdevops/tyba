---
id: 002.1
title: Provider prefs, add/remove provider, relay refresh, provider config, fail-closed gate
wave: 002
depends_on: [001.2, 001.3, 001.5]
---

## Goal
Issue #255 (ADR 0094). Store one provider account and its relay list on the device, add and remove it, build the WireGuard config for any of its servers, refresh the list (first outside the tunnel, later through it, at most daily), and keep `AppNetwork` fail closed when the provider is the source.

## Scope
In: a new `TunnelProviders.kt` with the prefs and Library functions, `Network.kt` (`applyNetwork`, `watchNetwork`), the pref registry and samples, tests.
Not in: `TunnelControl` picking provider servers (003.1), rotation (004.1), UI (003.2).

## Files
- `sharedLogic/src/commonMain/kotlin/network/TunnelProviders.kt` (new)
- `sharedLogic/src/commonMain/kotlin/network/Network.kt` (`applyNetwork`, `watchNetwork` only)
- `sharedLogic/src/commonTest/kotlin/network/TunnelProvidersTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt` (`AllPrefs`)
- `testing/src/jvmMain/kotlin/ModulePrefs.kt` (`samples`)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`; KDoc on public and internal API (`explicitApi()`). Settings are `Pref`s read and written with `pref`, `prefValue` and `set` (`library/Pref.kt`). Never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`). Every new Pref must be listed in `AllPrefs` (`PrefTest.everyDeclaredPrefIsListedAndScoped`); a Pref whose type is not Boolean, enum, String, Int, Long, Float, Set or List needs an entry in `samples`. Keys under `device.net.tunnel.` are device-only and in no backup section (`backupSectionOf` returns null); keep it so. Tests: no mocks; HTTP through Ktor `MockEngine`; no real network; `FakeTunnel` from `:testing`.

APIs from wave 001 (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.network`):
- 001.2: `ProviderServer(hostname, countryCode, country, city, publicKey, ipv4, ipv6?, premium, inCountry)`, `ServerFilter(country?, city?)`, `parseMullvadRelays(json)`, `parseWindscribeServers(json)`, `ServerListException`, `List<ProviderServer>.matching(filter, freeOnly)`, `.current(hostname)`, `.next(hostname)`, `.randomOther(hostname, random)`, `.countries()`, `MULLVAD_RELAYS_URL`, `windscribeServersUrl(nowMillis)`, `MULLVAD_PORT` (51820), `MULLVAD_DNS` ("10.64.0.1").
- 001.3: `ProviderKind { MULLVAD, WINDSCRIBE }`, `ProviderAccount` (sealed, `@Serializable`), `MullvadAccount(accountNumber, deviceId, deviceName, privateKey, ipv4Address, ipv6Address?)`, `WindscribeAccount(privateKey, addresses, presharedKey, port, dns)`, `MullvadApi(http, base = MULLVAD_API)` with `token`, `addDevice`, `removeDevice`, `login(accountNumber)`, `MullvadException(error: MullvadError)`, `normalizeMullvadAccount(text)`, `parseWindscribeConfig(text): WindscribeImport` (`Ok(account)`, `Invalid(problem)`, `NoPresharedKey`).
- 001.5: `outsideTunnelHttp: HttpClient` (proxy and DoH, never the tunnel).
- Existing: `WireGuardConfig(name, privateKey, addresses, dns, mtu, peer)`, `WireGuardPeer(publicKey, presharedKey, endpointHost, endpointPort, allowedIps, keepalive)`; `TunnelOnPref`, `TunnelServersPref`, `TunnelServer`; `lenientJson` (internal, package `...sharedlogic.extension`); `Library.http` (through the tunnel when on), `Library.clock`, `Library.scope`.

1. `TunnelProviders.kt`, prefs (exact names and keys; all `PrefScope.DEVICE`; add a `// why:` that they hold keys and the account number, so no backup or sync carries them, ADR 0094):
```kotlin
public enum class TunnelSource { FILES, PROVIDER }
@Serializable public data class ProviderRelays(val fetchedAtMillis: Long = 0, val servers: List<ProviderServer> = emptyList())

public val TunnelSourcePref: Pref<TunnelSource> = enumPref("device.net.tunnel.source", PrefScope.DEVICE, TunnelSource.FILES)
public val TunnelProviderPref: Pref<ProviderAccount?> = Pref("device.net.tunnel.provider", PrefScope.DEVICE, null, { a -> a?.let { lenientJson.encodeToString<ProviderAccount>(it) }.orEmpty() }) { runCatching { lenientJson.decodeFromString<ProviderAccount>(it) }.getOrNull() }
public val TunnelRelaysPref: Pref<ProviderRelays> = Pref("device.net.tunnel.relays", PrefScope.DEVICE, ProviderRelays(), { lenientJson.encodeToString(it) }) { runCatching { lenientJson.decodeFromString<ProviderRelays>(it) }.getOrNull() }
public val TunnelFilterPref: Pref<ServerFilter> = Pref("device.net.tunnel.filter", PrefScope.DEVICE, ServerFilter(), { lenientJson.encodeToString(it) }) { runCatching { lenientJson.decodeFromString<ServerFilter>(it) }.getOrNull() }
public val TunnelFreeOnlyPref: Pref<Boolean> = boolPref("device.net.tunnel.free", PrefScope.DEVICE, false)
public val TunnelProviderCurrentPref: Pref<String> = stringPref("device.net.tunnel.provider.current", PrefScope.DEVICE)
public val TunnelRotateVideoPref: Pref<Boolean> = boolPref("device.net.tunnel.rotate.video", PrefScope.DEVICE, false)
public val TunnelRotateMinutesPref: Pref<Int> = Pref("device.net.tunnel.rotate.minutes", PrefScope.DEVICE, 0, Int::toString) { it.toIntOrNull()?.takeIf { m -> m >= 0 } }
public val TunnelRotateStartPref: Pref<Boolean> = boolPref("device.net.tunnel.rotate.start", PrefScope.DEVICE, false)
```
Check `Pref`'s constructor in `library/Pref.kt` and copy the style of `TunnelServersPref` in `TunnelControl.kt`. Add all nine to `AllPrefs` in `PrefRegistry.kt` (after `TunnelCurrentPref`). Add `samples` entries in `ModulePrefs.kt`:
- `TunnelProviderPref.key to WindscribeAccount("k", listOf("10.0.0.2/32"), "p", 443, listOf("10.255.255.1"))`
- `TunnelRelaysPref.key to ProviderRelays(5, listOf(ProviderServer("a-1", "se", "Sweden", "Gothenburg", "k", "192.0.2.1")))`
- `TunnelFilterPref.key to ServerFilter("se")`

Commit.

2. Configs and gate, in the same file:
```kotlin
/** The config for [server] with this account's keys; endpoints are IP literals, so no lookup is needed (ADR 0094). */
public fun ProviderAccount.config(server: ProviderServer): WireGuardConfig
/** The servers the tunnel may use now: the stored list through the filter (and the Free plan for Windscribe). */
public fun ProviderRelays.candidates(account: ProviderAccount?, filter: ServerFilter, freeOnly: Boolean): List<ProviderServer>
/** True when the tunnel is on and its source is set up; a provider whose filter matches nothing still counts, so requests fail closed. */
internal fun tunnelWanted(on: Boolean, source: TunnelSource, servers: List<TunnelServer>, account: ProviderAccount?): Boolean
```
- `config` for Mullvad: name = `server.hostname`, `privateKey`, `addresses = listOfNotNull(ipv4Address, ipv6Address)`, `dns = listOf(MULLVAD_DNS)`, `mtu = null`, peer(`server.publicKey`, no PSK, `server.ipv4`, `MULLVAD_PORT`, `listOf("0.0.0.0/0", "::/0")`, 25).
- `config` for Windscribe: same shape with its `addresses`, `dns`, PSK `presharedKey`, port `account.port`.
- `candidates` returns empty when `account == null`; `freeOnly` applies only to Windscribe.
- `tunnelWanted`: `on && when (source) { FILES -> servers.isNotEmpty(); PROVIDER -> account != null }`.
- Commit.

3. Library functions, in the same file:
```kotlin
public enum class ProviderFailure { BAD_ACCOUNT_NUMBER, INVALID_ACCOUNT, TOO_MANY_DEVICES, BAD_CONFIG, NO_PRESHARED_KEY, NO_SERVERS, NETWORK }
public sealed interface ProviderAdd {
    public data class Added(val kind: ProviderKind, val servers: Int) : ProviderAdd
    public data class Failed(val reason: ProviderFailure, val detail: String? = null, val problem: ConfigProblem? = null) : ProviderAdd
}
public const val RELAY_REFRESH_MILLIS: Long = 24 * 60 * 60 * 1000L
public suspend fun Library.addMullvadProvider(accountNumber: String, outside: HttpClient = outsideTunnelHttp): ProviderAdd
public suspend fun Library.addWindscribeProvider(text: String, outside: HttpClient = outsideTunnelHttp): ProviderAdd
public suspend fun Library.removeProvider(outside: HttpClient = outsideTunnelHttp): Boolean
public suspend fun Library.refreshProviderRelays(force: Boolean = false): Boolean
internal suspend fun fetchProviderServers(http: HttpClient, kind: ProviderKind, nowMillis: Long): List<ProviderServer>
```
- `fetchProviderServers`: GET `MULLVAD_RELAYS_URL` or `windscribeServersUrl(nowMillis)` with `expectSuccess = true`, body text, then parse. An empty result throws `ServerListException("empty")`.
- `addMullvadProvider`:
  1. `normalizeMullvadAccount`, else `Failed(BAD_ACCOUNT_NUMBER)`.
  2. If an account is stored, `removeProvider(outside)` first (one at a time).
  3. `MullvadApi(outside).login(n)`, then `fetchProviderServers(outside, MULLVAD, clock())`.
  4. On a list failure after login, delete the device again (`runCatching { api.removeDevice(api.token(n), account.deviceId) }`) and return `Failed(NO_SERVERS or NETWORK)`.
  5. Store `TunnelRelaysPref = ProviderRelays(clock(), servers)`, `TunnelProviderPref = account`, `TunnelProviderCurrentPref = ""`, `TunnelFilterPref = ServerFilter()`, `TunnelSourcePref = PROVIDER`. Return `Added(MULLVAD, servers.size)`.
  - Map `MullvadException`: `INVALID_ACCOUNT` gives `INVALID_ACCOUNT`; `MAX_DEVICES_REACHED` gives `TOO_MANY_DEVICES`; anything else, or an `IOException`, gives `NETWORK` with `detail = message`. Rethrow `CancellationException`.
- `addWindscribeProvider`: `parseWindscribeConfig`. `Invalid` gives `Failed(BAD_CONFIG, problem = p)`; `NoPresharedKey` gives `Failed(NO_PRESHARED_KEY)`. Then remove any stored account, fetch the list outside the tunnel, and store as above (`TunnelFreeOnlyPref` left as is).
- `removeProvider`: for Mullvad, `runCatching { val api = MullvadApi(outside); api.removeDevice(api.token(a.accountNumber), a.deviceId) }`; the result is whether that worked (true for Windscribe or no account). Then clear `TunnelProviderPref`, `TunnelRelaysPref`, `TunnelProviderCurrentPref`, `TunnelFilterPref` and `TunnelFreeOnlyPref`, set `TunnelSourcePref = FILES`, and if `TunnelServersPref` is empty set `TunnelOnPref = false`. The local removal always happens.
- `refreshProviderRelays(force)`: no account means false. If not forced and `clock() - fetchedAtMillis < RELAY_REFRESH_MILLIS`, return false. Otherwise fetch through `this.http` (the app client, so through the tunnel; the ADR says later refreshes go through it). Store `ProviderRelays(clock(), servers)` and return true; on any non-cancellation exception keep the old list and return false. The current hostname is not touched (stored by hostname).
- Commit.

4. `Network.kt`:
   - `applyNetwork()`: replace `prefValue(TunnelOnPref) && prefValue(TunnelServersPref).isNotEmpty()` with `tunnelWanted(prefValue(TunnelOnPref), prefValue(TunnelSourcePref), prefValue(TunnelServersPref), prefValue(TunnelProviderPref))`.
   - `watchNetwork()`: replace the tunnel `combine(pref(TunnelOnPref), pref(TunnelServersPref), tunnelControl.route)` with a combine of `TunnelOnPref`, `TunnelSourcePref`, `TunnelServersPref`, `TunnelProviderPref` (mapped through `tunnelWanted`, then `distinctUntilChanged`) and `tunnelControl.route`: `if (wanted) route ?: TunnelRoute(null) else null`.
   - Keep the `// why:` comments.
   - Commit.

5. `TunnelProvidersTest.kt`:
   - **Mullvad add.** `HttpClient(MockEngine { ... }) { expectSuccess = true }` answering:
     - `POST /auth/v1/token` with `{"access_token":"tok","expiry":"2026-12-01T00:00:00+00:00"}`;
     - `POST /accounts/v1/devices` with 201 `{"id":"d1","name":"happy otter","pubkey":"...","ipv4_address":"10.66.0.2/32","ipv6_address":"fc00:bbbb:bbbb:bb01::2/128","hijack_dns":false,"created":"..."}`;
     - `GET /public/relays/wireguard/v2` with a 2-relay fixture.
     - Then `addMullvadProvider("1234 5678 9012 3456", outside = it)` returns `Added(MULLVAD, 2)`, and the prefs hold the account, the relays (fetchedAt = clock), source PROVIDER and an empty filter.
   - A 400 `MAX_DEVICES_REACHED` gives `Failed(TOO_MANY_DEVICES)` and stores nothing.
   - Relays answer 500 after login: `Failed(NETWORK)`, and a `DELETE /accounts/v1/devices/d1` was sent.
   - `"12"` gives `Failed(BAD_ACCOUNT_NUMBER)` with no request sent.
   - **Windscribe add.** Valid config text plus a 1-region list gives `Added(WINDSCRIBE, n)`; the request path starts with `/serverlist/mob-v2/1/`. No PSK gives `Failed(NO_PRESHARED_KEY)`.
   - **Remove.** For Mullvad it sends DELETE and clears every provider pref. With no imported files the tunnel turns off; with files it stays on and the source is FILES. A DELETE failure returns false and still clears.
   - **Refresh.** Use `testLibrary(http = HttpClient(MockEngine ...))` (in `:testing`): it does nothing before 24 h (no request), fetches after (clock moved), and keeps the list on failure.
   - **`config`.** Mullvad endpoint is `ipv4:51820` with DNS 10.64.0.1; Windscribe carries the PSK, its port and its DNS.
   - **`candidates`.** It honours `freeOnly` only for Windscribe.
   - **Gate.** `tunnelWanted(true, PROVIDER, emptyList(), account)` is true; `(true, PROVIDER, files, null)` is false.
   - **Backup.** `backupSectionOf(key)` is null for each new key.
   - Libraries: `Library(testDatabase(), scope = CoroutineScope(Dispatchers.Unconfined), tunnel = FakeTunnel(), clock = { now })` or `testLibrary(...)`.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.*' --tests '*PrefTest*' --tests '*BackupSectionsTest*' --tests '*BackupTablesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:compileKotlinJvm :desktopApp:compileKotlin
```

## Risks
- `PrefTest.check` writes "bogus" and expects the default back; the `runCatching` decoders cover that.
- `combine` takes at most 5 typed flows; nest it.
- A large list is one settings row (100–300 KB); do not log it.
- `ModulePrefs.kt` is in `testing/src/jvmMain`; import the new types there.
