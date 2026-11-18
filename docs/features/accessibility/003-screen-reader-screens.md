---
id: 003.2
title: Screen-reader audit and fixes - screens, settings, dialogs and player controls
wave: 003
depends_on: [002.1, 002.3]   # audits the list forms 002.1 added and the Accessibility dialog/settings from 002.3
---

## Goal
Grill decision 4 (first half): every screen outside the shared media components reads correctly with TalkBack and exposes correct Compose semantics: labelled controls, roles and states, headings, one node per logical item, sensible traversal order. No setting. The shared media components, `Components.kt`, `App.kt` and the screens 003.1 is editing are done in 004.1.

## Scope
In (and only these Kotlin files): `DesktopShell.kt`, `FeedScreen.kt`, `BrowseScreen.kt`, `ExplorePane.kt`, `SubscriptionsScreen.kt`, `GroupsScreen.kt`, `ChannelScreen.kt`, `RemotePlaylistScreen.kt`, `HistorySection.kt`, `DownloadsSection.kt`, `PostCard.kt`, `Categories.kt`, `SubscribeDialog.kt`, `SaveToPlaylistDialog.kt`, `ManualInstall.kt`, `SettingsScreen.kt`, `PlaybackSettings.kt`, `IntegrationsSettings.kt`, `DownloadSettings.kt`, `ExtensionSettings.kt`, `ExtensionPage.kt`, `ExtensionIcon.kt`, `DataSettings.kt`, `AboutSettings.kt`, `Language.kt`, `AccessibilityDialog.kt`, `player/SeekBar.kt`, `player/SidePanel.kt`, `player/ChatPanel.kt`, `player/Pickers.kt`, `player/MiniPlayer.kt`, `player/StatsOverlay.kt`, `player/PlayerActions.kt`; plus one new strings file per locale and a ui test.
Not in: `Media.kt`, `Components.kt`, `App.kt`, `LibraryScreen.kt`, `PlaylistsSection.kt`, `player/QueuePanel.kt`, `player/PlayerScreen.kt`, `TypeArt.kt`, `Theme.kt`, `Accessibility.kt` (003.1 now, 004.1 next), a Linux AT-SPI bridge (grill: semantics only), visual changes.

