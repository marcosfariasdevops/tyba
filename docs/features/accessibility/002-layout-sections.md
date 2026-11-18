---
id: 002.1
title: Grid/list layout for playlists, playlist contents, Subscriptions and Groups
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Grill decision 1: the layout button (the same centred dialog the Feed uses) appears on the playlists list, a local playlist's contents, Subscriptions and Groups, each stored separately; each section draws both a grid and a list form.

## Scope
In: `PlaylistsSection.kt`, `SubscriptionsScreen.kt`, `GroupsScreen.kt` (the groups list only; the group editor's channel picker stays a grid), a ui test. Cards drawn here get `contrastOutline` (001.1) so high contrast (002.2) outlines them.
Not in: Library Queue (stays list-only), screen-reader work on these screens (003.2 / 004.1), animation changes (003.1), `Media.kt` (002.2 owns it in this wave). No new strings (the layout strings exist).

## Files
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `ui/src/commonMain/kotlin/GroupsScreen.kt`
- `ui/src/jvmTest/kotlin/LayoutSectionsTest.kt` (new)

## Steps
Context (merged before this wave): 001.2 added `LayoutScreen.PLAYLISTS`, `PLAYLIST`, `SUBSCRIPTIONS`, `GROUPS`, `LayoutScreen.columnsFor(density, widthDp)` and made `LayoutAction(library, screen, current, width)` size its slider per screen; 001.1 added `Modifier.contrastOutline(shape)` (`ui/.../Accessibility.kt`) and `ui/src/jvmTest/kotlin/TestHost.kt` (`testLibrary()`, `TestHost`, `testShell`). Read `AGENTS.md`, `docs/features/accessibility/grill.md`, `core/.../library/FeedDensity.kt`, `ui/src/commonMain/kotlin/Media.kt` (`LayoutAction`, `GridLayout`, `MediaGrid`, `MediaEntry`, `MediaRow`, `loadingSkeletons`; read only), `FeedScreen.kt` (how a screen gets `width` from `BoxWithConstraints` and calls `LayoutAction`), `Components.kt` (`AppBar`, `BarAction`, `Avatar`, `SkeletonRow`, `SkeletonCard`; read only), the three files above. UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

Pattern for each section: `val density by remember { library.density(LayoutScreen.X) }.collectAsState(null)`; `val d = density ?: LayoutScreen.X.default`; `LayoutAction(library, LayoutScreen.X, density, width)` first in the bar's actions; grid form `LazyVerticalGrid(GridCells.Fixed(LayoutScreen.X.columnsFor(d, width.value.toInt())), ...)` (replacing `GridCells.Adaptive`, so the button's column count is what shows); list form the same `Fixed(columnsFor(d, w))` grid holding rows (list auto adds a column per ~480dp). Keep the existing content padding.

