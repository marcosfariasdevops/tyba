---
id: 001.4
title: WireGuard tunnel core: ADR, Tunnel interface, wireproxy client, routing and server switching
wave: 001
depends_on: []
---

## Goal
Issue #211, part 1 of 3 (grill Q1, Q2, Q7). The app's own traffic can go through a userspace WireGuard tunnel: a bundled `wireproxy` process exposes a SOCKS5 proxy on 127.0.0.1, and `AppNetwork` (ADR 0024) uses it as its upstream. After 3 refusals in a row (HTTP 429 or 403) from the same host, the app moves to the next configured server (round robin) and retries the call once. A tunnel that is not up fails requests (fail closed). Configs are device-only and never backed up. This plan writes the ADR and the core; 003.1 bundles the binary and 003.2 adds Settings.

## Scope
In: ADR 0092 and the docs; `Tunnel` interface; `WireproxyTunnel`; WireGuard config parsing and rendering; the prefs; `TunnelControl` (state, import and remove, switching); `AppNetwork` routing, fail-closed and block switch; `dialLikeApp`; desktop `ProxyBridge`; relay treating the tunnel like a proxy; `FakeTunnel` for tests; filing the QR-import follow-up issue.
Not in: bundling the binary or `openLibrary` wiring (003.1); the Settings UI (003.2); QR import (follow-up issue); a system VPN.

## Files
- `docs/adr/0092-wireguard-tunnel.md` (new)
- `docs/adr/0024-proxy-and-dns-over-https.md` (append an Update section)
- `docs/PRD.md` (Privacy bullet)
- `GLOSSARY.md` (entry "WireGuard tunnel"; say it differs from relay "tunnels")
- `core/src/commonMain/kotlin/network/Tunnel.kt` (new)
- `core/src/commonMain/kotlin/network/WireGuardConfig.kt` (new)
- `core/src/commonMain/kotlin/network/WireproxyTunnel.kt` (new)
- `core/src/commonMain/kotlin/network/TunnelControl.kt` (new)
- `core/src/commonMain/kotlin/network/BlockSwitch.kt` (new)
- `core/src/commonMain/kotlin/network/Network.kt`
- `core/src/commonMain/kotlin/network/LoopbackProxy.kt` (`dialLikeApp` only)
- `core/src/commonMain/kotlin/library/Library.kt` (constructor param and one lazy property)
- `core/src/commonMain/kotlin/library/Startup.kt` (`withNetwork`)
- `core/src/commonMain/kotlin/sync/SourceRelay.kt` (`proxySet`)
- `core/src/commonMain/kotlin/sync/AdmittedPeers.kt` (relay offer and `serveTunnel` check)
- `desktopApp/src/main/kotlin/ProxyBridge.kt`
- `desktopApp/src/test/kotlin/ProxyBridgeTest.kt`
- `testing/src/commonMain/kotlin/FakeTunnel.kt` (new)
- `core/src/commonTest/kotlin/library/PrefRegistry.kt` (register the new prefs)
- `core/src/commonTest/kotlin/network/WireGuardConfigTest.kt`, `BlockSwitchTest.kt`, `TunnelRouteTest.kt`, `TunnelControlTest.kt` (new)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step; end each commit message with `Refs #211`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`). Comments: only `// why:`; KDoc on every public or internal API (`:core` uses `explicitApi()`). Read ADR 0024, ADR 0037 (relay) and ADR 0086 (secrets) first. `core/src/commonMain` compiles for JVM and Android (ADR 0076), so `ProcessBuilder` and `java.*` are fine. There is already a `sync/Tunnel.kt` with `TunnelException` for relay byte tunnels. The new types live in package `io.gitlab.marcosfariasdev.tyba.core.network` and must not reuse those names.

