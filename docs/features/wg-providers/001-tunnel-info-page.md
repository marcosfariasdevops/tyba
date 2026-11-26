---
id: 001.6
title: Tunnel info page with a diagram (route settings/tunnel)
wave: 001
depends_on: []
---

## Goal
Issue #255 (grill Q8, ADR 0094). A dedicated page that explains the WireGuard tunnel, with a diagram. The ? of the tunnel opens it through "Learn more" (wired in 004.2). Material 3, adaptive: diagram beside the text on an expanded window, stacked above it otherwise.

## Scope
In: the screen, its route and navigator entry, its composable registration, a new strings file in three locales, tests.
Not in: `HelpButton` (001.4), the settings rows (003.2, 004.2).

## Files
- `sharedUI/src/commonMain/kotlin/TunnelInfoScreen.kt` (new)
- `sharedUI/src/commonMain/kotlin/Navigator.kt`
- `sharedUI/src/commonMain/kotlin/App.kt` (one `composable(...)` line next to `Routes.FAILED_SUBSCRIPTIONS`, ~line 373)
- `sharedUI/src/commonMain/composeResources/values/strings_tunnel_info.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-pt/strings_tunnel_info.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-zh/strings_tunnel_info.xml` (new)
- `sharedUI/src/jvmTest/kotlin/TunnelInfoScreenTest.kt` (new)
- `sharedUI/src/jvmTest/kotlin/NavigatorTest.kt`
- `sharedUI/src/jvmTest/kotlin/PushedRoutesTest.kt`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`. No escaped apostrophes in strings. Package `io.gitlab.marcosfariasdev.tyba.sharedui`; strings are `Res.string.*` from `io.gitlab.marcosfariasdev.tyba.sharedui.resources.*`. Model the screen on `FailedSubscriptionsScreen.kt` (`AppBar(title, onBack)` then content) and the settings page width rules of `SettingsPage` in `SettingsScreen.kt`. For the adaptive layout use `SidePane(width, tag, sideTag, fallback, main, side)` from `AdaptiveLayout.kt` (it shows two panes only when the given width is expanded), inside a `BoxWithConstraints`, as `LibraryScreen.kt` does.

1. Strings, new file `strings_tunnel_info.xml` in each locale (English below; write natural Brazilian Portuguese and Simplified Chinese like the existing `values-pt` and `values-zh` files):
   - `tunnel_info_title`: "How the WireGuard tunnel works"
   - `tunnel_info_diagram`: "Diagram of the tunnel" (content description heading)
   - `tunnel_info_diagram_description`: "The app's requests go to a WireGuard client on this device, then encrypted to a VPN server, then to sources and sites. Device sync stays on your network."
   - `tunnel_info_node_app`: "Tyba"
   - `tunnel_info_node_client`: "WireGuard on this device"
   - `tunnel_info_node_server`: "VPN server"
   - `tunnel_info_node_server_hint`: "Mullvad, Windscribe or your file"
   - `tunnel_info_node_sites`: "Sources and sites"
   - `tunnel_info_node_lan`: "Stays on your network: device sync, finding devices, relays between your devices"
   - `tunnel_info_through_title`: "What goes through it"; `tunnel_info_through_body`: "Feeds, extensions, images, playback and downloads. Site names are looked up inside the tunnel."
   - `tunnel_info_outside_title`: "What doesn’t"; `tunnel_info_outside_body`: "Syncing with your own devices, finding them on the network, and relays between them. Looking up the server’s own address, and fetching a provider’s server list the first time, also happen outside the tunnel."
   - `tunnel_info_down_title`: "When the tunnel is down"; `tunnel_info_down_body`: "Requests wait up to 20 seconds for it, then fail. Nothing goes around the tunnel."
   - `tunnel_info_blocked_title`: "When a source blocks you"; `tunnel_info_blocked_body`: "After three refusals in a row from the same site, the app moves to the next server in the chosen location and tries again once."
   - `tunnel_info_providers_title`: "Providers"; `tunnel_info_providers_body`: "With Mullvad, your account number registers this device, which uses one of the account’s 5 devices until you remove it. With Windscribe, one file from its WireGuard config generator gives every server. Or import your own config files."
   - `tunnel_info_rotation_title`: "Changing servers"; `tunnel_info_rotation_body`: "You can move to another server for each new video, on a timer, or at each start. A timed change waits until no video is open, so playback is never cut."
   - `tunnel_info_privacy_title`: "What stays on this device"; `tunnel_info_privacy_body`: "Keys, the account number and the server list are stored on this device only. Backups and sync leave them out."
   - Commit.

2. `Navigator.kt`:
   - In `Routes` add `const val TUNNEL_INFO = "settings/tunnel"`.
   - `inSettings` is true for it too (same as `FAILED_SUBSCRIPTIONS`).
   - Add `fun openTunnelInfo() = open(Routes.TUNNEL_INFO, singleTop = true)` next to `openFailedSubscriptions`.
   - `App.kt`: add `composable(Routes.TUNNEL_INFO) { TunnelInfoScreen(onBack = back) }` right after the `FAILED_SUBSCRIPTIONS` one.
   - Commit.

3. `TunnelInfoScreen.kt`:
   - `internal fun TunnelInfoScreen(onBack: () -> Unit)`: a `Column` with `AppBar(stringResource(Res.string.tunnel_info_title), onBack)`, then a `BoxWithConstraints` with `SidePane(maxWidth, "tunnel-info", "tunnel-info-diagram-pane", fallback = { stacked }, main = { text }, side = { diagram })`. The fallback is one scrolling column: the diagram, then the sections. Main is the scrolling sections; side is the diagram, centred.
   - Cap the text width to `Sizes.formMax` and use the window margin like `SettingsPage`.
   - `TunnelDiagram()`: a vertical chain of four M3 `Surface`/`Card` nodes (app; client; server with its hint; sites) joined by `Icons.Default.ArrowDownward` icons. The client node uses `primaryContainer`; the others use `surfaceContainerHigh`. Below, a separate outlined node for the LAN line with a `Icons.Default.Lan`/`Devices` icon.
   - The whole diagram has `Modifier.testTag("tunnel-diagram").semantics(mergeDescendants = true) { contentDescription = <tunnel_info_diagram_description> }`.
   - Sections: a `Text` heading (`titleMedium`, `semantics { heading() }`) and a body (`bodyLarge`) for each title/body pair, in the order listed, with `Spacing` gaps.
   - Commit.

4. Tests:
   - `TunnelInfoScreenTest.kt` (`@OptIn(ExperimentalTestApi::class)`, `runComposeUiTest`, `setContent { TestHost(testLibrary(), shell = testShell(expanded = ...)) { TunnelInfoScreen {} } }`):
     - The title and every section title exist, and `tunnel-diagram` exists.
     - On an expanded shell the side pane tag `tunnel-info-diagram-pane` exists; on a compact one it does not.
     - The back arrow calls `onBack`.
   - `NavigatorTest.kt`: `openTunnelInfo()` from Settings pushes `Routes.TUNNEL_INFO` and `inSettings` is true; `back()` returns to `Routes.SETTINGS`. Also assert that leaving through the nav bar gives the same stack shape as from `openFailedSubscriptions()` (mirror it).
   - `PushedRoutesTest.topLevelScreensAreNamedByTheirFirstSegment`: add `Routes.TUNNEL_INFO`, expected `"settings"`.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*TunnelInfoScreenTest*' --tests '*NavigatorTest*' --tests '*PushedRoutesTest*' --tests '*StringResourcesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin
```

## Risks
- Check how `testShell(expanded = true)` sets the width; `SidePane` reads the width it is given, so pass the `BoxWithConstraints` `maxWidth`. In a test window that is narrower than expanded, set a size or assert the fallback only.
- `Icons.Default.Lan` may need `material-icons-extended`; check what `sharedUI` already uses (grep `Icons.Default.` usage) and pick an available icon.
