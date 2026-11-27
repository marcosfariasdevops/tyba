---
id: 003.2
title: Settings > Network - tunnel source, provider account, location filter, free plan
wave: 003
depends_on: [002.1]
---

## Goal
Issue #255 (ADR 0094). In Settings › Network, the user adds a Mullvad account (account number) or a Windscribe account (one generator config), removes it, picks the source (imported files or the provider), and picks a country and city. For Windscribe there is a Free plan switch. Imported servers stay as they are.

## Scope
In: the tunnel rows in `NetworkSettings.kt`, `Setting` catalogue entries, strings in three locales, compose tests.
Not in: rotation rows and the tunnel help (004.2), core (002.1, 003.1).

## Files
- `sharedUI/src/commonMain/kotlin/NetworkSettings.kt`
- `sharedUI/src/commonMain/kotlin/SettingsCatalogue.kt` (NETWORK block, ~lines 244–250)
- `sharedUI/src/commonMain/composeResources/values/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_network.xml`
- `sharedUI/src/jvmTest/kotlin/NetworkSettingsTest.kt`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`. Read and write settings with `rememberPref`, `SwitchRow(setting, library)`, `ChoiceRow(setting, library, options)` and `library.set` (AGENTS.md). Every row is written from a `Setting` entry in `SettingsCatalogue.kt` so search finds it. Strings: no escaped apostrophes. Existing helpers in `SettingsScreen.kt` and `Components.kt`: `SectionHeader`, `SettingRow`, `SwitchRow`, `ChoiceRow`, `ActionRow`, `SettingNote`, `ConfirmDialog(title, confirmLabel, onConfirm, onDismiss, text, destructive)`, `ConfirmButton`; the file picker `rememberFilePickerLauncher` (FileKit) is already used in `TunnelRows`.

Core API from 002.1 (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.network`):
- Prefs: `TunnelSourcePref`, `TunnelProviderPref` (`ProviderAccount?`: `MullvadAccount(..., deviceName, ...)` or `WindscribeAccount`), `TunnelRelaysPref` (`ProviderRelays(fetchedAtMillis, servers)`), `TunnelFilterPref` (`ServerFilter(country?, city?)`), `TunnelFreeOnlyPref`.
- Functions:
  - `library.addMullvadProvider(number): ProviderAdd`
  - `library.addWindscribeProvider(text): ProviderAdd`, where `ProviderAdd` is `Added(kind, servers)` or `Failed(reason: ProviderFailure, detail?, problem: ConfigProblem?)`
  - `library.removeProvider(): Boolean`
  - `normalizeMullvadAccount(text)`
  - `ProviderRelays.candidates(account, filter, freeOnly)`, `List<ProviderServer>.countries()` (`ProviderCountry(code, name, cities)`) and `.matching(...)`
- Existing: `TunnelState`, `library.tunnelControl.state`.

1. Catalogue (NETWORK block, after `netTunnel`):
   - `netTunnelSource = add(NETWORK, Res.string.net_tunnel_source, pref = TunnelSourcePref)`
   - `netTunnelProvider = add(NETWORK, Res.string.net_tunnel_provider)`
   - `netTunnelAddMullvad = add(NETWORK, Res.string.net_tunnel_add_mullvad, searchOnly = Res.string.net_tunnel_add_mullvad_hint)`
   - `netTunnelAddWindscribe = add(NETWORK, Res.string.net_tunnel_add_windscribe, searchOnly = Res.string.net_tunnel_add_windscribe_hint)`
   - `netTunnelCountry = add(NETWORK, Res.string.net_tunnel_country)`
   - `netTunnelCity = add(NETWORK, Res.string.net_tunnel_city)`
   - `netTunnelFreePlan = add(NETWORK, Res.string.net_tunnel_free_plan, Res.string.net_tunnel_free_plan_hint, pref = TunnelFreeOnlyPref)`
   - Commit.

2. Strings in `strings_network.xml` (English; natural pt-BR and zh-Hans in the other two files):
   - `net_tunnel_source` "Servers from"; `net_tunnel_source_files` "Imported files"; `net_tunnel_source_provider` "%1$s account"
   - `net_tunnel_provider` "Provider account"
   - `net_tunnel_add_mullvad` "Add Mullvad account"; `net_tunnel_add_mullvad_hint` "Uses your account number. This device becomes one of the account’s 5 devices until you remove it."
   - `net_tunnel_add_windscribe` "Import Windscribe config"; `net_tunnel_add_windscribe_hint` "One file from Windscribe’s WireGuard config generator gives every server."
   - `net_tunnel_mullvad_number` "Account number"; `net_tunnel_mullvad_number_hint` "16 digits, from mullvad.net"
   - `net_tunnel_adding` "Adding…"; `net_tunnel_add` "Add"
   - `net_tunnel_provider_mullvad` "Mullvad · %1$s"; `net_tunnel_provider_windscribe` "Windscribe"; `net_tunnel_provider_servers` "%1$d servers"
   - `net_tunnel_provider_remove` "Remove account"; `net_tunnel_provider_remove_text` "The app forgets the account, its keys and its servers."; `net_tunnel_provider_remove_mullvad_text` "This device is also removed from your Mullvad account."; `net_tunnel_provider_remove_failed` "Couldn’t remove this device from your Mullvad account. Remove it at mullvad.net."
   - `net_tunnel_country` "Country"; `net_tunnel_city` "City"; `net_tunnel_anywhere` "Anywhere"; `net_tunnel_any_city` "Any city"
   - `net_tunnel_free_plan` "Free plan"; `net_tunnel_free_plan_hint` "Only show the locations a free Windscribe account can use."
   - `net_tunnel_windscribe_expired` "If your Windscribe plan changed, generate a new config and import it again."
   - `net_tunnel_fail_bad_number` "Enter the 16-digit account number"; `net_tunnel_fail_invalid_account` "Mullvad doesn’t know this account number"; `net_tunnel_fail_too_many_devices` "This account already has 5 devices. Remove one at mullvad.net and try again."; `net_tunnel_fail_bad_config` "This isn’t a WireGuard config: %1$s"; `net_tunnel_fail_no_psk` "This config has no PresharedKey. Generate it again in Windscribe’s config generator."; `net_tunnel_fail_no_servers` "The server list was empty. Try again later."; `net_tunnel_fail_network` "Couldn’t reach the provider: %1$s"
   - Commit.

