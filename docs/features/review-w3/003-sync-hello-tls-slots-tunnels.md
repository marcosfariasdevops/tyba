---
id: 003.1
title: "Sync hardening: name-only hello before membership, TLS 1.3 only (Android 10 minimum), unadmitted slots per address, tunnels closed with their peer"
wave: 003
depends_on: [001.3, 002.1]
---

## Goal
Second and last part of Forgejo issue #368 (the last commit message ends with `Closes #368`; plan 001.3 did the pair-link prompt). Files under `sharedLogic/src/commonMain/kotlin/sync/`; line numbers are from `dev` before this batch and have moved after plan 002.1:
1. **Hello says too much.** `SyncService.handleConnection` (about lines 590-592) builds `Message.Hello(name(), DB_VERSION, pairing, app = library.syncHost.appVersion, platform = library.syncHost.description)` and `greet` (`SyncSession.kt` about line 75) sends it to any TLS client, before it is known whether the other side is a group member. ADR 0028 promises that a device outside the group learns the name and nothing else.
2. **TLS 1.2 is accepted.** `syncTls` (`Identity.kt` about line 76) is `SSLContext.getInstance("TLS")` with the platform's default protocols; ADR 0028 says mutual TLS 1.3.
3. **Four slots for the whole LAN.** `MAX_UNADMITTED = 4` (`SyncService.kt` about line 124) is shared by every source, and `acceptLoop` (about line 449) closes a new connection when it is full, so any host on the network can hold all four with silent connections and keep the user's own devices out.
4. **Tunnels outlive their peer.** `tunnelSockets` is one set (about line 223); removing a device or turning the relay off leaves that peer's tunnels open until they end on their own.

**User decision (TLS):** Android 8 and 9 (API 26-28) have no TLS 1.3 in the platform provider. Instead of a fallback provider, the app's Android minimum goes from API 26 to **API 29 (Android 10)**, every sync socket enables only `TLSv1.3`, and every version check that API 29 makes obsolete is removed (Android Lint's `ObsoleteSdkInt` must stay at zero findings, ADR 0099/0109). No new dependency.