1. ADR `docs/adr/0092-wireguard-tunnel.md` (`Status: accepted, 2026-11-26. Issue #211. Builds on 0024; keeps 0003, 0037.`):
   - **Context.** Sources block or rate-limit an IP. A system VPN covers the whole device and needs root or VpnService.
   - **Decision:**
     - Userspace WireGuard through `wireproxy` (Go, ISC, github.com/windtf/wireproxy, formerly whyvl/octeep), pinned to v1.1.3 and run as a child process behind a small `Tunnel` interface (start, switch server, local port).
     - `AppNetwork` uses its SOCKS5 port as the upstream, so everything ADR 0024 covers goes through it: Ktor clients, extensions, Coil, Media3, and mpv and ffmpeg through the loopback bridge.
     - Device sync, mDNS and relay connections to peers stay on the LAN and don't use it.
     - App traffic only: no system VPN, no TUN device.
     - Names resolve inside the tunnel. SOCKS5 gets the name unresolved, and wireproxy asks the config's `DNS`, or 1.1.1.1 when the file has none. Only the server's `Endpoint` name is resolved by the app, through `AppNetwork.lookup` (DoH or the system), because the Go binary has no resolver configuration on Android.
     - While the tunnel is on it replaces the proxy, and DoH is used only for the endpoint.
     - Block detection: 3 consecutive 429 or 403 responses from the same host → next server in round robin, then the call is retried once. 503 and network errors don't count.
     - Fail closed: no direct fallback while a tunnel is on but not up, and no automatic hop when a server fails to start.
     - Configs are device-only prefs `device.net.tunnel.*`, never in any backup (not even an encrypted one with Secrets) and never synced. While wireproxy starts, the private key sits in an owner-only file in the app cache; the file is deleted once the tunnel is up.
     - The local SOCKS5 port takes a random login per run, like the loopback bridge.
     - While the tunnel is on, this device neither relays nor uses relays, as with a proxy (ADR 0037).
   - **Packaging.** Prebuilt release tarballs verified by sha256: Flatpak module into `/app/bin/wireproxy`; portable Windows `lib/wireproxy.exe` and macOS `Contents/MacOS/wireproxy` with `-Dtyba.wireproxy`; Android per ABI as `lib/<abi>/libwireproxy.so`, extracted (`useLegacyPackaging`), not stripped, and exec'd from `nativeLibraryDir`, the only app folder Android lets an app exec from. Write these pinned values, to be checked against the release's `checksums.txt`:

     | asset | sha256 |
     |---|---|
     | linux_amd64 | `e88c1d090740373fc606c1bafd81d9a5eadc642cce5667616e20e9d7a444f51c` |
     | linux_arm64 | `370e00bd2167960d1ecd1c3c1439715bbaa94a0a110a2040468670c9af6021b6` |
     | linux_arm | `19bbc5571f8f7a00e35f6f0d653201f25de2ce1a25659e4a45fb9e00929c954c` |
     | linux_386 | `e24340318d5e9ea5f9e5746ec80370736d8712c76c5fa9868d449d69d2373244` |
     | windows_amd64 | `bce041ea9fe0f8a3351301dcbe29cdf6a523bb25cf9c62f17ebb5699a8051d0f` |
     | darwin_arm64 | `28d34342c48c309b628d9c06ab4efc05b82fba49821f360605c02139c02547a5` |
     | darwin_amd64 | `5d89742a0f381d9508d3ad828a0d300dceee24fa49015427eaff42a23f7a50bd` |

     Before you commit, verify them: `curl -fsSL https://github.com/windtf/wireproxy/releases/download/v1.1.3/checksums.txt` and compare. If any differ, use the file's values.
   - **Alternatives:**
     - Mullvad GotaTun (Rust, BSD-3, a BoringTun fork) drives a TUN device, so app-only use would need our own smoltcp and SOCKS layer and a Rust/NDK build. It is the planned replacement once it has a no-TUN mode or a bridge.
     - Android VpnService or a system WireGuard: rejected, device-wide.
     - wireguard-go through gomobile: rejected, it puts a Go/NDK build in this repo.
     - Chaining the user's proxy behind the tunnel: not possible with wireproxy.
   - **Consequences.** One extra process; about 10 MB per ABI; a Linux Go binary on Android (fallback: build with `GOOS=android`); the endpoint lookup leaves the tunnel; QR import is follow-up #<n> (step 9).
   - `docs/adr/0024`: append `## Update (2026-11-26): WireGuard tunnel`, two lines pointing to ADR 0092.
   - `docs/PRD.md` Privacy: add one bullet: an optional built-in WireGuard tunnel (configs imported from files) carries the app's own traffic, switches server when a source refuses, fails closed and stays on the device (ADR 0092).
   - `GLOSSARY.md`: add "WireGuard tunnel".
   - Commit.
