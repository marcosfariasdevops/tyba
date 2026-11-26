---
id: 002.1
title: Network policy and battery saver gate device sync (core and Android)
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Refs #226. Device sync runs only on networks the user's policy allows. Automatic (default): unmetered networks, and over a VPN only members with a manual address. Only these Wi-Fi networks: a list of names, plus VPN when "Also over VPN" is on. Always: as before. Battery saver pauses sync unless the app is on screen. Outside the policy the sync service is stopped. An Android monitor feeds the network facts to core.

## Scope
In scope: prefs and the pure verdict, `SyncHost.network`, `SyncService.dialManualOnly`, gating in `runDeviceSync` and the start-up start, the Android network/power monitor, gating in `SyncKeepAliveService` (paused notification, no locks) and `UploadsWorker`, manifest permissions.
Not in scope: the settings UI and asking for the location permission (003.1).

## Files
- `core/src/commonMain/kotlin/sync/NetworkPolicy.kt` (new)
- `core/src/commonMain/kotlin/sync/SyncHost.kt`
- `core/src/commonMain/kotlin/sync/SyncService.kt`
- `core/src/commonMain/kotlin/library/Startup.kt`
- `core/src/commonTest/kotlin/sync/NetworkPolicyTest.kt` (new)
- `core/src/commonTest/kotlin/sync/ReachableTest.kt`
- `core/src/commonTest/kotlin/library/PrefRegistry.kt`
- `androidApp/src/main/kotlin/reach/SyncNetworkMonitor.kt` (new)
- `androidApp/src/main/kotlin/reach/SyncKeepAliveService.kt`
- `androidApp/src/main/kotlin/download/AndroidDownloads.kt`
- `androidApp/src/main/kotlin/notify/AndroidUploads.kt`
- `androidApp/src/main/AndroidManifest.xml`
- `androidApp/src/main/res/values/strings.xml`
- `androidApp/src/main/res/values-pt/strings.xml`
- `androidApp/src/main/res/values-zh/strings.xml`

## Steps
Context (merged before this wave): 001.1 added `SyncService.networkChanged()` and the dial backoff; 001.2 added `SyncHost.onScreen` and changed the locks in `SyncKeepAliveService`; 001.4 added `RefreshTrigger` and `Library.onBattery`. Read `AGENTS.md` (settings rule: read and write only with `pref`, `prefValue`, `set`, `rememberPref` on a `Pref`; never a function that only forwards to a public `Pref`), `docs/features/sync-battery/grill.md`, `docs/adr/0092-sync-on-battery.md`, `Pref.kt`, `Startup.kt` (`start`, `runDeviceSync`), `SyncService.kt` (`dialLoop`, `dialPeer`, `knownAddresses`, `AddressSource`), `ReachableTest.kt`, `PrefRegistry.kt` (`AllPrefs`), `AndroidDownloads.kt` (`relayOnlyUnmetered`), `SyncKeepAliveService.kt`, `Reachable.kt`. `:core` uses explicit API mode. Comments: only `// why:` plus KDoc. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step with `Refs #226`.

1. `NetworkPolicy.kt`, package `...core.sync`:
   ```kotlin
   public enum class SyncNetworkPolicy { AUTOMATIC, WIFI_LIST, ALWAYS }
   public val SyncNetworkPolicyPref: Pref<SyncNetworkPolicy> = enumPref("device.sync.network", PrefScope.DEVICE, SyncNetworkPolicy.AUTOMATIC)
   public val SyncWifiNetworksPref: Pref<List<String>> = Pref("device.sync.wifi", PrefScope.DEVICE, emptyList(), { json list encode }, { runCatching { decode }.getOrNull() })
   public val SyncWifiVpnPref: Pref<Boolean> = boolPref("device.sync.wifi.vpn", PrefScope.DEVICE, true)
   /** The network facts the platform reports (ADR 0092); the default (desktop) allows everything. */
   public data class SyncNetwork(val connected: Boolean = true, val unmetered: Boolean = true, val vpn: Boolean = false, val wifi: String? = null, val powerSave: Boolean = false)
   /** [ALL]: sync and dial every member; [MANUAL_ONLY]: dial only members with a manual address (a VPN); [NONE]: sync stops. */
   public enum class NetworkVerdict { ALL, MANUAL_ONLY, NONE }
   public fun networkVerdict(policy: SyncNetworkPolicy, wifiNetworks: List<String>, vpnToo: Boolean, net: SyncNetwork, onScreen: Boolean): NetworkVerdict
   /** The verdict now and on every change, from the prefs and [SyncHost.network] / [SyncHost.onScreen]. */
   public fun Library.syncNetworkVerdict(): Flow<NetworkVerdict>   // combine(pref x3, syncHost.network, syncHost.onScreen, ::networkVerdict).distinctUntilChanged()
   ```
   Rules, in this order:
   1. `net.powerSave && !onScreen`: NONE.
   2. ALWAYS: ALL.
   3. `!net.connected`: NONE.
   4. AUTOMATIC: `unmetered` gives ALL, else `vpn` gives MANUAL_ONLY, else NONE.
   5. WIFI_LIST: `wifi != null && wifi in wifiNetworks` gives ALL, else `vpn && vpnToo` gives MANUAL_ONLY, else NONE.
   Add the three prefs to `AllPrefs` in `PrefRegistry.kt`.