3. `TunnelRows` in `NetworkSettings.kt`. Keep the switch, status, proxy note, imported servers and file import as they are, with these changes:
   - Read `source`, `account`, `relays`, `filter` and `freeOnly` with `rememberPref`.
   - Switch enabled: `!unavailable && (source == FILES && servers.isNotEmpty() || source == PROVIDER && account != null)`.
   - When `account != null`: `Box(Modifier.testTag("tunnel-source")) { ChoiceRow(Setting.netTunnelSource, library, listOf(FILES to net_tunnel_source_files, PROVIDER to net_tunnel_source_provider(providerName))) }`.
   - When `state is Failed && account is WindscribeAccount && source == PROVIDER`: `SettingNote(net_tunnel_windscribe_expired)`.
   - A `SectionHeader(net_tunnel_provider)`:
     - **No account.** `ActionRow(Setting.netTunnelAddMullvad, net_tunnel_add)` with `testTag("tunnel-add-mullvad")` opens `MullvadDialog`. `ActionRow(Setting.netTunnelAddWindscribe, net_tunnel_import)` with `testTag("tunnel-add-windscribe")` opens a single-file `.conf` picker, then `library.addWindscribeProvider(text)`.
     - **With an account.** A `SettingRow(Setting.netTunnelProvider, ...)`: title "Mullvad · <deviceName>" or "Windscribe", hint `net_tunnel_provider_servers` with `relays.servers.size`, trailing a remove `IconButton(Icons.Default.Delete, net_tunnel_provider_remove)` with `testTag("tunnel-provider-remove")`. Remove opens `ConfirmDialog` (destructive, text: remove text plus the Mullvad line for Mullvad), then `scope.launch { if (!library.removeProvider()) failed = true }`; a false result shows `SettingNote(net_tunnel_provider_remove_failed, error colour)`.
       - Country: `ChoiceRow(Setting.netTunnelCountry, options = listOf(null to anywhere) + countries.map { it.code to it.name }, selected = filter.country) { library.set(TunnelFilterPref, ServerFilter(it)) }`. `countries` = `relays.servers.matching(ServerFilter(), freeOnly && account is WindscribeAccount).countries()`. Tag `tunnel-country`.
       - City, only when a country is set: options `null to any city` plus that country's cities; pick gives `ServerFilter(filter.country, it)`. Tag `tunnel-city`.
       - Windscribe only: `SwitchRow(Setting.netTunnelFreePlan, library)`.
   - Picking an imported server row also sets `TunnelSourcePref` to FILES.
   - Show the last add failure under the add rows as `SettingNote(<failure text>, error)`: `BAD_CONFIG` uses `problemText(problem)`, `NETWORK` uses `detail.orEmpty()`. While adding, the add rows are disabled and show `net_tunnel_adding`.
   - Change the imported servers header to stay `net_tunnel_servers` (no change) and keep the import row.
   - `MullvadDialog`: an `AlertDialog` like `UrlDialog` with an `OutlinedTextField` (`testTag("mullvad-number")`, `KeyboardType.Number`, `PasswordVisualTransformation()`, supporting text the hint, `isError` when non-blank and `normalizeMullvadAccount` is null). The confirm button (`net_tunnel_add`) is enabled only when the number is valid and calls back with the normalized number.
   - Commit.

4. Tests in `NetworkSettingsTest.kt` (existing harness: `tunnelLibrary()` uses `testFixture(newLibrary = { d, c -> Library(d, scope = CoroutineScope(Dispatchers.Unconfined), clock = c, tunnel = FakeTunnel()) })`). Seed prefs with `library.set` (no network in tests):
   - Without an account the two add rows show and the source row does not.
   - The Mullvad dialog keeps Add disabled for "123" and enables it for 16 digits (do not confirm, which would call the network).
   - With a `WindscribeAccount` and relays (ca and de, de premium), the provider row shows "Windscribe" and the server count. Picking a country in `tunnel-country` writes `TunnelFilterPref` `ServerFilter("ca")`, and the city row appears. Turning Free plan on removes the premium country from the country dialog. The source row switches `TunnelSourcePref`.
   - Remove plus confirm clears `TunnelProviderPref` (Windscribe needs no network).
   - With source PROVIDER and an account, the tunnel switch is enabled even with no imported files.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*NetworkSettingsTest*' --tests '*StringResourcesTest*' --tests '*SettingsSearchTest*' --tests '*SettingsCataloguePrefTest*' --tests '*SettingRowsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- `SettingsCataloguePrefTest` may require that a `Setting` with a pref is drawn by a row that uses it; `netTunnelSource` and `netTunnelFreePlan` use `ChoiceRow(setting, library, ...)` and `SwitchRow(setting, library)` for that reason.
- The country dialog can list ~75 entries; `ChoiceDialog` is a `LazyColumn`, so a test must scroll (`performScrollToNode`) or pick an early entry.
- Android FileKit may report `.conf` with a generic MIME type; keep the extension filter as the existing import does and rely on the parser.