1. `PlaylistsSection.kt`, list view (`open == null`): screen `PLAYLISTS`. `PlaylistGrid` takes the columns. Grid form keeps `PlaylistCard`; list form uses a new `PlaylistRow(s, onClick, onRename, onDelete)`: a `Sizes.rowThumbnail`-wide 16:9 `PlaylistMosaic` clipped `MaterialTheme.shapes.medium` with the count badge, then label (`titleMedium`, 1 line) and the creators/count line (`bodySmall`), then the same overflow menu for user playlists; row padding like `MediaRow` (start `Spacing.gutter`, vertical `Spacing.sm`), `hoverTone` background, `clickable`. Skeletons: `SkeletonRow()` in list form, `SkeletonCard()` in grid form. Add `Modifier.testTag("playlist-card")` / `testTag("playlist-row")` on the two root nodes and `.contrastOutline(MaterialTheme.shapes.largeIncreased)` on the card's root (after `clip`).
2. `PlaylistsSection.kt`, contents view: screen `PLAYLIST`; replace `GridLayout(FeedDensity.LIST, width)` with `GridLayout(d, width)`; `LayoutAction(library, LayoutScreen.PLAYLIST, density, width)` before Play all in the `AppBar`; entries render through `MediaEntry(item, { onPlay(item) }, layout, actions = listOf(<remove action>))` wrapped in `Box(Modifier.animateItem())` (MediaEntry has no modifier parameter; do not change `Media.kt`).
3. `SubscriptionsScreen.kt`: screen `SUBSCRIPTIONS`. Wrap the screen's `Column` in `BoxWithConstraints(Modifier.fillMaxSize())` for `width` (as `FeedScreen` does). Extract the existing cell's gesture modifier (right-click + `combinedClickable` long-press menu) and its `DropdownMenu` into private helpers so both forms share them. Grid form: the existing avatar cell. List form: a new private `ChannelRow`: `Avatar(sub.name, sub.avatar)` (40dp) with the always-archive mark, then a column with the name (`bodyLarge`, 1 line) and the source label (`bodyMedium`, `onSurfaceVariant`), then `CategoryIcons` if any; padding start `Spacing.gutter`, end `Spacing.gutter`, vertical `Spacing.sm`; same click/long-press/right-click. Tags `channel-cell` / `channel-row`.
4. `GroupsScreen.kt` (`GroupsScreen`, the list): screen `GROUPS`; wrap in `BoxWithConstraints` for `width`; `LayoutAction` before the add `IconAction`. Grid form: `GroupCard` (add `.contrastOutline(MaterialTheme.shapes.largeIncreased)`). List form: a new private `GroupRow` with up to 3 overlapping `Avatar`s (`Sizes.avatar`, same "+n" rule as `GroupCard`, or the label icon when empty), name, channels line and summary, then `ReorderButtons` and the overflow menu; same `clickable(onEdit)`. Tags `group-card` / `group-row`. The group editor (`GroupEditorScreen`, `ChannelPick`) is unchanged.
5. `LayoutSectionsTest.kt` (`runComposeUiTest`, `TestHost`): seed with `library.createPlaylist("Road trip")`, `library.db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))` and `library.createGroup(...)` (read its signature in `core/.../library/Groups.kt`) inside `runBlocking` before `setContent`. For each of PLAYLISTS, SUBSCRIPTIONS, GROUPS: with the stored density `FeedDensity.LIST` the `*-row` tag exists and the `*-card`/`*-cell` tag does not; with `FeedDensity.AUTO` the reverse. Render `PlaylistsSection(library, {}, 800.dp, {})`, `SubscriptionsScreen(library, onManageGroups = {})`, `GroupsScreen(library, onEdit = {}, onBack = {})` (check exact signatures). Also: opening the playlist (click the "Road trip" node) shows the layout button (`onNodeWithContentDescription(<layout_title string>)` exists; get it with `runBlocking { getString(Res.string.layout_title) }`).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*LayoutSectionsTest*'
grep -q 'LayoutScreen.PLAYLISTS' ui/src/commonMain/kotlin/PlaylistsSection.kt
grep -q 'LayoutScreen.PLAYLIST,' ui/src/commonMain/kotlin/PlaylistsSection.kt
grep -q 'LayoutScreen.SUBSCRIPTIONS' ui/src/commonMain/kotlin/SubscriptionsScreen.kt
grep -q 'LayoutScreen.GROUPS' ui/src/commonMain/kotlin/GroupsScreen.kt
! grep -n 'GridCells.Adaptive(Sizes.playlistCard)' ui/src/commonMain/kotlin/PlaylistsSection.kt
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/PlaylistsSection.kt ui/src/commonMain/kotlin/SubscriptionsScreen.kt ui/src/commonMain/kotlin/GroupsScreen.kt
```

## Risks
- Subscriptions' `AppBar` has filters and two actions; on a phone the extra layout icon must still fit (icons only below the desktop toolbar; check at 360dp in your head: back-less bar with 3 icons plus Settings and the accessibility button 002.3 adds = 5 icons, fits).
- `LazyVerticalGrid` keys stay as today so scroll position survives a layout switch.
- Do not edit `Media.kt`, `Theme.kt`, `Components.kt`, `App.kt`, `SettingsScreen.kt` or `DesktopShell.kt` (002.2 and 002.3 own them in this wave).
