---
id: 003.1
title: "Sync hardening: name-only hello before membership, TLS 1.3 only, unadmitted slots per address, tunnels closed with their peer"
wave: 003
depends_on: [001.3, 002.1]
---

## Goal
Second and last part of Forgejo issue #368 (the last commit message ends with `Closes #368`; plan 001.3 did the pair-link prompt). Files under `sharedLogic/src/commonMain/kotlin/sync/`; line numbers are from `dev` before this batch and have moved after plan 002.1:
1. **Hello says too much.** `SyncService.handleConnection` (about lines 590-592) builds `Message.Hello(name(), DB_VERSION, pairing, app = library.syncHost.appVersion, platform = library.syncHost.description)` and `greet` (`SyncSession.kt` about line 75) sends it to any TLS client, before it is known whether the other side is a group member. ADR 0028 promises that a device outside the group learns the name and nothing else.
2. **TLS 1.2 is accepted.** `syncTls` (`Identity.kt` about line 76) is `SSLContext.getInstance("TLS")` with the platform's default protocols; ADR 0028 says mutual TLS 1.3.
3. **Four slots for the whole LAN.** `MAX_UNADMITTED = 4` (`SyncService.kt` about line 124) is shared by every source, and `acceptLoop` (about line 449) closes a new connection when it is full, so any host on the network can hold all four with silent connections and keep the user's own devices out.
4. **Tunnels outlive their peer.** `tunnelSockets` is one set (about line 223); removing a device or turning the relay off leaves that peer's tunnels open until they end on their own.

## Scope
In scope: the four bullets, tests, a new ADR for the TLS provider choice, the ADR index.
Not in scope: the pair-link prompt (001.3); session lifecycle (002.1, whose `forgetDevice` cleanup this plan extends).

Decision taken by the planner (flag it to the user in the PR): Android 8 and 9 (API 26-28, `minSdk` is 26) have no TLS 1.3 in the platform provider, so "TLS 1.3 only" would cut them off. This plan uses the platform provider where it offers TLS 1.3 (the JDK of the desktop, Android 10+) and BouncyCastle's JSSE provider (`org.bouncycastle:bctls-jdk18on`, same project and version as the `bcprov`/`bcpkix` already used, MIT licence) where it does not. Every sync socket then enables only `TLSv1.3`.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncService.kt`
- `sharedLogic/src/commonMain/kotlin/sync/Identity.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncServiceTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/TunnelTest.kt`
- `gradle/libs.versions.toml`
- `sharedLogic/build.gradle.kts`
- `androidApp/build.gradle.kts`
- `new: androidApp/proguard-rules.pro`
- `new: docs/adr/0112-sync-tls-1-3-everywhere.md`
- `docs/adr/README.md`

## Steps
Commit per step (`fix(sync): ...`, `build: ...`, `test(sync): ...`, `docs(adr): ...`); `./gradlew spotlessApply` before each commit. Only `why:` comments; KDoc on new API. No mocks; no real-time sleeps in new tests (wait on `status`/`boundPort` flows or socket reads with a timeout as a guard, never `delay` for absence).

