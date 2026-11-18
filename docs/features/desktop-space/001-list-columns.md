---
id: 001.1
title: List mode uses two columns of rows on wide windows; the batch's new Sizes tokens
wave: 001
depends_on: []
---

## Goal
Grill item 2: in list mode, `MediaGrid` stops capping rows at one centred `Sizes.listMax` (960dp) strip and shows 2 columns of rows from 1400dp of grid width. Feed, History, Downloads, Browse, Channel and Remote playlist list modes inherit it because they all build `GridLayout` + `MediaGrid`. Reorderable lists (the Library Queue) keep one column.

This plan also adds every new `Sizes` token the batch needs, so later waves never edit `Theme.kt` in parallel.

## Scope
In: `GridLayout` and `MediaGrid` in `Media.kt`; new tokens in `Theme.kt`; one line in `LibraryScreen.kt` (Queue opts out).
Not in: `core` (`feedColumns` stays as is: LIST is one column there; the UI decides list columns), card (non-list) layouts, `UiShots.kt` (existing shots cover this), any other screen file. Do not use the new tokens other than `listTwoColumns` here; wave 002 uses them.

## Files
- `ui/src/commonMain/kotlin/Theme.kt`
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`

## Steps
Context: read `Theme.kt` (`Sizes`, `Spacing`), `Media.kt` from `MediaRow` to the end (`GridLayout`, `MediaGrid`, `sectionHeader`, `loadingSkeletons`, `moreSkeletons`, `MediaEntry`), `core/src/commonMain/kotlin/library/FeedDensity.kt` (`feedColumns`), and `LibraryScreen.kt` `QueueSection`. Callers of `GridLayout`: `FeedScreen.kt`, `HistorySection.kt`, `DownloadsSection.kt`, `BrowseScreen.kt`, `ChannelScreen.kt`, `RemotePlaylistScreen.kt`, `PlaylistsSection.kt`, `LibraryScreen.kt`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not commit `build/`.

1. `Theme.kt`, in `Sizes`, next to the related tokens and commented like the others:
   ```kotlin
   val listTwoColumns = 1400.dp // from this grid width a list shows two columns of rows
   val twoPane = 1100.dp // from this content width a screen splits into two panes (Library Queue, group editor)
   val sidePanel = 360.dp // the expanded player's side panel on wide windows
   val postColumn = 440.dp // minimum width of a column of community posts
   ```
   Keep `listMax` (one list column's cap still uses it).
2. `Media.kt`, `GridLayout`: add a constructor parameter `multiColumnList: Boolean = true` (not a property unless needed). Columns become:
   ```kotlin
   val columns = if (list) (if (multiColumnList && width >= Sizes.listTwoColumns) 2 else 1) else feedColumns(density, width.value.toInt())
   ```
   `compact`, `large`, `inset` stay as they are (they are already `!list`-guarded).
3. `MediaGrid`: for a list, cap each column at `Sizes.listMax` and centre the whole block: `val listSide = maxOf(0.dp, (layout.width - Sizes.listMax * layout.columns) / 2)`. Update the `// why:` comment above `MediaGrid` to say a list is capped per column and centred, and goes to two columns on wide windows. Nothing else in the padding logic changes.
4. `LibraryScreen.kt` `QueueSection`: `GridLayout(FeedDensity.LIST, width, multiColumnList = false)` (the Up next rows have up/down reorder buttons; two columns would make the order ambiguous). Leave `PlaylistsSection.kt` alone (its detail list is not reorderable, two columns are fine there).
5. Check by reading: every full-width item in list-mode grids uses `span = { GridItemSpan(maxLineSpan) }` (`sectionHeader`, `sectionNote`, the channel header, error and "Load more" items); grep `GridLayout(` and `item(` in the callers listed above and fix none of them unless an item that must be full width lacks the span (report it in the commit message if you find one; only fix it if the fix is in `Media.kt`).
6. Build, then render and look: run the acceptance commands, then open `build/shots/desktop/feed-list.png`, `build/shots/desktop/library-history-list.png`, `build/shots/desktop/library-downloads.png` and the `phone/` and `tablet/` versions with the Read tool. Expected: desktop `feed-list` (≈1440dp wide) shows two columns of rows, each no wider than 960dp, artwork on the gutter; desktop History/Downloads (≈1200dp beside the Library side list) stay one centred column; phone and tablet look exactly as before (nothing below 1400dp of grid width changed). Fix anything that looks wrong and re-run.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew -q :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
grep -q 'listTwoColumns' ui/src/commonMain/kotlin/Theme.kt
grep -q 'twoPane' ui/src/commonMain/kotlin/Theme.kt
grep -q 'sidePanel' ui/src/commonMain/kotlin/Theme.kt
grep -q 'postColumn' ui/src/commonMain/kotlin/Theme.kt
grep -q 'multiColumnList = false' ui/src/commonMain/kotlin/LibraryScreen.kt
sh scripts/shots.sh 'feed-list*'
sh scripts/shots.sh 'library-*'
test -f build/shots/desktop/feed-list.png
```

## Risks
- Wave 002 (002.1 queue, 002.2 player, 002.3 groups, 002.4 community) relies on the token names `twoPane`, `sidePanel`, `postColumn` and on `GridLayout(..., multiColumnList = ...)`. Do not rename them.
- Unused `internal val`s compile fine; do not delete them as dead code.
- `LayoutAction` uses `feedColumns` to enable menu entries; LIST has `columns == null` there, so it stays enabled. Do not change `feedColumns`.