## Files
- `ui/src/commonMain/kotlin/DesktopShell.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/kotlin/ExplorePane.kt`
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `ui/src/commonMain/kotlin/GroupsScreen.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`
- `ui/src/commonMain/kotlin/RemotePlaylistScreen.kt`
- `ui/src/commonMain/kotlin/HistorySection.kt`
- `ui/src/commonMain/kotlin/DownloadsSection.kt`
- `ui/src/commonMain/kotlin/PostCard.kt`
- `ui/src/commonMain/kotlin/Categories.kt`
- `ui/src/commonMain/kotlin/SubscribeDialog.kt`
- `ui/src/commonMain/kotlin/SaveToPlaylistDialog.kt`
- `ui/src/commonMain/kotlin/ManualInstall.kt`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/kotlin/PlaybackSettings.kt`
- `ui/src/commonMain/kotlin/IntegrationsSettings.kt`
- `ui/src/commonMain/kotlin/DownloadSettings.kt`
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/kotlin/ExtensionPage.kt`
- `ui/src/commonMain/kotlin/ExtensionIcon.kt`
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/kotlin/AboutSettings.kt`
- `ui/src/commonMain/kotlin/Language.kt`
- `ui/src/commonMain/kotlin/AccessibilityDialog.kt`
- `ui/src/commonMain/kotlin/player/SeekBar.kt`
- `ui/src/commonMain/kotlin/player/SidePanel.kt`
- `ui/src/commonMain/kotlin/player/ChatPanel.kt`
- `ui/src/commonMain/kotlin/player/Pickers.kt`
- `ui/src/commonMain/kotlin/player/MiniPlayer.kt`
- `ui/src/commonMain/kotlin/player/StatsOverlay.kt`
- `ui/src/commonMain/kotlin/player/PlayerActions.kt`
- `ui/src/commonMain/composeResources/values/strings_a11y_screens.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_a11y_screens.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_a11y_screens.xml` (new)
- `ui/src/jvmTest/kotlin/ScreensSemanticsTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/accessibility/grill.md` (decision 4 and the AT-SPI assumption), `ui/src/jvmTest/kotlin/TestHost.kt` (001.1: `testLibrary()`, `TestHost`, `testShell`), `ui/src/commonMain/kotlin/Components.kt` (`IconAction` already sets the icon's content description and a tooltip; `BarAction`; read only) and `Media.kt` (read only). Every new label is a string resource with the prefix `a11y_sr_` in `strings_a11y_screens.xml`, with pt-BR and zh-CN translations you write yourself (match the tone of the existing `values-pt` / `values-zh` files). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step (a step = one group of files below).

Rules to apply in every file (check each composable, fix what fails):
- An icon-only control has a label: `IconAction` (ok), bare `IconButton { Icon(x, null) }` → give the `Icon` a content description or switch to `IconAction`. A decorative `Icon(…, null)` beside a text label inside the same clickable is fine.
- A clickable that is not a Material button gets `role` (`Role.Button`, `Role.Tab`, `Role.Checkbox`, `Role.Switch`, `Role.RadioButton`) and an `onClickLabel` when the action is not obvious from its text (e.g. "Open channel"). Use `Modifier.clickable(onClickLabel = ..., role = ...)`, `toggleable(role = ...)`, `selectable(role = ...)`.
- A switch, checkbox or radio row is one node: `toggleable` on the row and the control's own `onCheckedChange = null` (already the pattern in `SwitchRow`; find rows that put the handler on the `Switch`/`Checkbox`/`RadioButton` instead).
- A cell that reads as one thing (a channel cell or row, a group card/row, a playlist cell on a channel page, a post card header, an extension row, a download row) is one node: `Modifier.semantics(mergeDescendants = true) {}` on its clickable root (clickable already merges) and images inside `contentDescription = null`; buttons inside stay their own nodes.
- Page and section titles are headings: `Modifier.semantics { heading() }` on `SettingsPage`'s heading, dialog titles you own, channel/remote-playlist headers' names. (`SectionHeader` lives in `Components.kt`: 004.1 marks it, do not edit it here.)
- State is spoken: selected tabs and chips (`ToggleButton`/`FilterChip` already expose it; custom ones need `selected = ...`), progress (`SeekBar`: `progressBarRangeInfo` with position/duration, `setProgress` action that seeks, `stateDescription` like "12:34 of 45:00" via `a11y_sr_seek_state`), loading (`LoadingIndicator` gets `contentDescription` `a11y_sr_loading`), errors.
- Traversal: the desktop header (`HeaderRow`) is `Modifier.semantics { isTraversalGroup = true }` so wordmark → tabs → search → accessibility → settings → window buttons read in order; the search field has a label (`shell_search_hint` as `contentDescription` is not enough for a text field: use `Modifier.semantics { contentDescription = hint }` on the `BasicTextField`, or better a hidden label). The mini-player and the player side panel are traversal groups.
- Text drawn only as pictures (avatar initials, the "+n" circle, the members-only lock, category icons) gets a content description or is cleared when the surrounding node already says it.

Groups of files:
1. Shell: `DesktopShell.kt` (header traversal, tabs `Role.Tab` + selected, wordmark `onClickLabel` already set, window buttons labelled, floating player as one group with a clear "Open player" action).
2. Feed, Browse, Explore, Channel, remote playlist, History, Downloads, `PostCard.kt`, `Categories.kt` (category chips selected state, category icons labelled with the category name).
3. Subscriptions and Groups: channel cell and `ChannelRow` (from 002.1) one node each, `onClickLabel` = `channel_open`, long-press label already set; the always-archive mark labelled (it already has a description: keep it inside the merged node); group card/row one node; `ChannelPick` keeps `Role.Checkbox`.
4. Settings: `SettingsScreen.kt` (`SettingsPage` heading, category rows `Role.Button`, the wide-layout side list items selected state), every `*Settings.kt`, `ExtensionPage.kt`, `ExtensionIcon.kt`, `ManualInstall.kt`, `Language.kt`, `AccessibilityDialog.kt` (check only), the dialogs `SubscribeDialog.kt`, `SaveToPlaylistDialog.kt` (checkbox rows one node).
5. Player pieces: `SeekBar.kt` (as above), `SidePanel.kt` (tabs), `ChatPanel.kt` (each message one node: author + text; emotes' images get their name), `Pickers.kt` (radio rows), `MiniPlayer.kt` (one group; play/pause label reflects state), `StatsOverlay.kt` (clear from traversal if it is decorative, else one node), `PlayerActions.kt` (labels).
6. `ScreensSemanticsTest.kt` (`runComposeUiTest`, `TestHost`):
   - `SeekBar(...)` (read its signature) with 60 000 of 120 000 ms: the node has `ProgressBarRangeInfo` with the current value and a `SetProgress` action, and invoking `SetProgress` calls the seek lambda.
   - `SubscriptionsScreen` with one seeded `Subscription("rss", "c1", "Alpha")` in grid and list layouts: exactly one node with text "Alpha" in the merged tree, it has `OnClick` with the `channel_open` label.
   - `SettingsScreen(library, SettingsSection.QUALITY, {}, null)` in `TestHost(shell = testShell(wide = true))`: a node with `SemanticsProperties.Heading` exists.
   - `SwitchRow("t", null, false) {}`: one node with `Role.Switch` and `ToggleableState.Off`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ScreensSemanticsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
for d in values values-pt values-zh; do test -f ui/src/commonMain/composeResources/$d/strings_a11y_screens.xml || exit 1; done
test "$(grep -c '<string ' ui/src/commonMain/composeResources/values/strings_a11y_screens.xml)" = "$(grep -c '<string ' ui/src/commonMain/composeResources/values-pt/strings_a11y_screens.xml)"
test "$(grep -c '<string ' ui/src/commonMain/composeResources/values/strings_a11y_screens.xml)" = "$(grep -c '<string ' ui/src/commonMain/composeResources/values-zh/strings_a11y_screens.xml)"
grep -q 'progressBarRangeInfo\|ProgressBarRangeInfo' ui/src/commonMain/kotlin/player/SeekBar.kt
grep -q 'isTraversalGroup' ui/src/commonMain/kotlin/DesktopShell.kt
```

## Risks
- This is a wide audit: keep each change to semantics modifiers and labels; do not restyle or restructure layouts.
- Merging a node that contains its own buttons is fine (buttons are merge boundaries), but `clearAndSetSemantics` on such a node would hide them: use it only on leaf content.
- Compose Desktop on Linux exposes little to AT-SPI; verify with the semantics tests, not by ear.
- Strings files must have the same keys in all three locales; the acceptance counts them.
- Do not edit the files listed under "Not in" (003.1 owns several of them in this wave).
