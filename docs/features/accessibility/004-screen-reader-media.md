---
id: 004.1
title: Screen-reader fixes - media cards and rows, shared components, navigation, Library, queue and player
wave: 004
depends_on: [003.1, 003.2]   # these files were edited by 003.1 in wave 003
---

## Goal
Grill decision 4 (second half): a media card or row is one screen-reader node that reads "title, channel, duration" (plus watched / downloaded / live / status when shown), plays on activate, and offers "Go to channel" and "More options" as actions; the shared components mark headings and app bars; navigation, Library, the queue and the player screen read correctly. With 003.2 this completes the audit.

## Scope
In: `Media.kt` (`MediaCard`, `MediaRow`, `Thumbnail`), `Components.kt` (`SectionHeader`, `AppBar`, `EmptyState`, `Avatar`, `ReorderButtons`, `ChipRow`), `App.kt` (navigation bar/rail items), `LibraryScreen.kt` (section tabs), `PlaylistsSection.kt` (playlist card/row one node), `player/QueuePanel.kt`, `player/PlayerScreen.kt` (controls), `TypeArt.kt` (decorative art cleared), one new strings file per locale, a ui test.
Not in: the files 003.2 covered, visual changes, a Linux AT-SPI bridge.

## Files
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/Components.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`
- `ui/src/commonMain/kotlin/player/QueuePanel.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/TypeArt.kt`
- `ui/src/commonMain/composeResources/values/strings_a11y_media.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_a11y_media.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_a11y_media.xml` (new)
- `ui/src/jvmTest/kotlin/MediaSemanticsTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/accessibility/grill.md` (decision 4), `docs/features/accessibility/003-screen-reader-screens.md` (the audit rules; apply the same ones here), `ui/src/jvmTest/kotlin/TestHost.kt` (`testLibrary()`, `TestHost` which already provides a fake `LocalPlayerUi`, `testShell(openChannel = ...)`), `Media.kt` (`mediaGestures`, `channelClick`, `creatorLink`, `MenuState`, `ItemMenu`, `Thumbnail`, `MediaCard`, `MediaRow`, `MediaEntry`), `FeedScreen.kt` (`duration(s)`, `metaLine`; read only). New labels go in `strings_a11y_media.xml` with the prefix `a11y_media_` and pt-BR / zh-CN translations. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. Strings: `a11y_media_live` (Live / Ao vivo / 直播), `a11y_media_more` (More options / Mais opções / 更多选项) and any you need below; reuse `media_watched`, `dlmenu_badge`, `channel_open`, `common_more` where they already say it.
2. `Media.kt`: `@Composable internal fun mediaDescription(title: String, meta: String?, durationSeconds: Long?, live: Boolean, watched: Boolean, downloaded: Boolean, status: String?): String` = the non-null parts joined with ", ": title, meta (channel line), `duration(durationSeconds)` or the live label, the watched label, the downloaded label, status.
   `MediaCard` and `MediaRow`: the root `Box` (already clickable through `mediaGestures`, so a merge boundary) gets `.semantics { contentDescription = mediaDescription(...); role = Role.Button; customActions = listOfNotNull(channel?.let { CustomAccessibilityAction(<channel_open>) { it(); true } }, CustomAccessibilityAction(<a11y_media_more>) { menu.atButton = true; true }) }`; the content inside (`Thumbnail` call site, title `Text`, meta `Text`, status `Text`) gets `Modifier.clearAndSetSemantics {}` so the merged node reads the description once. The meta `Text`'s `channelClick` stays for pointer users; its action is the custom action for screen readers. The overflow `IconAction` stays outside the cleared modifiers, its own focusable node after the card. `mediaGestures`' `combinedClickable` gets `onClickLabel` = the existing play label if there is one in the strings (grep `play`), else add `a11y_media_play` (Play / Reproduzir / 播放).
   `Thumbnail`: badge icons keep their labels for callers that show a bare thumbnail; inside cards they are cleared by the step above.
3. `Components.kt`: `SectionHeader` → `Modifier.semantics { heading() }`; `AppBar`: the title `Text` gets `heading()`, and the bar row/`TopAppBar` is `isTraversalGroup = true` so back → title → actions read in order; `EmptyState`: the decorative icon stays null, the message is a live region (`liveRegion = LiveRegionMode.Polite`) so a list that turns empty is announced; `Avatar`: when it shows only an initial, `clearAndSetSemantics {}` on the initial (callers put the name beside it), and `contentDescription = null` on the image (already); `ReorderButtons` labels exist (check); `ChipRow` is a traversal group.
4. `App.kt`: navigation bar and rail items have `Icon(d.icon, null)` with a text label (fine); the download count badge reads as part of the Library item (`BadgedBox` badge text gets a description via `a11y_media_downloads_active` "%1$d downloads in progress"); the Settings rail item is fine.
5. `LibraryScreen.kt`: `SectionTabs` toggle buttons are `Role.Tab` (not `RadioButton`) with `selected` state, inside a row with `selectableGroup()`; Queue rows go through `MediaRow` (step 2). `PlaylistsSection.kt`: `PlaylistCard`/`PlaylistRow` roots are one node: `contentDescription` = label + count (`playlists_count`), `role = Role.Button`, mosaic and badge cleared; the overflow button stays separate.
6. `player/QueuePanel.kt`: rows are `MediaRow` (step 2); the "now playing" row, if marked visually, says so in `status`. `player/PlayerScreen.kt`: every control in `Controls` has a label that reflects state (play/pause, fullscreen/exit, theater, panel open/closed, captions); the controls overlay is a traversal group; when controls auto-hide, they must not hide from a screen reader focus in progress: keep `controlsVisible` true while any control is focused (`onFocusChanged` on the overlay). `TypeArt.kt`: vinyl/waveform art is decorative (`clearAndSetSemantics {}`), `PulsingLiveDot` cleared (the live label says it).
7. `MediaSemanticsTest.kt` (`runComposeUiTest`, `TestHost`): an item `PlayItem("s", "i1", ContentType.VIDEO, "Title", "u", creatorId = "c", creatorName = "Channel", durationSeconds = 754)`:
   - `MediaCard(item, onClick = { played = true }, meta = "Channel")`: `onNodeWithContentDescription("Title, Channel, 12:34")` exists, has `Role.Button`, `performClick()` sets `played`; it has a custom action labelled `channel_open` that, invoked, calls the `testShell(openChannel = ...)` lambda; `onAllNodesWithText("Title")` (merged tree) has no separate node; a node with content description `common_more` exists separately.
   - `MediaRow(item, ...)`: same description.
   - `SectionHeader("Section")`: has `SemanticsProperties.Heading`. `AppBar("Screen", onBack = {})`: the "Screen" text node has `Heading`.
   - In a watched + downloaded card the description contains the `media_watched` and `dlmenu_badge` strings.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileAndroidMain :desktop:compileKotlinJvm :android:assembleDebug
grep -q 'fun mediaDescription' ui/src/commonMain/kotlin/Media.kt
grep -q 'heading()' ui/src/commonMain/kotlin/Components.kt
for d in values values-pt values-zh; do test -f ui/src/commonMain/composeResources/$d/strings_a11y_media.xml || exit 1; done
test "$(grep -c '<string ' ui/src/commonMain/composeResources/values/strings_a11y_media.xml)" = "$(grep -c '<string ' ui/src/commonMain/composeResources/values-zh/strings_a11y_media.xml)"
```

## Risks
- `clearAndSetSemantics` on a container would also hide the overflow button: apply it only to the thumbnail and the text nodes, never to the `Row`/`Column` that holds the `IconAction`.
- Custom actions need the `MenuState` reachable from the semantics block: build the actions inside the composable where `menu` is in scope.
- `duration()` lives in `FeedScreen.kt`; call it, do not move it.
- This is the last wave: the first acceptance line runs the whole ui test suite (001.1–004.1), so earlier tests must still pass.
