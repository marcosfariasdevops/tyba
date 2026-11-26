---
id: 004.2
title: Settings - rotation rows, tunnel help with Learn more to the info page
wave: 004
depends_on: [001.4, 001.6, 003.2]
---

## Goal
Issue #255 (grill Q7, Q8; ADR 0094). In Settings › Network the user turns on the three rotation settings. The tunnel section gets a ? with a short overview whose "Learn more" opens the tunnel info page.

## Scope
In: rotation rows and the tunnel section help in `NetworkSettings.kt`, catalogue entries, a `learnMore` passthrough on `SectionHeader`, strings in three locales, tests.
Not in: core (004.1), the info page itself (001.6), `HelpButton` (001.4).

## Files
- `sharedUI/src/commonMain/kotlin/NetworkSettings.kt`
- `sharedUI/src/commonMain/kotlin/SettingsCatalogue.kt` (NETWORK block)
- `sharedUI/src/commonMain/kotlin/Components.kt` (`SectionHeader` only)
- `sharedUI/src/commonMain/composeResources/values/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_network.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_network.xml`
- `sharedUI/src/jvmTest/kotlin/NetworkSettingsTest.kt`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step; end each commit message with `Refs #255`, and the last one with `Closes #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`. Settings via `SwitchRow(setting, library)` and `ChoiceRow(setting, library, options)` with the catalogue entry's `pref` (AGENTS.md). No escaped apostrophes in strings.

In place:
- `HelpButton(title, text, modifier, learnMore: (() -> Unit)? = null)` in `Help.kt` (001.4).
- `LocalShell.current.nav.openTunnelInfo()` opens route `settings/tunnel` (001.6).
- Prefs in package `...sharedlogic.network` (002.1): `TunnelRotateVideoPref` (Boolean), `TunnelRotateMinutesPref` (Int, 0 = off), `TunnelRotateStartPref` (Boolean).
- The tunnel rows in `NetworkSettings.kt` (`TunnelRows`) start with `SectionHeader(stringResource(Res.string.net_tunnel))`.

1. `Components.kt`: add `learnMore: (() -> Unit)? = null` as the last parameter of `SectionHeader(text, inset, help, trailing)` and pass it to its `HelpButton(text, help, Modifier.padding(start = Spacing.xs), learnMore = learnMore)`. Other callers are unchanged. Commit.
2. Catalogue (NETWORK block, after the 003.2 entries):
   - `netTunnelRotateVideo = add(NETWORK, Res.string.net_tunnel_rotate_video, Res.string.net_tunnel_rotate_video_hint, pref = TunnelRotateVideoPref)`
   - `netTunnelRotateEvery = add(NETWORK, Res.string.net_tunnel_rotate_every, Res.string.net_tunnel_rotate_every_hint, pref = TunnelRotateMinutesPref)`
   - `netTunnelRotateStart = add(NETWORK, Res.string.net_tunnel_rotate_start, Res.string.net_tunnel_rotate_start_hint, pref = TunnelRotateStartPref)`
   - Commit.
3. Strings (English; natural pt-BR and zh-Hans):
   - `net_tunnel_help`: "The tunnel sends the app’s own traffic through a WireGuard server, so sources see the server’s address instead of yours. Device sync stays on your network.\n\nServers come from config files you import, or from a Mullvad or Windscribe account. If the tunnel is down, requests fail instead of going around it." (use a real blank line like `sync_help`; check how that string encodes it and copy it)
   - `net_tunnel_rotation` "Changing servers"
   - `net_tunnel_rotate_video` "New server for each video"; `net_tunnel_rotate_video_hint` "Before a new video starts, move to another server in the chosen location."
   - `net_tunnel_rotate_every` "Change server on a timer"; `net_tunnel_rotate_every_hint` "Waits until no video is open, so playback is never cut."
   - `net_tunnel_rotate_never` "Never"; `net_tunnel_rotate_minutes` "Every %1$d minutes"; `net_tunnel_rotate_hour` "Every hour"; `net_tunnel_rotate_hours` "Every %1$d hours"
   - `net_tunnel_rotate_start` "Random server at start"; `net_tunnel_rotate_start_hint` "Each time the app starts, pick a random server in the chosen location."
   - Commit.
4. `NetworkSettings.kt`, in `TunnelRows`:
   - Make the header `SectionHeader(stringResource(Res.string.net_tunnel), help = stringResource(Res.string.net_tunnel_help), learnMore = LocalShell.current.nav::openTunnelInfo)`.
   - After the status notes and before the provider section, add `SectionHeader(stringResource(Res.string.net_tunnel_rotation))`.
   - `Box(Modifier.testTag("tunnel-rotate-video")) { SwitchRow(Setting.netTunnelRotateVideo, library) }`.
   - `ChoiceRow(Setting.netTunnelRotateEvery, library, listOf(0 to never, 15 to minutes(15), 30 to minutes(30), 60 to hour, 120 to hours(2), 240 to hours(4)))`, tag `tunnel-rotate-every`.
   - `SwitchRow(Setting.netTunnelRotateStart, library)`.
   - Rows are enabled only when the WireGuard client is available (not `TunnelState.Unavailable`).
   - Commit.
5. Tests in `NetworkSettingsTest.kt`:
   - The rotate-video switch writes `TunnelRotateVideoPref == true`.
   - Picking "Every 30 minutes" writes `TunnelRotateMinutesPref == 30`.
   - The start switch writes its pref.
   - Desktop (`testShell(expanded = true)`, `desktop = true`): clicking the ? of the tunnel header (content description `help_for` of `net_tunnel`), then `help-learn-more`, leaves `Routes.TUNNEL_INFO` on top of the `ListStack` (`TestHost(library, shell = testShell(stack = stack, expanded = true), desktop = true)`, as `FailedSubscriptionsTest.settingsEntryOpensPage` does).
   - The same on a compact shell through the bottom sheet.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*NetworkSettingsTest*' --tests '*HelpButtonTest*' --tests '*StringResourcesTest*' --tests '*SettingsSearchTest*' --tests '*SettingsCataloguePrefTest*' --tests '*SettingRowsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- `ChoiceRow(setting, library, options)` reads the pref with `prefOf<Int>()`; the option keys must be `Int`.
- `testShell` may need both `stack` and `expanded`; check its parameters in `sharedUI/src/jvmTest/kotlin/TestHost.kt`.
- If the tunnel header with a ? and the existing "Servers" headers look crowded, keep the ? only on the top tunnel header.
