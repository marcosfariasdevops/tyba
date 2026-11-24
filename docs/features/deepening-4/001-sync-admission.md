---
id: 001.7
title: Pure sync admission decision, and the platform's sync facts as one SyncHost
wave: 001
depends_on: []
---

## Goal
`core/src/commonMain/kotlin/sync/SyncService.kt:486-543` `handle()` interleaves the TLS certificate to device id, the hello and version mismatch, three pairing branches with `pairingBusy.compareAndSet` (`:512-519`), admission and the sessions registry; pairing itself is split out as `runPairing` (`:602-621`). Extract a pure admission decision (facts in, a `Drop | Tunnel | Mismatch | PairingClosedThere | Pair | Reject | Admit` result out) that `SyncService` performs, modelled on `relayDecision` (`AdmittedPeers.kt:19-36`).

Also: the platform facts `Library` receives as mutable hooks after construction and that `SyncService` reads (`syncDiscovery`, `platformDeviceName`, `platformDescription`, `appVersion`, `relayAllowed`, `deviceSyncAllowed`; `Library.kt:76-92`) become one value, `SyncHost`, that the platforms give once to the `Library` constructor, so "set before the lazy `deviceSync` is first used" (`Library.kt:78`) holds by construction.

## Scope
In scope:
- New `core/.../sync/Admission.kt` (the decision) and `core/.../sync/SyncHost.kt` (the platform facts).
- `SyncService.kt`: `handle()` computes the facts, asks the decision, performs it; defaults for `discovery`/`platformName` come from `library.syncHost`; the hello reads `library.syncHost`.
- `Library.kt`: constructor parameter `syncHost: SyncHost = SyncHost()`; the six hooks go.
- Call sites: `AdmittedPeers.kt:60,96`, `Startup.kt:76`, both `OpenLibrary.kt`, `desktopApp/.../Main.kt:86`, `androidApp/.../MainActivity.kt:124,133`, `AndroidDownloads.kt:33`, `AndroidUploads.kt:110`, `DevicesSettings.kt:137,217`, `testing/.../TestLibrary.kt`, and the tests that set the hooks.

Frozen (grill decision 2): the sync wire protocol, `SYNC_PROTOCOL`, every `Message` and `BYE_*` string, the order of frames, the pairing exchange (`Pairing.kt`), `DB_VERSION`, the stored prefs (`device.sync.*`). Behaviour is unchanged: the same Bye for the same case, the same pairing states, the same records.

Not in scope: `AdmittedPeers` logic (only its two `relayAllowed` reads change), `relayDecision`, `PeerRecords`, `SyncSession.kt` (`greet` and `Greeting` stay), `Pairing.kt`. Sibling files: `core/.../diagnostics/*` (001.6; leave `Diagnostics.watchPlayback(controller, ...)` at `Main.kt:91` and `MainActivity.kt:68` exactly as they are, 002.1 changes them), `core/.../player/*` (001.3), `core/.../library/SourceCache.kt`, `Subscriptions.kt` (001.1), `SettingsScreen.kt` (001.4).