2. `Tunnel.kt`:
   - `public data class TunnelRoute(val port: Int?, val user: String = "", val password: String = "")`. KDoc: the SOCKS5 port on 127.0.0.1 with this run's login; `port == null` while the tunnel is on but not up.
   - `public class TunnelDownException(message: String, cause: Throwable? = null) : IOException(message, cause)`.
   - `public interface Tunnel { public val available: Boolean; public val localPort: Int?; public suspend fun start(server: WireGuardConfig): TunnelRoute; public suspend fun switchServer(server: WireGuardConfig): TunnelRoute = start(server); public suspend fun stop() }`. KDoc on each: `start` stops any running server and returns once traffic flows, else throws `TunnelDownException`; `switchServer` may change peers in place in a later implementation.
   - `public sealed interface TunnelState { data object Off; data object Unavailable; data class Connecting(val server: String); data class Up(val server: String); data class Failed(val server: String?, val message: String) }`.
3. `WireGuardConfig.kt`:
   - `public data class WireGuardConfig(val name: String, val privateKey: String, val addresses: List<String>, val dns: List<String>, val mtu: Int?, val peer: WireGuardPeer)` and `public data class WireGuardPeer(val publicKey: String, val presharedKey: String?, val endpointHost: String, val endpointPort: Int, val allowedIps: List<String>, val keepalive: Int?)`.
   - `public enum class ConfigProblem { TOO_LARGE, NO_INTERFACE, NO_PRIVATE_KEY, BAD_KEY, NO_ADDRESS, NO_PEER, MORE_THAN_ONE_PEER, NO_ENDPOINT }` and `public class WireGuardConfigException(public val problem: ConfigProblem) : IllegalArgumentException(problem.name)`.
   - `public fun parseWireGuardConfig(name: String, text: String): WireGuardConfig`:
     - INI per line; `#` and `;` start comments; sections and keys are case-insensitive; a comma list may span repeated keys. At most 16 KiB.
     - Keys must be base64 that decodes to 32 bytes.
     - Keep only the keys above and drop the rest (`PostUp`, `PreDown`, `Table`, `SaveConfig`, `ListenPort`, ...).
     - Endpoint is `host:port` or `[v6]:port`.
     - Defaults: AllowedIPs `0.0.0.0/0, ::/0`; keepalive 25 when absent.
   - `internal fun WireGuardConfig.wireproxyConfig(endpoint: InetAddress, socksPort: Int, user: String, password: String): String` writes `[Interface]` (PrivateKey, Address, DNS, or `1.1.1.1` with a `// why:`, MTU), `[Peer]` (PublicKey, PresharedKey, `Endpoint = <literal>:<port>` with v6 in brackets, AllowedIPs, PersistentKeepalive) and `[Socks5]` (`BindAddress = 127.0.0.1:<port>`, `Username`, `Password`). Check the section and key names against the wireproxy v1.1.3 README.
   - `public fun serverName(fileName: String, taken: Collection<String>): String`: the file name without `.conf`, trimmed, at most 64 chars, made unique with " (2)", " (3)", ....
