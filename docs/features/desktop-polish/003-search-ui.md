---
id: 003.2
title: Browse - all sources merged with source badges and chips, channel chips, one search bar on desktop
wave: 003
depends_on: [001.1, 001.4, 002.1]
---

## Goal
Grill Q4, Q5 and Q6 in Browse:
- Q4: one query searches every searchable source; the results are merged; each card shows a source badge; source chips filter the merged results (default "All").
- Q5: a row of channel chips above the videos: distinct creators from the results plus subscriptions whose name matches the query; a chip opens the channel page (002.1).
- Q6: on the desktop header layout the header search is the only search bar; it drives Browse, and Browse hides its own field. Android (and the narrow desktop rail layout, which has no header) keeps the in-screen field.

## Scope
In: `BrowseScreen.kt`, the header `SearchField` in `DesktopShell.kt`, Browse strings, `navigation.md`.
Not in: the extension API (no `searchCreators`; grill Q5), core search (001.4, merged), the channel page (002.1, merged).

## Files
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/kotlin/DesktopShell.kt`
- `ui/src/commonMain/composeResources/values/strings_browse.xml`
- `docs/features/ui/navigation.md`

## Steps
Context (merged before this wave): `Library.searchAll(query, sources, cursors)`, `SearchPage`, `SourcedItem` (`core/.../library/Browse.kt`, 001.4); `Shell.openChannel(ChannelRoute(source, creatorId, name, avatar))` and `ChannelRoute` (`ChannelScreen.kt`, 002.1); `MediaEntry(..., badge = ...)` (002.1); the header and `WindowControls` (001.1). Read `AGENTS.md`, `BrowseScreen.kt`, `DesktopShell.kt` (`SearchField`), `App.kt` (`onSearch` sets `shell.pendingSearch` and selects Browse; `shell.topNav` is true only in the desktop header layout), `Components.kt` (`ChipRow`, `Avatar`, `EmptyState`) and `FeedScreen.kt` (`FilterChip` with a check icon). All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_browse.xml`, add: `browse_hint_all` = `Search all sources`, `browse_all` = `All`, `browse_source_failed` = `%1$s: %2$s`, `browse_use_header` = `Search with the bar at the top`, `browse_channels` = `Channels`. `browse_hint` stays unused if nothing else needs it (remove it only if no file references it).
2. `BrowseScreen.kt`:
   - Drop `picked`/`source`. `searchable` stays the list of installed extensions with `SEARCH`. State: `query` (saveable), `results: List<SourcedItem>?`, `cursors: Map<String, String>`, `failed: Map<String, String>`, `loading`, `error`, `filter: String?` (saveable; null = All).
   - `run(more)`: `library.searchAll(query.trim(), searchable.map { it.id }, if (more) cursors else null)`; append on `more`; keep `cursors`/`failed` from the page; `error` only when every source failed (then the joined messages).
   - `LaunchedEffect(shell.pendingSearch, searchable.isNotEmpty())`: as today, but with no source pick; reset `filter` to null on a new query.
   - Field: `if (!shell.topNav) OutlinedTextField(...)` as today with placeholder `browse_hint_all`. When `shell.topNav` and no search has run yet, `EmptyState(Icons.Default.Search, browse_use_header)`.
   - Source chips (when `searchable.size > 1` and results exist): `ChipRow { FilterChip(filter == null, { filter = null }, browse_all); searchable.forEach { FilterChip(filter == it.id, { filter = it.id }, it.name) } }`. They filter the merged list only; no new search.
   - Failed sources: one line per entry of `failed` under the chips (`browse_source_failed` with the extension name), `error` colour, `bodySmall`.
   - Channel chips (Q5), above the grid, from the filtered list: subscriptions (`subs`) whose `name` contains the trimmed query (ignore case) and whose source passes the filter, then distinct `(source, creator.id)` of the result items in result order, de-duplicated, at most 20. Each an `AssistChip` with `Avatar(name, avatar, 24.dp)` as leading icon and the name as label, `onClick = { shell.openChannel(ChannelRoute(source, id, name, avatar)) }`. Row hidden when empty.
   - Grid: items of the filtered list, key `"${source}/${item.id}"`; `MediaEntry(..., badge = <extension name of source>)`; the subscribe action as today but with the item's own source. "Load more" while `cursors` is non-empty.
3. `DesktopShell.kt` `SearchField`: keep the text after submit (do not clear `query`), so the header shows what Browse is showing; Escape while focused clears it.
4. `docs/features/ui/navigation.md`:
   - Browse (item 4): searches every installed searchable extension at once, merged, with source chips (default All), a source badge per result, and channel chips (creators in the results plus matching subscriptions).
   - "Desktop header": its search field is the only search bar there (Browse hides its own field); it no longer uses "the first searchable extension".
   - New short section "Channel page": opened from any creator name, a subscription card, a channel chip or the player; banner, avatar, subscribers, description, Subscribe/Unsubscribe and uploads; sources without a creator page show the channel's feed items.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/BrowseScreen.kt ui/src/commonMain/kotlin/DesktopShell.kt
grep -q 'searchAll' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'openChannel' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'badge =' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'shell.topNav' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'browse_all' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -qi 'channel page' docs/features/ui/navigation.md
```

## Risks
- One slow source holds the whole page until it answers or times out (001.4); show the progress bar the whole time, and keep earlier results on screen during "Load more".
- Two sources can return the same creator id; chips are keyed by `(source, id)`, not id alone.
- Do not edit `Media.kt` or `PlayerScreen.kt` (003.1 owns them in this wave).
