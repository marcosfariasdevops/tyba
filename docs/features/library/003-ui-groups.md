---
id: 003.3
title: UI - Groups screen (create, rename, edit filters/channels, reorder, delete)
wave: 003
depends_on: [002.2, 002.5, 002.6]
---

## Goal
The Library > Groups tab: list groups in user order, reorder, delete, and a group editor for name, content-type and source filters and the channel list with "also in: X, Y" (grill §1-§3).

## Scope
In: `GroupsPane.kt` (replace the 002.6 stub, same signature) and its strings file.
Not in: drag-and-drop reordering (up/down buttons instead), the feed chip row (004.1), UI tests.

## Files
- `ui/src/commonMain/kotlin/GroupsPane.kt`
- `ui/src/commonMain/composeResources/values/strings_groups.xml`

## Steps
Context: `:ui` package `io.gitlab.marcosfariasdev.tyba.ui`, flat files; Material 3; every user-visible string in `strings_groups.xml` with keys prefixed `groups_` (`stringResource(Res.string.x, args)`, `import io.gitlab.marcosfariasdev.tyba.ui.resources.*`). Core (`io.gitlab.marcosfariasdev.tyba.core.library`): `db.groups().observe()`, `db.groups().observeMembers()`, `db.subscriptions().observe()`, `db.extensions().observeInstalled()` (for source labels: installed extension `name`; `rss` -> "Podcast / RSS"; else the id), `Group(id, name, position, types, sources, allChannels)`, `GroupMember`, `SubKey`, `Subscription.key`; from 002.2 `createGroup(name, types, sources, allChannels, members)`, `updateGroup(group, members)`, `deleteGroup(id)`, `moveGroup(id, toIndex)`, `alsoIn(key, editingGroupId, groups, members): List<String>`. Name rules throw `IllegalArgumentException` (blank / duplicate): show the message under the name field. `ContentType` values `VIDEO`, `LIVE`, `PODCAST` (from `io.gitlab.marcosfariasdev.tyba.extensionapi`) need localized labels. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. List mode: `LazyColumn` of `ListItem`s: name; supporting text summarizing "All channels" (when `allChannels`) or "N channels" ("No channels" at 0) plus active type/source filters; trailing up/down `IconButton`s (`Icons.Default.KeyboardArrowUp` / `KeyboardArrowDown`, disabled at the ends, with content descriptions from resources) calling `moveGroup(id, index ± 1)`, an edit button (`Icons.Default.Edit`) and a delete button (`Icons.Default.Delete`) with a confirm `AlertDialog`. An `ExtendedFloatingActionButton` "New group". Empty state text explaining groups.
2. Editor mode (state held in the pane, e.g. `var editing by remember { mutableStateOf<Group?>(null) }` plus a "new" flag; no nav route): a top row with back (`Icons.AutoMirrored.Filled.ArrowBack` if available in core icons, else `Icons.Default.ArrowBack`) and Save; name `OutlinedTextField`; "Content types" `FilterChip`s for the three types; "Sources" `FilterChip`s for every distinct subscription source; an explanation line "No selection means any" for types/sources; an "All channels" `Switch` (default off) which, when on, hides the channel picker; otherwise "Channels" as a `LazyColumn` of rows with a `Checkbox`, the channel name, and under it "Also in: X, Y" from `alsoIn(key, editing?.id, groups, members)` when non-empty. Save -> `createGroup` or `updateGroup` in `rememberCoroutineScope()`, back to the list on success.
3. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/GroupsPane.kt
```

## Risks
- Prefix all string keys with `groups_`: sibling plans add their own strings files and duplicate names only fail after merge.
- Do not edit `LibraryScreen.kt`, `App.kt` or `strings.xml`.