4. `WireproxyTunnel.kt`: `public class WireproxyTunnel(private val binary: () -> File?, private val workDir: File, private val resolve: (String) -> List<InetAddress> = AppNetwork::lookup) : Tunnel`.
   - `available` = `binary()?.canExecute() == true`.
   - `start`:
     - Stop any running process. Missing binary → `TunnelDownException("WireGuard is not available in this build")`.
     - Resolve the endpoint, IPv4 first, else `TunnelDownException("Cannot find ${host}")`.
     - Pick two free loopback ports (`ServerSocket(0, 1, InetAddress.getLoopbackAddress())`, read `localPort`, close).
     - User `tyba`, password: 18 random bytes, base64url, as in `LoopbackProxy`.
     - Write the rendered config to `File(workDir, "wg-<random>.conf")` with owner-only permissions (`setReadable(false, false); setReadable(true, true)`, the same for writable).
     - Start `ProcessBuilder(command(bin, conf, "127.0.0.1:$infoPort")).redirectErrorStream(true)`. A daemon thread reads the output and keeps the last 40 lines.
     - Wait for ready: poll `http://127.0.0.1:$infoPort/readyz` every 250 ms for up to 15 s with a plain `OkHttpClient.Builder().proxy(Proxy.NO_PROXY).build()`, never `AppNetwork.client`. 200 means up. If the process exits → `TunnelDownException(last line)`; on timeout → destroy it and throw `TunnelDownException("No answer from ${server.name}")`.
     - Delete the config file in `finally`. Register one JVM shutdown hook that destroys the process.
   - `internal fun command(bin: File, conf: File, info: String): List<String> = listOf(bin.path, "-c", conf.path, "-i", info)`. Check `-c` and `-i/--info` (health endpoint with `/readyz`) in `wireproxy --help` of v1.1.3. If `-i` is missing, poll until a SOCKS5 CONNECT to 1.1.1.1:443 through the port succeeds, and record the choice in the ADR.
   - `stop`: `destroy()`, `waitFor(2, SECONDS)`, then `destroyForcibly()`.
5. `BlockSwitch.kt`: `internal class BlockSwitch(private val canSwitch: () -> Boolean, private val switch: () -> Unit, private val threshold: Int = 3, private val codes: Set<Int> = setOf(429, 403)) : Interceptor`.
   - Keep one consecutive-refusal counter per host (`ConcurrentHashMap<String, AtomicInteger>`, key `request.url.host`). A response with a code in `codes` increments it; any other response resets that host.
   - On reaching `threshold` with `canSwitch()`: close the response, clear all counters, call `switch()` (blocking), then retry the request once when `body == null || !body.isOneShot()`, and return that response whatever it is.
   - KDoc and `// why:` cite ADR 0092.
6. `TunnelControl.kt`:
   - Prefs, all `PrefScope.DEVICE`:
     - `public val TunnelOnPref = boolPref("device.net.tunnel", PrefScope.DEVICE, false)`.
     - `public val TunnelServersPref: Pref<List<TunnelServer>>`, key `device.net.tunnel.servers`, JSON via `lenientJson`, with `@Serializable public data class TunnelServer(val name: String, val config: String)` (the imported text).
     - `public val TunnelCurrentPref: Pref<Int>`, key `device.net.tunnel.current`, default 0, encoded with `toString`/`toIntOrNull`.
   - `public class TunnelControl internal constructor(private val library: Library, private val tunnel: Tunnel?)`:
     - `public val state: StateFlow<TunnelState>`: starts `Unavailable` when `tunnel?.available != true`, else `Off`.
     - `public val route: StateFlow<TunnelRoute?>`: null while off; `TunnelRoute(null)` while on but not up.
     - `internal fun start()` launches `run()` in `library.scope`. `run()` collects `combine(pref(TunnelOnPref), pref(TunnelServersPref), pref(TunnelCurrentPref))` distinct:
       - Off, or no servers → `tunnel?.stop()`, `Off`, route null.
       - On and not available → `Unavailable`, route `TunnelRoute(null)`.
       - Else `Connecting(name)` → `tunnel.start(parse(servers[current % size]))` → `Up(name)` with the real route, or `Failed(name, message)` with route `TunnelRoute(null)`.
     - `internal fun awaitSettled(timeoutMillis: Long): Boolean` (blocking): true when Up within the timeout.
     - `internal fun switchAfterBlock()` (blocking, under a Mutex): set `TunnelCurrentPref` to the next index and wait up to 20 s for Up or Failed.
     - `internal val canSwitch: Boolean`: at least 2 servers and state Up.
   - Library functions:
     - `public suspend fun Library.importTunnelServer(fileName: String, text: String): TunnelImport`, with `public sealed interface TunnelImport { data class Added(val name: String); data class Invalid(val problem: ConfigProblem) }`. Parse, then append with `serverName(...)`.
     - `public suspend fun Library.removeTunnelServer(name: String)`: remove it and keep `TunnelCurrentPref` on the same server, or 0. Turn `TunnelOnPref` off when the list becomes empty.
     - Picking a server is `library.set(TunnelCurrentPref, i)`. Don't add a function that only forwards (AGENTS.md, `PrefTest`).
   - Check that `backupSectionOf` (`BackupTables.kt`) returns null for the three keys. It does today because only `device.net.proxy` and `device.relay.` map to NETWORK; don't edit `BackupTables.kt`.