## Files
- `core/src/commonMain/kotlin/sync/Admission.kt`
- `core/src/commonMain/kotlin/sync/SyncHost.kt`
- `core/src/commonMain/kotlin/sync/SyncService.kt`
- `core/src/commonMain/kotlin/sync/AdmittedPeers.kt`
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonMain/kotlin/library/Startup.kt`
- `core/src/androidMain/kotlin/library/OpenLibrary.kt`
- `core/src/jvmMain/kotlin/library/OpenLibrary.kt`
- `testing/src/commonMain/kotlin/TestLibrary.kt`
- `desktopApp/src/main/kotlin/Main.kt`
- `androidApp/src/main/kotlin/MainActivity.kt`
- `androidApp/src/main/kotlin/download/AndroidDownloads.kt`
- `androidApp/src/main/kotlin/notify/AndroidUploads.kt`
- `ui/src/commonMain/kotlin/DevicesSettings.kt`
- `core/src/commonTest/kotlin/sync/AdmissionTest.kt`
- `core/src/commonTest/kotlin/sync/SyncServiceTest.kt`
- `core/src/commonTest/kotlin/sync/AdmittedPeersTest.kt`
- `core/src/commonTest/kotlin/sync/TunnelTest.kt`
- `core/src/commonTest/kotlin/sync/ReachableTest.kt`
- `core/src/commonTest/kotlin/library/HistoryDevicesTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. `Admission.kt` (package `io.gitlab.marcosfariasdev.tyba.core.sync`), pure:
   ```kotlin
   /** Whether a connection's certificate names a device worth greeting: not this device, and the one dialed when a dial [expect]ed one. */
   internal fun greets(peerId: String, selfId: String, expect: String?): Boolean = peerId != selfId && (expect == null || peerId == expect)

   /** What [SyncService] does with a connection once the greeting is in (ADR 0028, 0030, 0037). */
   internal sealed interface Admission {
       /** Close without a word (a tunnel greeting on a connection this device dialed). */
       data object Drop : Admission
       /** Serve the peer's tunnel request ([Greeting.Tunnel]) under the relay rules. */
       data object Tunnel : Admission
       /** The versions differ: record [problem]; [pairingFailed]: this connection was for pairing, which fails with VERSION. */
       data class Mismatch(val problem: PeerProblem, val pairingFailed: Boolean) : Admission
       /** This device dialed to pair, but the peer is not open for pairing: pairing fails with CLOSED. */
       data object PairingClosedThere : Admission
       /** Run the pairing exchange; [claim]: this device answers and must take the one pairing slot first, else it replies Bye(BYE_PAIRING_CLOSED). */
       data class Pair(val claim: Boolean) : Admission
       /** Reply Bye([reason]) and close. */
       data class Reject(val reason: String) : Admission
       /** A group member: admit, register, run the session. */
       data object Admit : Admission
   }

   /**
    * The admission rules, in order: a tunnel request is served only on an accepted connection; a version mismatch ends it; a connection for
    * pairing (this device dialed with [pairingAsked], or the peer's hello asks) pairs when both sides are open for it; anything else needs a
    * group member ([member]). [pairingOpen]: this device shows its pairing code and no exchange runs.
    */
   internal fun admission(greeting: Greeting, dialed: Boolean, pairingAsked: Boolean, pairingOpen: Boolean, member: Boolean): Admission
   ```
   Rules, ported from `SyncService.kt:499-524`: `Greeting.Tunnel` -> `if (dialed) Drop else Tunnel`; `wantsPairing = if (dialed) pairingAsked else hello.pairing`; `Greeting.Mismatch` -> `Mismatch(problem, pairingFailed = wantsPairing)`; `wantsPairing`: `dialed && !hello.pairing` -> `PairingClosedThere`, `dialed` -> `Pair(claim = false)`, `!pairingOpen` -> `Reject(BYE_PAIRING_CLOSED)`, else `Pair(claim = true)`; `!member` -> `Reject(BYE_NOT_PAIRED)`; else `Admit`.
3. `SyncService.handle` (`:486-543`) becomes: handshake and `c.peerCert`/`c.peerId` as today; `if (!greets(c.peerId, me.id, expect)) return`; `pairingOpen` and the hello as today (`:496-498`); set `c.peerName`/`c.peerHello` from the greeting's hello when it has one; `val member = dao.device(c.peerId) != null` (only when the greeting is not a tunnel); then `when (val a = admission(greeting, c.dialed, pairing, pairingOpen, member))`: `Drop` -> return; `Tunnel` -> `relay(c, greeting.request)`; `Mismatch` -> `if (a.pairingFailed) _pairing.value = PairingState.Failed(PairingFailure.VERSION); records.mismatched(c.peerId, hello, a.problem, address)`; `PairingClosedThere` -> `_pairing.value = PairingState.Failed(PairingFailure.CLOSED)`; `Pair` -> `if (!a.claim) runPairing(c, me, address) else if (!pairingBusy.compareAndSet(false, true)) c.channel.send(Message.Bye(BYE_PAIRING_CLOSED)) else try { runPairing(c, me, address) } finally { pairingBusy.set(false) }`; `Reject` -> `c.channel.send(Message.Bye(a.reason))`; `Admit` -> the admit/register/session block `:525-534` unchanged. Keep the `catch`/`finally` (`:535-542`). The hello (`:497`) reads `library.syncHost.appVersion` and `library.syncHost.description`.
   Constructor (`:166-178`): `discovery: Discovery = library.syncHost.discovery`, `platformName: String = library.syncHost.deviceName` (tests keep passing `platformName`).
