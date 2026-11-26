---
id: 003.1
title: Settings › Devices network policy UI (Android)
wave: 003
depends_on: [002.1]
---

## Goal
Closes #226. On Android, Settings › Devices › This device offers "Sync on": Automatic, Only these Wi-Fi networks, Always. For the Wi-Fi choice it shows the list of networks with remove buttons, "Add current network" (asks for the location permission when needed), and "Also over VPN". A line says when sync is paused and why.

## Scope
In scope: `BackgroundReach` additions with defaults, the Android implementation, rows in `DevicesSettings.kt`, catalogue entries, strings (en, pt, zh), UI tests.
Not in scope: any core or monitor logic (002.1). The desktop shows none of these rows.

## Files
- `ui/src/commonMain/kotlin/BackgroundReach.kt`
- `ui/src/commonMain/kotlin/DevicesSettings.kt`
- `ui/src/commonMain/kotlin/SettingsCatalogue.kt`
- `ui/src/commonMain/composeResources/values/strings_devices.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_devices.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_devices.xml`
- `ui/src/jvmTest/kotlin/DevicesSettingsTest.kt`
- `androidApp/src/main/kotlin/reach/Reachable.kt`

## Steps
Context (merged before this wave): 002.1 added in `core/.../sync/NetworkPolicy.kt` `SyncNetworkPolicy`, `SyncNetworkPolicyPref`, `SyncWifiNetworksPref`, `SyncWifiVpnPref`, `SyncNetwork`, `NetworkVerdict`, `Library.syncNetworkVerdict()`, plus `SyncHost.network` (its `wifi` is the current Wi-Fi name or null) and `SyncNetworkMonitor.recheck()` in androidApp. Read `AGENTS.md` (settings only through `rememberPref` / `pref` / `set`), `docs/adr/0092-sync-on-battery.md`, `DevicesSettings.kt` (`DevicesSettings`, `ReachableRows`, `RelaySwitch`), `SettingsCatalogue.kt` (`Setting.add`, `androidOnly`), `SettingsScreen.kt` (`SettingRow`, `SwitchRow`, `ChoiceRow`), `HistorySettings.kt` (a `ChoiceRow` use), `BackgroundReach.kt`, `Reachable.kt`, `DevicesSettingsTest.kt` (the fake `BackgroundReach`, `showWith`). UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step; the last commit message ends with `Closes #226`.

1. `BackgroundReach`: add, with default bodies so existing fakes compile:
   - `/** Whether the app may read the Wi-Fi network's name. */ val wifiNameAllowed: StateFlow<Boolean> get() = MutableStateFlow(true)`
   - `/** Asks for the permission to read the Wi-Fi name (location). */ fun requestWifiName() {}`
2. `AndroidBackgroundReach` (`Reachable.kt`):
   - `wifiNameAllowed` is the result of `checkSelfPermission(ACCESS_FINE_LOCATION) == GRANTED`, re-read in `refresh()`.
   - `requestWifiName()` calls `activity.requestPermissions(arrayOf(ACCESS_FINE_LOCATION), REQUEST_WIFI_NAME)`.
   - `refresh()` also calls `SyncNetworkMonitor.recheck()`.
3. `SettingsCatalogue`, section THIS_DEVICE, all `androidOnly = true`:
   - `devicesNetwork` (`devices_network`, hint `devices_network_hint`, `pref = SyncNetworkPolicyPref`)
   - `devicesNetworkWifi` (`devices_network_wifi`)
   - `devicesNetworkAdd` (`devices_network_add`)
   - `devicesNetworkVpn` (`devices_network_vpn`, hint `devices_network_vpn_hint`, `pref = SyncWifiVpnPref`)
4. `DevicesSettings`: after `ReachableRows`, inside the same `LocalBackgroundReach.current?.let`, add `NetworkPolicyRows(library, reach)`:
   - A `ChoiceRow` (or the `ChoiceRow` overload that takes a pref) over `SyncNetworkPolicy` with labels `devices_network_automatic`, `devices_network_wifi_list`, `devices_network_always`; testTag `sync-network`. Picking WIFI_LIST while `!wifiNameAllowed` calls `reach.requestWifiName()`.
   - When WIFI_LIST: one row per name in `rememberPref(library, SyncWifiNetworksPref)` with a remove `IconButton` (testTag `wifi-remove-<name>`); a row "Add current network" (testTag `wifi-add`) whose button adds `library.syncHost.network.value.wifi` to the list (no duplicates). If the name is null, ask for permission when not allowed, else show `devices_network_no_wifi` as the row hint. Then `SwitchRow(Setting.devicesNetworkVpn, library)`.
   - A status line (testTag `sync-network-state`) from `library.syncNetworkVerdict().collectAsState(ALL)`: NONE gives `devices_network_paused` (with battery saver on, `devices_network_paused_saver`); MANUAL_ONLY gives `devices_network_vpn_only`; ALL shows nothing.
5. Strings in all three `strings_devices.xml`: `devices_network` "Sync on", `devices_network_hint`, `devices_network_automatic` "Automatic", `devices_network_wifi_list` "Only these Wi-Fi networks", `devices_network_always` "Always", `devices_network_wifi`, `devices_network_add` "Add current network", `devices_network_no_wifi`, `devices_network_vpn` "Also over VPN", `devices_network_vpn_hint`, `devices_network_paused`, `devices_network_paused_saver`, `devices_network_vpn_only`. Write real pt-BR and zh-CN translations.
6. `DevicesSettingsTest`, using `showWith(library, fakeReach)`:
   - `theNetworkChoiceIsHiddenWithoutPlatformSupport`;
   - `pickingWifiListShowsTheListAndAddsTheCurrentNetwork`: set `library.syncHost.network.value = SyncNetwork(wifi = "Home")`, pick the choice, click `wifi-add`, wait until the pref equals `["Home"]`, then click `wifi-remove-Home`, giving an empty list;
   - `pickingWifiListAsksForTheWifiNamePermission` (the fake counts `requestWifiName` calls and has `wifiNameAllowed` false);
   - `aMeteredNetworkShowsPaused`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*DevicesSettingsTest*' --tests '*SettingsSearchTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktopApp:compileKotlin :androidApp:compileDebugKotlin
sh scripts/check.sh
```

## Risks
- `SettingsSearchTest` may not exist under that name; if Gradle reports no matching tests, look for the test that covers `Setting.all` (grep `Setting.all` in `ui/src/jvmTest`) and use that name in its place.
- `ChoiceRow`'s exact signature lives in `SettingsScreen.kt`; adapt the call to it instead of adding a new row type.
- `requestPermissions` returns its result to the activity; the next `onStart`/`refresh()` re-reads it. Tapping "Add current network" again after granting works at once, because it reads `SyncHost.network` after `recheck()`.