7. Wiring:
   - `Library.kt`: add the constructor param `tunnel: io.gitlab.marcosfariasdev.tyba.core.network.Tunnel? = null` (last), and `public val tunnelControl: TunnelControl by lazy { TunnelControl(this, tunnel) }`.
   - `Network.kt`:
     - `NetworkSettings` gains `val tunnel: TunnelRoute? = null` and `public val routed: Boolean get() = proxy != null || doh != DohProvider.OFF || tunnel != null`.
     - `AppNetwork` gains `@Volatile internal var tunnelHooks: TunnelControl? = null`.
     - `proxy()`: when `settings.tunnel != null`, return `Proxy(SOCKS, InetSocketAddress(InetAddress.getLoopbackAddress(), tunnel.port ?: 1))`. `// why: port 1 has no listener, so a caller that skips the interceptor still fails closed`.
     - The `socksLogin` Authenticator answers the tunnel's login when `requestingPort == tunnel.port`, and otherwise keeps the proxy rule.
     - Add a first interceptor: when the tunnel is on and `port == null`, call `tunnelHooks?.awaitSettled(20_000)`; if it is still down, throw `TunnelDownException(...)` with the state's message.
     - Then add `BlockSwitch(canSwitch = { settings.tunnel?.port != null && tunnelHooks?.canSwitch == true }, switch = { tunnelHooks?.switchAfterBlock() })`.
     - `applyNetwork()` sets `tunnel = TunnelRoute(null)` when `TunnelOnPref` is on and servers exist, so the first request can't leave directly.
     - `watchNetwork()` also combines `tunnelControl.route` (nest `combine`, it already has 5 flows).
   - `LoopbackProxy.kt dialLikeApp`: when `AppNetwork.settings.tunnel?.port == null && tunnel != null`, throw `TunnelDownException`. The SOCKS branch already sends the name unresolved, and the Authenticator supplies the login.
   - `Startup.kt withNetwork()`: `AppNetwork.tunnelHooks = tunnelControl; tunnelControl.start()` before `runBlocking { applyNetwork() }`.
   - Relay (ADR 0037):
     - `SourceRelay.proxySet()` becomes `prefValue(ProxyPref) != null || prefValue(TunnelOnPref)`.
     - `AdmittedPeers`: the relay `offer` combine adds `library.pref(TunnelOnPref)` and offers only when it is off, and `serveTunnel`'s `proxySet` also checks it. Update the `// why:` lines.
   - `ProxyBridge.url()`: `if (!AppNetwork.settings.routed) null else address()`.
   - Commit.
