---
id: 003.2
title: Settings > Network: WireGuard tunnel switch, servers and file import
wave: 003
depends_on: [001.4]
---

## Goal
Issue #211, part 3 of 3 (grill Q1, Q2; ADR 0092). The user imports WireGuard config files, picks the current server, turns the tunnel on and off, and sees its state, in Settings > Network, following the pattern of the other settings rows (Material 3, the `Setting` catalogue).

## Scope
In: the tunnel rows in `NetworkSettings.kt`; `Setting` catalogue entries; strings in all three locales; compose tests.
Not in: core behaviour (001.4); packaging (003.1); QR import (follow-up issue from 001.4).

## Files
- `ui/src/commonMain/kotlin/NetworkSettings.kt`
- `ui/src/commonMain/kotlin/SettingsCatalogue.kt` (the NETWORK block, lines ~240-243)
- `ui/src/commonMain/composeResources/values/strings_network.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_network.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_network.xml`
- `ui/src/jvmTest/kotlin/NetworkSettingsTest.kt`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME` if there is no `local.properties`). Comments: only `// why:`. Read and write settings with `rememberPref` and `set` (AGENTS.md).

Core API from 001.4 (package `io.gitlab.marcosfariasdev.tyba.core.network`):
- Prefs: `TunnelOnPref`, `TunnelServersPref` (`List<TunnelServer(name, config)>`), `TunnelCurrentPref` (Int).
- `library.tunnelControl.state: StateFlow<TunnelState>` (Off, Unavailable, Connecting(server), Up(server), Failed(server, message)).
- `library.importTunnelServer(fileName, text): TunnelImport` (Added(name) or Invalid(problem: ConfigProblem)), `library.removeTunnelServer(name)`, `parseWireGuardConfig(name, text)` (to show the endpoint host).
- `testing` module: `FakeTunnel`.

1. Catalogue (`SettingsCatalogue.kt`, NETWORK block): `netTunnel` (`Res.string.net_tunnel`, hint `net_tunnel_hint`, `pref = TunnelOnPref`), `netTunnelServers` (`net_tunnel_servers`) and `netTunnelImport` (`net_tunnel_import`, searchOnly `net_tunnel_import_hint`). Commit.
2. `NetworkRows` in `NetworkSettings.kt`, after the DoH rows:
   - A `SectionHeader` or subheading "WireGuard tunnel", in the same style as other grouped settings.
   - `Box(Modifier.testTag("tunnel-switch")) { SwitchRow(Setting.netTunnel, library) }`. It is disabled (check that `SwitchRow` has an `enabled` param; else add the smallest one) when the server list is empty or the state is `Unavailable`. When unavailable, show `SettingNote(net_tunnel_unavailable)`.
   - A status note with `testTag("tunnel-status")`:
     - Connecting → `net_tunnel_connecting` with the name.
     - Up → `net_tunnel_up` with the name.
     - Failed → `net_tunnel_failed` with the name and message, in the error colour.
   - When the tunnel is on and a proxy is set, show `SettingNote(net_tunnel_over_proxy)`.
   - Servers: for each `TunnelServer` at index `i`, a selectable row with `testTag("tunnel-server-$i")` and `Role.RadioButton`, selected when `i == TunnelCurrentPref`, showing the name and the endpoint host (from `parseWireGuardConfig`, `runCatching`). Picking it calls `scope.launch { library.set(TunnelCurrentPref, i) }`. The row ends with an `IconButton(Icons.Default.Delete, contentDescription = net_tunnel_remove)` that calls `library.removeTunnelServer(name)`. Mirror the radio rows of `ProxyDialog`.
   - Import: `ActionRow(Setting.netTunnelImport, ...)` with `testTag("tunnel-import")` opens `rememberFilePickerLauncher(type = FileKitType.File(extensions = setOf("conf")), mode = FileKitMode.Multiple())`, as `ManualInstall.kt:49` does. For each file, call `library.importTunnelServer(file.name, file.readBytes().decodeToString())`. An `Invalid(problem)` shows `SettingNote(net_tunnel_invalid, fileName, problemText(problem))` until the next import.
   - Commit.
3. Strings (`strings_network.xml`; English below, plus natural pt and zh translations of each):
   - `net_tunnel`: "WireGuard tunnel"
   - `net_tunnel_hint`: "Send the app's own traffic through a WireGuard server. If a source refuses three times in a row, the next server is used. If the tunnel is down, requests fail instead of going around it. Stays on this device: backups leave it out."
   - `net_tunnel_servers`: "Servers"
   - `net_tunnel_import`: "Import config file"
   - `net_tunnel_import_hint`: "A .conf file from your WireGuard provider."
   - `net_tunnel_remove`: "Remove server"
   - `net_tunnel_unavailable`: "WireGuard isn't available in this build."
   - `net_tunnel_connecting`: "Connecting to %1$s…"
   - `net_tunnel_up`: "Connected through %1$s"
   - `net_tunnel_failed`: "Couldn't connect to %1$s: %2$s"
   - `net_tunnel_over_proxy`: "While the tunnel is on, it carries all traffic and the proxy above isn't used."
   - `net_tunnel_invalid`: "%1$s isn't a WireGuard config: %2$s"
   - One string per `ConfigProblem`: `net_tunnel_problem_too_large`, `_no_interface`, `_no_private_key`, `_bad_key`, `_no_address`, `_no_peer`, `_more_than_one_peer` ("Only one server per file"), `_no_endpoint`.
   - Commit.
4. Tests in `NetworkSettingsTest.kt` (same harness as the existing proxy tests; a valid sample config with made-up 32-byte base64 keys):
   - `testLibrary()` has no tunnel, so the state is Unavailable: the switch is disabled and the "not available" note shows.
   - A library with a tunnel: `testFixture(newLibrary = { d, c -> Library(d, scope = CoroutineScope(Dispatchers.Unconfined), clock = c, tunnel = FakeTunnel()) }).library`. Seed two servers with `importTunnelServer`; both rows show their names; clicking `tunnel-server-1` writes `TunnelCurrentPref == 1`; remove deletes the server; turning the switch on writes `TunnelOnPref == true`.
   - An invalid import is checked through core (`importTunnelServer` returns `Invalid`). The picker itself isn't driven in tests.
   - Commit.
5. Run the acceptance commands. The last commit message ends with `Closes #211`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*NetworkSettingsTest*' --tests '*StringResourcesTest*' --tests '*SettingsSearchTest*' --tests '*SettingsCataloguePrefTest*' --tests '*PrefsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- `SettingsCataloguePrefTest` or the search tests may require every catalogue entry to have a hint or a pref. Follow what the existing NETWORK entries do.
- `TunnelControl` state only changes while `start()` runs, and tests don't call `withNetwork`. Test the UI on the initial state, and on state changes only through prefs.
- Android FileKit may report `.conf` files with a generic MIME type. If filtering by extension hides them on Android, allow every file and rely on the parser.
