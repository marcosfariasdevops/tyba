---
id: 002.3
title: Groups - card grid with member avatars, and a two-column group editor on wide windows
wave: 002
depends_on: [001.1]
---

## Goal
Grill items 3 and 5 (merged: both edit `GroupsScreen.kt`).
- Groups screen: a grid of group cards instead of a centred 960dp list. Each card shows the member channels' avatars, the channel count and the content types (and sources); reorder and the Edit/Delete menu stay.
- Group editor: from `Sizes.twoPane` (1100dp) of screen width, two columns: the form (name, content types, sources, hint) on the left, the channels on the right as a grid of checkable avatars. Narrower keeps today's single column exactly.

## Scope
In: `GroupsScreen` and `GroupEditorScreen` in `GroupsScreen.kt`.
Not in: core/DAO changes (everything needed is already observed), `PlaylistsSection.kt` (copy its card pattern, do not edit it), `Theme.kt`/`Media.kt`/`Components.kt` (only use them), `UiShots.kt` (the existing `groups`, `groups-item-menu`, `group-editor*`, `empty-groups` shots cover this), new strings (reuse the existing `groups_*` ones).

## Files
- `ui/src/commonMain/kotlin/GroupsScreen.kt`

## Steps
Context: read `GroupsScreen.kt` in full; the card pattern in `PlaylistsSection.kt` (`PlaylistGrid`: `LazyVerticalGrid(GridCells.Adaptive(Sizes.playlistCard), ...)` with `contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg)`; `PlaylistCard`: clipped `largeIncreased` column with `hoverTone`, 16:9 art, title row with the 24dp menu slot); the channel cell pattern in `SubscriptionsScreen.kt` (~line 124: `GridCells.Adaptive(Sizes.channelCell)`, `Avatar(sub.name, sub.avatar, Sizes.avatarLarge)` with a small corner badge); `Components.kt` (`Avatar`, `ReorderButtons`, `SectionHeader`, `ChipRow`, `EmptyState`); `SettingsScreen.kt` `SwitchRow`; `Theme.kt` (`Sizes.twoPane`, `playlistCard`, `channelCell`, `avatar`, `avatarLarge`, `formMax`, `Spacing`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not commit `build/`.

1. Groups screen data: also observe `library.db.subscriptions().observe()` (`collectAsState(emptyList())`). For a group, its avatars are its members' subscriptions in member order (match on `source` + `creatorId`), or, when `g.allChannels`, the first subscriptions overall.
2. Replace the `LazyColumn` with `LazyVerticalGrid(GridCells.Adaptive(Sizes.playlistCard), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg))`, `itemsIndexed(groups, key = { _, g -> g.id })` → private `GroupCard`:
   - Outer `Column(Modifier.clip(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction)).clickable(interaction, LocalIndication.current) { onEdit(g.id) }.padding(Spacing.sm))` like `PlaylistCard` (the click must stay on the node that carries the group name: the `group-editor` shot clicks the text "Retro").
   - Art: `Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center)`: up to 4 avatars `Avatar(name, avatar, Sizes.avatarLarge)` in a `Row(horizontalArrangement = Arrangement.spacedBy(-Spacing.xl))` (overlapping), each wrapped with a 2dp `surfaceContainerHigh` border (`Modifier.border(2.dp, ..., CircleShape)`), and when there are more, a last circle of the same size (`secondaryContainer`) with the text `"+$extra"`. No members: `Icon(Icons.AutoMirrored.Outlined.Label, null)` in `outline` colour at ~35% of the height, like the empty playlist mosaic.
   - Title row (`Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically)`): `Column(Modifier.weight(1f))` with the name (`titleMedium`, 1 line) and the channel-count text exactly as today (`groups_all_channels` / `groups_no_channels` / `groups_one_channel` / `groups_n_channels`, `bodySmall`, `onSurfaceVariant`), then a second `bodySmall` line with the types and sources summary built as today (`groups_types_summary`, `groups_sources_summary`, joined with " · "), only when not empty, 1 line, ellipsis. Then `ReorderButtons(...)` exactly as today (up = earlier, down = later), then the `MoreVert` `IconAction` with the same `DropdownMenu` (Edit, Delete). Keep `common_more` as its description (the `groups-item-menu` shot clicks "More").
   - The delete `ConfirmDialog` and the empty state are unchanged.
3. Group editor: wrap the body in `BoxWithConstraints(Modifier.fillMaxSize())`; `val wide = maxWidth >= Sizes.twoPane`.
   - `!wide`: today's `LazyColumn` exactly.
   - `wide`: `Row(Modifier.fillMaxSize())`:
     - Left: `LazyColumn(Modifier.width(Sizes.formMax.coerceAtMost(maxWidth * 0.45f)).fillMaxHeight(), contentPadding = PaddingValues(bottom = Spacing.lg))` with the same items as today up to and including the hint text (name field, content types, sources, `groups_no_selection_any`). Move those items into a shared `LazyListScope` extension (or local lambdas) so both layouts use one copy.
     - `VerticalDivider()`.
     - Right: `Column(Modifier.weight(1f).fillMaxHeight())`: `SectionHeader(groups_channels)`, the `SwitchRow(groups_all_channels, groups_all_channels_hint, all)` as today, then when `!all` a `LazyVerticalGrid(GridCells.Adaptive(Sizes.channelCell), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg))` of `ChannelPick` cells (private composable): `Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).toggleable(checked, role = Role.Checkbox, onValueChange = { toggle() }).padding(Spacing.sm), horizontalAlignment = CenterHorizontally)`: `Box { Avatar(sub.name, sub.avatar, Sizes.avatarLarge); if (checked) Icon(Icons.Default.Check, null, Modifier.align(BottomEnd).background(primary, CircleShape).padding(2.dp).size(Spacing.lg), tint = onPrimary) }` with a 3dp `primary` `CircleShape` border on the avatar when checked; then the name (`titleSmall`, 2 lines, centred) and, when `also` is not empty, `groups_also_in` (`bodySmall`, `onSurfaceVariant`, 1 line, centred).
   - The app bar (Save), back/discard logic, error handling and `ConfirmDialog` are unchanged and shared by both layouts.
4. Build, then render and look: run the acceptance commands and open `build/shots/<size>/groups.png`, `groups-item-menu.png`, `group-editor.png`, `group-editor-new.png`, `group-editor-discard.png`, `empty-groups.png` for `desktop`, `tablet` and `phone` with the Read tool. Expected: desktop groups as cards several per row with overlapping avatars, counts, types; phone one card per row, readable; desktop editor two columns with a checkable avatar grid (Retro's members checked); tablet/phone editor as before. Fix and re-run if not.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew -q :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/GroupsScreen.kt
grep -q 'Sizes.playlistCard' ui/src/commonMain/kotlin/GroupsScreen.kt
grep -q 'Sizes.twoPane' ui/src/commonMain/kotlin/GroupsScreen.kt
grep -q 'Sizes.channelCell' ui/src/commonMain/kotlin/GroupsScreen.kt
grep -q 'ReorderButtons' ui/src/commonMain/kotlin/GroupsScreen.kt
sh scripts/shots.sh 'group*'
sh scripts/shots.sh 'empty-groups'
```

## Risks
- Shots locate the group by clicking the text "Retro" with a click action, the menu by the description "More", the name field as the last text field, and leave via "Back": keep all four reachable.
- Negative `spacedBy` works in Compose but test it in the shot; if it misbehaves use `Modifier.offset(x = -Spacing.xl * i)` on each avatar.
- If the overlap looks wrong at `avatarLarge`, adjust the overlap with existing `Spacing` values, not the tokens (`Theme.kt` is not in this plan).
- Siblings 002.1, 002.2, 002.4 edit other files in parallel; touch only `GroupsScreen.kt`.