4. `SyncHost.kt` (package `io.gitlab.marcosfariasdev.tyba.core.sync`):
   ```kotlin
   /**
    * What the platform tells device sync about itself, given once when the [Library] is made (ADR 0028): how it finds other devices, what
    * they call it, what they show of it, and the two switches the platform flips while the app runs.
    */
   public class SyncHost(
       /** How this platform finds other devices. */
       public val discovery: Discovery = NoDiscovery,
       /** What the other devices call this one until the user names it ([DeviceNamePref]). */
       public val deviceName: String = "tyba",
       /** This device's system as its peers show it, "Android 16 · Google Pixel 8". */
       public val description: String? = null,
       /** This build's version as its peers show it. */
       public val appVersion: String? = null,
   ) {
       // why: the platform sets it (Android: only on an unmetered network, ADR 0037); while false the device offers no relay and refuses tunnels
       public val relayAllowed: MutableStateFlow<Boolean> = MutableStateFlow(true)
       // why: Android turns this off a while after the app leaves the screen, since Doze would cut the connections anyway
       public val deviceSyncAllowed: MutableStateFlow<Boolean> = MutableStateFlow(true)
   }
   ```
5. `Library.kt`: add the last constructor parameter `/** The platform's facts for device sync; read by [deviceSync]. */ public val syncHost: io.gitlab.marcosfariasdev.tyba.core.sync.SyncHost = io.gitlab.marcosfariasdev.tyba.core.sync.SyncHost()`; delete `syncDiscovery`, `platformDeviceName`, `platformDescription`, `appVersion` (`:78-84`), `relayAllowed`, `deviceSyncAllowed` (`:89-92`); `deviceSync` (`:86-88`) becomes `SyncService(this, onApplied = { rematchAfterSync(it) })`. Call sites: `AdmittedPeers.kt:60,96` and `TunnelTest`/`AdmittedPeersTest` -> `library.syncHost.relayAllowed`; `Startup.kt:76`, `ReachableTest.kt:33`, `MainActivity.kt:124,133`, `AndroidUploads.kt:110` -> `syncHost.deviceSyncAllowed`; `AndroidDownloads.kt:33` and `DevicesSettings.kt:217` -> `syncHost.relayAllowed`; `DevicesSettings.kt:137` -> `library.syncHost.deviceName`.
6. Platforms give the host once:
   - `core/src/androidMain/.../OpenLibrary.kt:13-22`: `Library(db, cacheDir = app.cacheDir, syncHost = SyncHost(androidDiscovery(app), <device_name or Build.MODEL>, "Android ...", <versionName>))` then `.withNetwork().also { trackMetered(app, it) }`. Same expressions as today.
   - `core/src/jvmMain/.../OpenLibrary.kt`: `public fun openLibrary(dataDir: File, appVersion: String? = null): Library` with `syncHost = SyncHost(MdnsDiscovery(), hostName(), desktopPlatform(), appVersion)`.
   - `desktopApp/src/main/kotlin/Main.kt:85-86`: `val library = openLibrary(desktopDataDir(), appVersion = runBlocking { appVersion() })` and delete `scope.launch { library.appVersion = appVersion() }`. Do not touch `:91` or anything else in the file.
   - `testing/src/commonMain/kotlin/TestLibrary.kt`: add `syncHost: SyncHost = SyncHost()` as the last parameter of `testLibrary` and pass it to `Library`.