2. `SyncHost`: `public val network: MutableStateFlow<SyncNetwork> = MutableStateFlow(SyncNetwork())` with a `// why:` line (Android's monitor sets it; the desktop keeps the default).
3. `SyncService`: `@Volatile private var manualOnly = false`; `/** Over a VPN only (ADR 0092): dial only members with a manual address, at that address. */ public fun dialManualOnly(on: Boolean) { if (manualOnly != on) { manualOnly = on; networkChanged() } }`. In `dialLoop` skip members with no `dao.peer(id)?.address` while `manualOnly`; in `dialPeer` use only `AddressSource.MANUAL` addresses while `manualOnly`.
4. `Startup.kt`:
   - In `start`, the early start becomes `if (prefValue(SyncOnPref) == true && syncNetworkVerdict().first() != NetworkVerdict.NONE) deviceSync.start()` (keep `attempt`).
   - `runDeviceSync` becomes a `coroutineScope`. One child: `syncHost.network.drop(1).collect { if (deviceSync.isRunning) deviceSync.networkChanged() }`. Then `combine(combine(pref(SyncOnPref), syncHost.deviceSyncAllowed, pref(SyncReachablePref), ::syncShouldRun), syncNetworkVerdict()) { run, v -> if (run) v else NetworkVerdict.NONE }.distinctUntilChanged().collect { v -> attempt { if (v == NetworkVerdict.NONE) deviceSync.stop() else { deviceSync.dialManualOnly(v == NetworkVerdict.MANUAL_ONLY); deviceSync.start() } } }`.
   - `syncShouldRun` keeps its signature.
5. Android `SyncNetworkMonitor.kt` (package `...tyba.reach`): `object SyncNetworkMonitor { fun attach(context: Context, lib: Library); fun recheck() }`.
   - A default-network callback (`registerDefaultNetworkCallback`) gives `connected`, the default caps' `NET_CAPABILITY_NOT_METERED`, and `hasTransport(TRANSPORT_VPN)`.
   - A Wi-Fi callback (`registerNetworkCallback(NetworkRequest.Builder().addTransportType(TRANSPORT_WIFI).build(), ...)`, created on API 31+ with `FLAG_INCLUDE_LOCATION_INFO`) gives the Wi-Fi name: on API 31+ from `(caps.transportInfo as? WifiInfo)?.ssid`, below that from `WifiManager.connectionInfo.ssid`. Trim surrounding quotes; `<unknown ssid>` or blank is null. A Wi-Fi network with `NOT_METERED` also counts as `unmetered` (`// why: under a VPN the default network is the VPN`).
   - `powerSave` from `PowerManager.isPowerSaveMode`, re-read on `ACTION_POWER_SAVE_MODE_CHANGED` (runtime `registerReceiver` with `ContextCompat.RECEIVER_NOT_EXPORTED`).
   - Each callback writes `lib.syncHost.network.value = SyncNetwork(...)`; `recheck()` reads everything again.
   - Call `attach` from `AndroidDownloads.library(...)` next to `relayOnlyUnmetered`.
6. `SyncKeepAliveService`:
   - In `onStartCommand`, replace the unconditional `deviceSync.start()` with a `MainScope` job that collects `lib.syncNetworkVerdict()`. NONE: `deviceSync.stop()`, release both locks, notification text `reachable_paused`. Otherwise: `dialManualOnly(v == MANUAL_ONLY)`, `deviceSync.start()`, take the locks as 001.2 does (Wi-Fi lock below 29, the 60 s multicast window), text `reachable_text`.
   - Cancel the job in `onDestroy`.
   - `// why: the service stays while paused, since Android may refuse to start it again from the background`.
7. `UploadsWorker.doWork`: start sync only when `lib.prefValue(SyncOnPref) && lib.syncNetworkVerdict().first() != NetworkVerdict.NONE`.
8. Manifest: add `ACCESS_WIFI_STATE` and `ACCESS_FINE_LOCATION` (asked at run time by 003.1 only). Strings: `reachable_paused` "Paused: not on an allowed network or battery saver is on" in values, and pt/zh translations.
9. Tests:
   - `NetworkPolicyTest`: one test per rule, e.g. `batterySaverStopsSyncOffScreenOnly`, `alwaysIgnoresTheNetwork`, `automaticSyncsOnUnmetered`, `automaticOverAVpnDialsOnlyManualAddresses`, `automaticOnMobileDataStops`, `aListedWifiSyncs`, `anUnlistedWifiStopsUnlessVpnIsAllowed`, `noNetworkStops`, `theDesktopDefaultAllowsAll`, `theWifiListRoundTrips` (encode, decode).
   - `ReachableTest`: `aMeteredNetworkStopsSyncAndUnmeteredStartsItAgain` (set `SyncOnPref`, run `runDeviceSync` as the existing test does, flip `syncHost.network` to `SyncNetwork(unmetered = false)`, wait for `!deviceSync.isRunning`, flip back, wait for running); `batterySaverOffScreenStopsSync`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*NetworkPolicyTest*' --tests '*ReachableTest*' --tests '*PrefTest*' --tests '*PrefRoutingTest*' --tests '*SyncServiceTest*' --tests '*DialBackoffTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain :ui:compileKotlinJvm :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- On many devices the Wi-Fi name also needs location services on; without it `wifi` is null and WIFI_LIST behaves as "not listed" (003.1 shows a hint).
- Automatic stops sync on mobile data without a VPN, which changes today's behaviour; the ADR records it.
- The keep-alive service and `runDeviceSync` may both start or stop sync; `start` and `stop` are idempotent under the service's `lifecycle` lock.