## Scope
In scope: the four bullets; `minSdk` 29 and the code and docs it makes obsolete; tests; the new ADR 0112 and the ADR index.
Not in scope: the pair-link prompt (001.3); session lifecycle (002.1, whose `forgetDevice` cleanup this plan extends); synced extension rows (003.2, which touches only `SyncStore.kt`, `SyncStoreTest.kt` and ADR 0028, none of the files below). Checks against API 31 or 33 stay: they are still needed at API 29.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncService.kt`
- `sharedLogic/src/commonMain/kotlin/sync/Identity.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncServiceTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/TunnelTest.kt`
- `gradle/libs.versions.toml`
- `baselineprofile/build.gradle.kts`
- `androidApp/src/main/kotlin/download/DownloadWorker.kt`
- `androidApp/src/main/kotlin/download/AndroidDownloadHost.kt`
- `androidApp/src/main/kotlin/player/AndroidPlayerPlatform.kt`
- `androidApp/src/main/kotlin/reach/SyncKeepAliveService.kt`
- `androidApp/src/main/kotlin/lock/AndroidOsAuth.kt`
- `docs/PRD.md`
- `README.md`
- `README.pt-BR.md`
- `README.zh-CN.md`
- `docs/player-checklist.md`
- `docs/adr/0017-app-lock-gates-ui.md`
- `docs/adr/0099-zero-findings-every-standard-rule.md`
- `docs/adr/0102-sync-on-battery.md`
- `new: docs/adr/0112-android-10-minimum-for-tls-1-3-sync.md`
- `docs/adr/README.md`

## Steps
Commit per step (`fix(sync): ...`, `build(android): ...`, `refactor(android): ...`, `test(sync): ...`, `docs: ...`); `./gradlew spotlessApply` before each commit. Only `why:` comments; KDoc on new API. No mocks; no real-time sleeps in new tests (wait on `status`/`boundPort` flows, or socket reads under a guard timeout; never `delay` for absence).

1. Tests first (red), in `SyncServiceTest` (it has `stranger(to, identity)`, a TLS client the node has never seen):
   - `aStrangersHelloCarriesOnlyTheName`: node B with `SyncHost(deviceName = "B", description = "Android 16 · Pixel", appVersion = "1.2.3")`; `stranger(b)` reads the first frame (`SocketChannel(socket).receive()`): a `Message.Hello` with `name == "B"`, `app == null`, `platform == null`. The existing `aPeersDetailsArriveWithItsConnectionAndStayAfter` must still pass (a member still gets app and platform).
   - `onlyTls13IsAccepted`: a client socket from `syncTls(DeviceIdentity.generate())` with `enabledProtocols = arrayOf("TLSv1.2")` fails `startHandshake()` against a started node (`assertFails`); one with `TLSv1.3` succeeds and its `session.protocol == "TLSv1.3"`.
   - Replace `connectionsBeyondTheUnadmittedLimitAreClosed` with `aFullAddressLosesItsOldestSilentConnection`: open `MAX_UNADMITTED_PER_HOST` silent `stranger(b)` connections from 127.0.0.1, then one more: the new one gets B's hello (it is served) and the oldest one is closed by B (its `inputStream.read()` returns -1 or throws a non-timeout `IOException`). `idleConnectionsDoNotHoldOffPairing` must keep passing (pairing from the same address evicts an idle one).
   - In `TunnelTest` (it has the relay harness with a local target server): `removingAPeerClosesItsTunnels` (an open tunnel from A through B; `b.sync.remove(a.id())` closes it: reading the tunnel's upstream on A returns -1 or throws) and `turningTheRelayOffClosesItsTunnels` (`b.library.set(RelayOnPref, false)` closes it).
2. TLS (`Identity.kt`): `syncTls` uses `SSLContext.getInstance("TLSv1.3")`. Add `internal fun SSLContext.syncServerSocket(port: Int): SSLServerSocket` and `internal fun SSLContext.syncSocket(): SSLSocket` that create the socket and set `enabledProtocols = arrayOf("TLSv1.3")` (`why:` ADR 0028 promises TLS 1.3; a peer offering only 1.2 is refused). Use them at every place `SyncService` creates a sync socket: the server socket in `start()` (both the fixed port and the port-0 fallback), `probe`, and `connect`. Update the KDoc of `syncTls`.
3. Hello (bullet 1): in `handleConnection`, `val member = dao.device(c.peerId) != null` is known right after the handshake (the certificate gives the id). Send `app` and `platform` only when the peer is a member; otherwise `Message.Hello(name(), DB_VERSION, pairing = ...)` with both null. Pairing hellos therefore carry the name only; the first session after pairing carries the details (it is a member then).
4. Slots (bullet 3): replace the `AtomicInteger unadmitted` with a small structure keyed by the remote address (`socket.inetAddress.hostAddress`): `MAX_UNADMITTED_PER_HOST = 4` and an overall `MAX_UNADMITTED = 16`. A new connection from an address that holds 4 unadmitted connections evicts (closes) that address's oldest one; a new connection when 16 are held evicts the oldest overall. A connection leaves the structure when it is admitted or closed (the existing `onAdmitted` hook of `Connection`). Make it thread-safe (`synchronized` on one lock is fine). Update the `why:` comment at `GREETING_TIMEOUT_MILLIS`.
5. Tunnels (bullet 4): `tunnelSockets` becomes `ConcurrentHashMap<String, MutableSet<SSLSocket>>` by peer id (`relay` adds under `c.peerId` and removes in `finally`). `stop()` closes all. The `forgetDevice(id)` cleanup added by plan 002.1 also closes that peer's tunnel sockets. In `start()`'s running scope, collect `library.pref(RelayOnPref)` (and `library.syncHost.relayAllowed`) and close every tunnel socket when the relay turns off or is no longer allowed.
6. Android minimum: `gradle/libs.versions.toml` `android-minSdk = "29"` (the `tyba.kmp.library` and `tyba.android.application` convention plugins read it); `baselineprofile/build.gradle.kts` `minSdk = 28` -> `29`.
7. Remove what API 29 makes obsolete (every module: `grep -rn "SDK_INT\|VERSION_CODES\|@RequiresApi\|@TargetApi\|tools:targetApi" androidApp sharedLogic sharedUI extension-api baselineprofile`, and look for `res/*-v2[0-8]` folders; on `dev` before this batch there were none, and none of `@RequiresApi`/`@TargetApi`). Known sites; keep the `>= 31` and `>= 33` checks:
   - `androidApp/src/main/kotlin/download/DownloadWorker.kt` (about line 65): always `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC`.
   - `androidApp/src/main/kotlin/download/AndroidDownloadHost.kt` (about line 78): the `>= 28` block always runs.
   - `androidApp/src/main/kotlin/player/AndroidPlayerPlatform.kt` (about line 161): the MediaStore branch always runs; delete the pre-Android-10 `else` with its `shortcut:` comment.
   - `androidApp/src/main/kotlin/reach/SyncKeepAliveService.kt`: `startForeground(ID, notification, FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)` always (about line 62); `acquireWifiLock` returns at once from API 29 (about line 108), so delete it, the `wifi` field, its release and the `WifiManager.WIFI_MODE_FULL` suppression. Keep the multicast lock. Keep `WAKE_LOCK` in the manifest unless Android Lint reports it unused.
   - `androidApp/src/main/kotlin/lock/AndroidOsAuth.kt`: delete the `< P` `KeyguardManager.createConfirmDeviceCredentialIntent` branch (about line 48) and whatever only it used (the `confirm` launcher and `keyguard`, if nothing else reads them); `authenticators(sdk)` becomes `if (sdk == Build.VERSION_CODES.Q) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_STRONG or DEVICE_CREDENTIAL` and its KDoc says API 29 only.
   - `TybaApp.kt` only prints `SDK_INT` in crash reports: keep it.
8. Docs that state the minimum or describe the removed branches:
   - `docs/PRD.md` (about line 19) "Android 8+ (API 26)" -> "Android 10+ (API 29)"; `README.md`, `README.pt-BR.md`, `README.zh-CN.md` (about line 19) "Android 8+" -> "Android 10+".
   - `docs/player-checklist.md` (about line 97) "on API 26-27, 28-29 and 30+" -> "on API 29 and 30+".
   - `docs/adr/0017-app-lock-gates-ui.md`: the decision bullet becomes "on API 29 ... `BIOMETRIC_WEAK | DEVICE_CREDENTIAL`; every other level ... STRONG", drop the API 26-27 KeyguardManager sentence; consequence "On Android 8–12" -> "On Android 10–12"; append `## Amendment (2026-11-28): Android 10 minimum` pointing at ADR 0112.
   - `docs/adr/0099-zero-findings-every-standard-rule.md` (about line 16) "minSdk 26" -> "minSdk 29".
   - `docs/adr/0102-sync-on-battery.md` (about line 11): "no Wi-Fi lock on Android 10+ ...; `WIFI_MODE_FULL` before that" -> "no Wi-Fi lock (it does nothing in the background on Android 10+, the minimum)". (Plan 002.1 appended an amendment to this file in wave 002; edit only this bullet.)
   - Search once more (`grep -rn "API 2[0-8]\|Android [89]\b\|minSdk" docs README*.md ARCHITECTURE.md .claude/skills`, leaving out `docs/features/`) and fix any other statement of the old minimum.
9. ADR: create `new: docs/adr/0112-android-10-minimum-for-tls-1-3-sync.md`, `# 0112: Android 10 minimum for TLS 1.3 sync`, Status accepted 2026-11-28, Amends 0028 (and 0017, 0102), Issue #368. Context: ADR 0028 says mutual TLS 1.3 but the sync sockets accepted 1.2; Android 8 and 9 have no TLS 1.3 in the platform provider. Decision: the Android minimum is API 29 (Android 10); every sync socket enables only TLSv1.3; the version checks API 29 makes obsolete are gone; also in this change, a hello before membership is known carries the name only, and unadmitted connections are capped per address (4) and overall (16), the oldest evicted. Alternatives: BouncyCastle's JSSE provider on Android 8 and 9 (a second TLS stack, about 1.5 MB, only exercised on old devices); keeping TLS 1.2 for them (a weaker protocol for every pair). Consequences: Android 8 and 9 devices get no more updates; the lock prompt and screenshot paths lose their old-Android branches; every device must update for the TLS change to apply between them. Then run `sh scripts/check/adr-index.sh > docs/adr/README.md` and commit both.
10. Last commit body ends with `Closes #368`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncServiceTest' --tests '*sync.TunnelTest' --tests '*sync.HandoffTest' --tests '*sync.ConnectionCheckTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :androidApp:detekt
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1800 flock /tmp/tyba-gradle.lock ./gradlew :androidApp:lint :sharedLogic:lintAndroidMain :sharedUI:lintAndroidMain :extension-api:lintAndroidMain
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :baselineprofile:compileNonMinifiedReleaseKotlin
grep -q 'android-minSdk = "29"' gradle/libs.versions.toml
grep -q 'TLSv1.3' sharedLogic/src/commonMain/kotlin/sync/Identity.kt
! grep -rnE 'SDK_INT (>=|<) ?(2[0-9]|Build\.VERSION_CODES\.(O|O_MR1|P|Q))\b' androidApp/src sharedLogic/src sharedUI/src
sh scripts/check/docs.sh
```

## Risks
- Raising `minSdk` drops Android 8 and 9 users; that is the user's decision. Say it in the PR body and the release notes come from the commit (`build(android)!:` or a `BREAKING CHANGE:` footer if the release script in `scripts/release` treats it as such; check it before choosing).
- Android Lint may report other findings once `minSdk` changes (for example `ObsoleteSdkInt` on a resource or a manifest attribute); fix them in this plan, never with a baseline.
- `:sharedUI:lintAndroidMain` and `:extension-api:lintAndroidMain` are run because the `minSdk` change applies to them; if a task name differs, use the module's lint task from `./gradlew :<module>:tasks --group verification`.
- `TunnelTest.kt:239` and `SyncServiceTest.stranger` create client sockets with `socketFactory.createSocket(host, port)`; those negotiate 1.3 against the 1.3-only server and keep working. Plan 004.2 later edits `TunnelTest`; keep new tests event-driven.
- Eviction by address treats every device behind one NAT address as one source; four silent connections per address is still enough for a real device that dials and pairs at once.