8. Tests (`core/src/commonTest/kotlin/network/`, run through `:core:jvmTest`; reset with `@AfterTest fun reset() { AppNetwork.apply(NetworkSettings()); AppNetwork.tunnelHooks = null }`). Use made-up keys such as base64 of 32 zero bytes (`AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=`).
   - `testing/src/commonMain/kotlin/FakeTunnel.kt`: `public class FakeTunnel(override val available: Boolean = true) : Tunnel` that records started server names, can be told to fail the next start, and returns `TunnelRoute(<given port>)`.
   - `WireGuardConfigTest`:
     - A provider-style file parses.
     - `PostUp` is dropped.
     - Each `ConfigProblem` case is detected.
     - The rendered config holds the `[Socks5]` section, the endpoint literal (v6 in brackets) and the default DNS.
     - `serverName` makes names unique.
   - `BlockSwitchTest`: a local `ServerSocket` HTTP server answers a scripted list of codes, and an `OkHttpClient` carries only `BlockSwitch`.
     - 429, 429, 429 → `switch` called once and the retried 4th request returns 200.
     - 429, 200, 429, 429 → no switch.
     - 403 counts and 503 doesn't.
     - `localhost` and `127.0.0.1` count as two hosts.
     - With `canSwitch = false`, nothing is retried.
   - `TunnelRouteTest` (copy the SOCKS5 fake from `ProxyAuthTest.socksProxy`, which is private there):
     - `AppNetwork.apply(NetworkSettings(tunnel = TunnelRoute(port, "tyba", "pw")))`: the fake sees the login and the unresolved name.
     - With a proxy also set, the tunnel wins.
     - `TunnelRoute(null)` → `TunnelDownException`, and a second local server sees no connection.
     - `dialLikeApp` fails closed the same way.
   - `TunnelControlTest`: `Library(testDatabase(), tunnel = FakeTunnel())`, `tunnelControl.start()`.
     - Import two servers, turn on → `Up(first)`.
     - `switchAfterBlock()` → `Up(second)`, then back to the first (round robin).
     - A failing start → `Failed` and `route.port == null`.
     - Removing the current server keeps the index valid.
     - `tunnel = null` → `Unavailable`.
     - `backupSectionOf(key) == null` for all three keys.
     - An invalid import returns `Invalid(problem)` and stores nothing.
   - `PrefRegistry.kt`: add `TunnelOnPref, TunnelServersPref, TunnelCurrentPref` to `AllPrefs` (and the imports).
   - `ProxyBridgeTest`: `url()` is non-null while only `tunnel` is set.
   - Commit.
9. File the follow-up: `mstack issue new feature "Import WireGuard configs from a QR code" --body "Follow-up of #211 (ADR 0092). Settings > Network imports configs from files only. Add a QR scan of a wg-quick config on Android with the existing pairing scanner (CameraX + ZXing, ADR 0034), parsed with parseWireGuardConfig; desktop can decode a QR image file."`. Write the new issue number into ADR 0092 Consequences. Commit (`Refs #211`; #211 closes in 003.2).

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.network.*'
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*PrefTest*' --tests '*BackupSectionsTest*' --tests '*BackupTablesTest*' --tests '*SourceRelayTest*' --tests '*AdmittedPeersTest*' --tests 'io.gitlab.marcosfariasdev.tyba.core.sync.TunnelTest'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:test --tests '*ProxyBridgeTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test -f docs/adr/0092-wireguard-tunnel.md
```

## Risks
- `AppNetwork` is a process-wide object, and `tunnelHooks` is set only by `withNetwork` (production `openLibrary`). Tests set and clear it themselves.
- "Same source" in grill Q2 is counted per request host at the network layer, which doesn't know the extension; the ADR says so.
- Blocking inside OkHttp interceptors (`awaitSettled`, `switchAfterBlock`) holds a dispatcher thread for up to 20 s; that is acceptable for this.
- wireproxy flag names and config keys must be checked against v1.1.3 (step 4).
- Requests already in flight during a switch fail. They are not retried apart from the one that triggered the switch.