1. Tests first (red), in `SyncServiceTest` (it has `stranger(to, identity)`, a TLS client the node has never seen):
   - `aStrangersHelloCarriesOnlyTheName`: node B with `SyncHost(deviceName = "B", description = "Android 16 · Pixel", appVersion = "1.2.3")`; `stranger(b)` reads the first frame (`SocketChannel(socket).receive()`): a `Message.Hello` with `name == "B"`, `app == null`, `platform == null`. The existing `aPeersDetailsArriveWithItsConnectionAndStayAfter` must still pass (a member still gets app and platform).
   - `onlyTls13IsAccepted`: a client socket from `syncTls(DeviceIdentity.generate())` with `enabledProtocols = arrayOf("TLSv1.2")` fails `startHandshake()` against a started node (`assertFails`); one with `TLSv1.3` succeeds.
   - `theBouncyCastleProviderSpeaksTls13`: the provider fallback works on the JVM: `syncTls(identity, provider = <the BC JSSE provider>)` on both ends completes a handshake on loopback with `session.protocol == "TLSv1.3"` (use a local `SSLServerSocket` from that context on port 0 and a client from it; both with `needClientAuth`/the device certificate as `SyncService` does).
   - Replace `connectionsBeyondTheUnadmittedLimitAreClosed` with `aFullAddressLosesItsOldestSilentConnection`: open `MAX_UNADMITTED_PER_HOST` silent `stranger(b)` connections from 127.0.0.1, then one more: the new one gets B's hello (it is served) and the oldest one is closed by B (its `inputStream.read()` returns -1 or throws a non-timeout `IOException`). `idleConnectionsDoNotHoldOffPairing` must keep passing (pairing from the same address evicts an idle one).
   - In `TunnelTest` (it has the relay harness with a local target server): `removingAPeerClosesItsTunnels` (an open tunnel from A through B; `b.sync.remove(a.id())` closes it: reading the tunnel's upstream on A returns -1 or throws) and `turningTheRelayOffClosesItsTunnels` (`b.library.set(RelayOnPref, false)` closes it).
2. TLS (`Identity.kt`): `internal fun syncTls(identity: DeviceIdentity, provider: java.security.Provider? = tls13Provider()): SSLContext` uses `SSLContext.getInstance("TLSv1.3", provider)` (or without provider when null) and a `KeyManagerFactory` of the same provider (`KeyManagerFactory.getInstance("PKIX", provider)` for BCJSSE, the default algorithm otherwise). `internal fun tls13Provider(): Provider?` returns null when the platform's `SSLContext.getInstance("TLSv1.3")` exists and its `supportedSSLParameters.protocols` contain `TLSv1.3`, else `org.bouncycastle.jsse.provider.BouncyCastleJsseProvider()` (cache it in a `lazy`). Add `internal fun SSLContext.syncServerSocket(port: Int): SSLServerSocket` and `internal fun SSLContext.syncSocket(): SSLSocket` that create the socket and set `enabledProtocols = arrayOf("TLSv1.3")` (`why:` ADR 0028 promises TLS 1.3; a peer offering only 1.2 is refused). Use them at every place `SyncService` creates a sync socket: the server socket in `start()` (both the fixed port and the port-0 fallback), `probe`, and `connect`.
3. Dependency: `gradle/libs.versions.toml` gets `bouncycastle-tls = { module = "org.bouncycastle:bctls-jdk18on", version.ref = "bouncycastle" }`; `sharedLogic/build.gradle.kts` `commonMain.dependencies` adds `implementation(libs.bouncycastle.tls)`. The desktop ProGuard config already keeps `org.bouncycastle.**`. Android release builds use R8 with no rules file: add `new: androidApp/proguard-rules.pro` with `-keep class org.bouncycastle.jsse.** { *; }` and `-keep class org.bouncycastle.tls.** { *; }` (each with a `# why:` line) and point `buildTypes.release` at it (`proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")`), so the provider found only on Android 8 and 9 is not stripped.
4. Hello (bullet 1): in `handleConnection`, `val member = dao.device(c.peerId) != null` is known right after the handshake (the certificate gives the id). Send `app` and `platform` only when the peer is a member; otherwise `Message.Hello(name(), DB_VERSION, pairing = ...)` with both null. Pairing hellos therefore carry the name only; the first session after pairing carries the details (it is a member then).
5. Slots (bullet 3): replace the `AtomicInteger unadmitted` with a small structure keyed by the remote address (`socket.inetAddress.hostAddress`): `MAX_UNADMITTED_PER_HOST = 4` and an overall `MAX_UNADMITTED = 16`. A new connection from an address that holds 4 unadmitted connections evicts (closes) that address's oldest one; a new connection when 16 are held evicts the oldest overall. A connection leaves the structure when it is admitted or closed (the existing `onAdmitted` hook of `Connection`). Make it thread-safe (`synchronized` on one lock is fine; the accept loop is one coroutine). Update the `why:` comment at `GREETING_TIMEOUT_MILLIS`.
6. Tunnels (bullet 4): `tunnelSockets` becomes `ConcurrentHashMap<String, MutableSet<SSLSocket>>` by peer id (`relay` adds under `c.peerId` and removes in `finally`). `stop()` closes all. The `forgetDevice(id)` cleanup added by plan 002.1 also closes that peer's tunnel sockets. In `start()`'s running scope, collect `library.pref(RelayOnPref)` (and `library.syncHost.relayAllowed`) and close every tunnel socket when the relay turns off or is no longer allowed.
7. ADR: create `new: docs/adr/0112-sync-tls-1-3-everywhere.md`, `# 0112: Sync uses TLS 1.3 only, through BouncyCastle where the platform lacks it`, Status accepted 2026-11-28, Amends 0028, Issue #368. Context: ADR 0028 says mutual TLS 1.3 but the sockets allowed 1.2; Android 8 and 9 have no TLS 1.3 in the platform. Decision: every sync socket enables only TLSv1.3; the platform provider where it has TLS 1.3, BouncyCastle JSSE (`bctls`, same version as `bcprov`) otherwise; a hello before membership is known carries the name only; unadmitted connections are capped per address (4) and overall (16), the oldest evicted. Alternatives: drop Android 8 and 9 from sync; keep 1.2 for them (a downgrade path for everyone). Consequences: about 1.5 MB more in the packages before shrinking; every device must update for the stricter protocol to take effect between them (an older device still offers 1.3 where its platform has it, so only Android 8 and 9 on an older version stop syncing with an updated device). Then run `sh scripts/check/adr-index.sh > docs/adr/README.md` and commit both.
8. Last commit body ends with `Closes #368`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncServiceTest' --tests '*sync.TunnelTest' --tests '*sync.HandoffTest' --tests '*sync.ConnectionCheckTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:lintAndroidMain
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileReleaseKotlin
sh scripts/check/docs.sh
grep -q 'TLSv1.3' sharedLogic/src/commonMain/kotlin/sync/Identity.kt
```

## Risks
- The BouncyCastle path runs only on Android 8 and 9 in production; the JVM test covers the provider, R8 keep rules cover shrinking, but nothing in CI runs it on those Android versions. Say so in the PR so the user can test on such a device.
- `KeyManagerFactory` algorithms differ by provider (`SunX509`/`PKIX`); if BCJSSE refuses the platform's key manager, build the key manager from the BCJSSE provider as step 2 says.
- `TunnelTest.kt:239` and `SyncServiceTest.stranger` create client sockets with `socketFactory.createSocket(host, port)`; those negotiate 1.3 against the 1.3-only server and keep working. Plan 004.2 later edits `TunnelTest`; keep new tests event-driven.
- Eviction by address treats every device behind one NAT address as one source; four silent connections per address is still enough for a real device that dials and pairs at once.