7. Tests.
   - New `AdmissionTest.kt`: `greetsOnlyAnotherAndTheExpectedDevice` (self -> false; expected mismatch -> false; null expect -> true). `decisionTable`: one table over `admission` covering: tunnel greeting accepted -> Tunnel, dialed -> Drop; mismatch with and without pairing (dialed+asked, accepted+hello.pairing) -> Mismatch(problem, pairingFailed); dialed+asked with peer not pairing -> PairingClosedThere; dialed+asked with peer pairing -> Pair(false); accepted, hello.pairing, pairing closed -> Reject(BYE_PAIRING_CLOSED); accepted, hello.pairing, open -> Pair(true); not pairing, not member -> Reject(BYE_NOT_PAIRED) for dialed and accepted; member -> Admit. Make hellos with `Message.Hello(name, DB_VERSION, pairing = ...)` as `SyncSessionTest` does.
   - `SyncServiceTest.kt`: `Node(name, greetingTimeoutMillis, host: SyncHost = SyncHost(deviceName = name))` builds `testLibrary(clock = { System.currentTimeMillis() }, syncHost = host)`; delete `a.library.platformDeviceName = "Desktop"` (`:106`, the node is "Desktop" already); `aPeersDetailsArriveWithItsConnectionAndStayAfter` makes `b` with `SyncHost(deviceName = "Phone", description = "Android 16 · Google Pixel 8", appVersion = "0.14.2")` instead of `:350-351`. Every existing case must pass unchanged otherwise (they are the behaviour check for `handle`).
   - `HistoryDevicesTest.kt:21-22`: `testLibrary(clock = { 1_000_000 }, syncHost = SyncHost(deviceName = "Desk"))`.
   - `AdmittedPeersTest.kt:111`, `TunnelTest.kt:121`, `ReachableTest.kt:33`: the new paths.
8. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*AdmissionTest*' --tests 'io.gitlab.marcosfariasdev.tyba.core.sync.*' --tests '*HistoryDevicesTest*' --tests '*StartupTest*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test -f core/src/commonMain/kotlin/sync/Admission.kt
test -f core/src/commonMain/kotlin/sync/SyncHost.kt
! grep -rnE '\b(syncDiscovery|platformDeviceName|platformDescription)\b' core/src ui/src desktopApp/src androidApp/src testing/src harness/src
! grep -rnE 'library\.appVersion|lib\.appVersion|it\.appVersion = ' core/src ui/src desktopApp/src androidApp/src testing/src
! grep -rnE '(library|lib|l|it)\.(relayAllowed|deviceSyncAllowed)\b' core/src ui/src androidApp/src testing/src
! grep -n 'pairingBusy.compareAndSet(false, true) ->' core/src/commonMain/kotlin/sync/SyncService.kt
grep -q 'admission(' core/src/commonMain/kotlin/sync/SyncService.kt
grep -q 'Diagnostics.watchPlayback(controller, scope)' desktopApp/src/main/kotlin/Main.kt
```

## Risks
- `handle` is the security edge of device sync: a reordering that reads `member` before the pairing branch must not change what a stranger gets (Bye(BYE_PAIRING_CLOSED) vs Bye(BYE_NOT_PAIRED)); the decision table and `SyncServiceTest` pin each case. `member` costs one DB read even for a pairing connection; it is not used there.
- The desktop now reads the version resource before the library opens (`runBlocking` on a jar resource, milliseconds) instead of shortly after; a peer connecting in the first frames used to see `app = null`.
- `SyncHost`'s two flows are still written by the platform after construction; only the facts the lazy `deviceSync` reads at creation are fixed by construction, which is the ordering the old KDoc asked for.
- `Library`'s constructor gains a defaulted last parameter; `UiShots.kt` and `Journey.kt` build `Library(d, ...)` with named arguments and keep compiling.
- Siblings: 001.6 owns `core/.../diagnostics/*` (leave both `Diagnostics.watchPlayback(controller, ...)` calls as they are); 001.3 owns `core/.../player/*` and the player UI; 001.1 owns `core/.../library/SourceCache.kt`, `Subscriptions.kt`; 001.4 owns `SettingsScreen.kt`. Do not edit them.
