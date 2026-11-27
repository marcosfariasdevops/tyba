---
id: 001.5
title: AppNetwork client that never uses the tunnel (proxy and DoH only)
wave: 001
depends_on: []
---

## Goal
Issue #255 (grill Q3, ADR 0094). Adding a provider (Mullvad account calls and the first relay list fetch) must go outside the WireGuard tunnel but still through the proxy and DNS-over-HTTPS settings. Add a second OkHttp client and a Ktor client on it.

## Scope
In: `Network.kt` (the `AppNetwork` object and a top-level Ktor client), a new test.
Not in: who calls it (002.1), `TunnelControl`.

## Files
- `sharedLogic/src/commonMain/kotlin/network/Network.kt`
- `sharedLogic/src/commonTest/kotlin/network/OutsideTunnelTest.kt` (new)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`; KDoc on public and internal API (`explicitApi()`). Read ADR 0024 and 0092. Tests: no mocks and no internet; use a local `ServerSocket` as `TunnelRouteTest.kt` does. Reset with `AppNetwork.apply(NetworkSettings())` and `AppNetwork.tunnelHooks = null` in `@AfterTest`.

1. In `object AppNetwork` (`sharedLogic/src/commonMain/kotlin/network/Network.kt`):
   - Extract the existing `proxyAuthenticator` lambda and the fail-closed auth interceptor (the one that turns a 407 or a SOCKS login failure into `ProxyAuthException`) into private vals, so both clients use them. `client` keeps its behaviour exactly.
   - Add `public fun proxyOutsideTunnel(): Proxy?`: the proxy from `settings.proxy` as `proxy()` builds it today, ignoring `settings.tunnel`.
   - Add a second `ProxySelector` that returns `listOf(proxyOutsideTunnel() ?: Proxy.NO_PROXY)`, with the same empty `connectFailed` (fail closed, no direct fallback).
   - Add `public val outsideTunnel: OkHttpClient`, built from `OkHttpClient.Builder()` (not `client.newBuilder()`, which would carry the tunnel interceptors). It has the new selector, the shared `proxyAuthenticator`, the auth interceptor and `.dns { host -> lookup(host) }`, and no `ensureTunnel` and no `BlockSwitch`. KDoc: "For the few requests that must not use the WireGuard tunnel: adding a provider and its first server list (ADR 0094). The proxy and DoH still apply."
   - Change `socksLogin` so that it answers with the tunnel's login when the asker is SOCKS5 on the tunnel's port, and otherwise falls through to the proxy check. Today it returns null for any non-tunnel port while a tunnel is set, which would break a SOCKS proxy with a login on `outsideTunnel`.
   - In `apply(next)`, also call `outsideTunnel.connectionPool.evictAll()`.
   - Commit.
2. Below `appHttpClient`, add:
```kotlin
/** A Ktor client on [AppNetwork.outsideTunnel], with a 30 s request timeout; never through the tunnel (ADR 0094). */
public val outsideTunnelHttp: HttpClient by lazy {
    HttpClient(OkHttp) { engine { preconfigured = AppNetwork.outsideTunnel }; install(HttpTimeout) { requestTimeoutMillis = 30_000 } }
}
```
(`io.ktor.client.plugins.HttpTimeout` is in ktor-client-core.) Commit.
3. `OutsideTunnelTest.kt`:
   - With `AppNetwork.apply(NetworkSettings(tunnel = TunnelRoute(null)))` (tunnel on but down) and no hooks, a GET through `AppNetwork.client` to a local HTTP `ServerSocket` (`http://127.0.0.1:<port>/`) fails with `TunnelDownException`. The same GET through `AppNetwork.outsideTunnel` returns "ok".
   - With `NetworkSettings(proxy = ProxySetting(ProxyType.HTTP, "127.0.0.1", <port of a local fake HTTP proxy>), tunnel = TunnelRoute(null))`, a GET through `outsideTunnel` reaches the fake proxy (it sees an absolute-form request line `GET http://example.invalid/`, and the test answers "ok"). This shows the proxy applies and the tunnel does not.
   - `proxyOutsideTunnel()` is null with only a tunnel set.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OutsideTunnelTest' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRouteTest' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyAuthTest' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkTest'
```

## Risks
- `AppNetwork` is a process-wide object; other tests change `settings`. Always reset in `@AfterTest`.
- The `ensureTunnel` interceptor throws when `tunnelHooks` is null and the tunnel port is null; that is what the first test relies on.
