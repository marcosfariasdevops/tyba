---
id: 001.2
title: Paged lists keep a viewport of placeholder slots keyed by absolute index while more pages exist (Feed, search results, section pages, channel videos)
wave: 001
depends_on: []
---

## Goal
Issue #249. A fast fling past the loaded items of a paged list must stay where it lands, over placeholders that fill in when the next page arrives, instead of snapping back to the last loaded row. Today the Feed has no placeholders at all (only `pagedFooter`), and elsewhere `moreSkeletons` adds two or three rows only while a page is loading, keyed `"skeleton$i"`: between pages they vanish (the list shrinks under the user) and when a page lands they move down (the anchor key moves away). Replace this with one shared helper: while the list has more pages (loading or not), a block of at least one viewport of placeholder slots follows the items, each slot keyed by its absolute position in the grid, so slot `n` is replaced in place by entry `n` when a page lands.

## Scope
In: a `more` flow on `PagedList` (sharedLogic), the shared `pagedTail` helper and its pure parts in `Media.kt`, using it in the Feed, the grouped search results, a section's page, a search's "See all" page and a channel's remote Videos tab; tests. This plan's last commit ends with `Closes #249`.
Not in: first-page loading skeletons (`loadingSkeletons` with `"skeleton$i"` keys stay as they are for an empty list), the search results layout and filters (plan 002.1 edits `BrowseResults.kt` next wave; keep your change there to the tail), Comments.

## Files
- `sharedLogic/src/commonMain/kotlin/library/PagePuller.kt`
- `sharedLogic/src/commonMain/kotlin/library/FeedPager.kt`
- `sharedLogic/src/commonMain/kotlin/library/SearchSession.kt`
- `sharedLogic/src/commonMain/kotlin/library/ChannelTabs.kt`
- `sharedLogic/src/commonMain/kotlin/library/BrowseCatalog.kt`
- `sharedLogic/src/commonMain/kotlin/player/Comments.kt`
- `sharedLogic/src/commonTest/kotlin/library/PagePullerTest.kt`
- `sharedUI/src/commonMain/kotlin/Media.kt`
- `sharedUI/src/commonMain/kotlin/FeedScreen.kt`
- `sharedUI/src/commonMain/kotlin/BrowseResults.kt`
- `sharedUI/src/commonMain/kotlin/BrowsePages.kt`
- `sharedUI/src/commonMain/kotlin/ChannelScreen.kt`
- `sharedUI/src/jvmTest/kotlin/PagedTailTest.kt` (new)

## Steps
Context: read `AGENTS.md`, the issue text above, `sharedLogic/src/commonMain/kotlin/library/PagePuller.kt` (`ListEnd`: `NONE` also while a page loads; `PagedList`; `PagePuller.update(hasMore, loading, loaded)`), `sharedUI/src/commonMain/kotlin/Media.kt` (`loadingSkeletons`, `moreSkeletons`, `pagedFooter`, `GridLayout`, `MediaGrid`, `SkeletonRow`, `SkeletonCard`), and the call sites: `SearchResults` in `BrowseResults.kt`, `BrowseSectionScreen` and `BrowseResultsScreen` in `BrowsePages.kt`, the `FeedView.ITEMS` branch of `FeedScreen.kt` (and its `LaunchedEffect(gridState)` near-end `snapshotFlow`), the remote-tab branch at the end of the channel body in `ChannelScreen.kt` (`state.loadingMore`, `b.end`, `b.holder`). `:sharedLogic` is in explicit API mode (`public` everywhere public). Comment style: KDoc on declarations; inline comments only `// why: <reason>`. Run Gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop`. Commit per step; messages end with `Refs #249`, the last one with `Closes #249`.

1. Reproduce first (red). `PagedTailTest.kt` (`sharedUI/src/jvmTest/kotlin`, `@OptIn(ExperimentalTestApi::class)`, `runDesktopComposeUiTest(400, 800)`, see `FeedPagingTest.kt` and `BrowseShelvesTest.kt`): a fake `PagedList` (MutableStateFlows for `end`, `loaded`, `more`; counts `nearEnd` calls), a `LazyGridState`, and a `MediaGrid(GridLayout(FeedDensity.LIST, 400.dp), state)` with `items(loaded, key = { "i/$it" }) { Text("Item $it", Modifier.height(80.dp)) }` followed by the tail. Scroll to a slot past the loaded items (`state.scrollToItem(loaded + 5)`), then land a page (raise `loaded` by 20, `more` stays true) and toggle loading (`end` NONE then AUTO); assert `state.firstVisibleItemIndex` is still `loaded + 5` (it did not jump back) and that the node "Item ${old loaded + 5}" is displayed. Also: with `more = false` no slot exists (`onAllNodesWithTag("slot")` is empty).
2. `PagePuller.kt`: add to `PagedList`
   ```kotlin
   /** More pages exist, whether one is loading now or not; placeholders hold their place while this is true. */
   public val more: StateFlow<Boolean>
   ```
   `PagePuller` keeps a `MutableStateFlow(false)` set from `update(hasMore, ...)` and exposes it as `more`. Every implementation delegates: `override val more: StateFlow<Boolean> get() = puller.more` in `FeedPager`, `SearchSession` (its class implementing `PagedList`), `ChannelTabs`, `BrowseCatalog`'s `OpenFeed`, `Comments.kt`'s list. `PagePullerTest.kt`: `more` follows `hasMore` and stays true while `loading` is true (where `end` is `NONE`), false once `hasMore` is false.
3. `Media.kt`, next to `pagedFooter`:
   ```kotlin
   /** How many placeholder slots follow a paged list: at least a viewport's worth, whole rows of [layout]'s columns. */
   internal fun trailingSlotCount(layout: GridLayout): Int = layout.columns * if (layout.list) 12 else 6

   /** The key of the placeholder at grid position [index]: by position, so the entry that lands at [index] takes the slot's place without moving the viewport. */
   internal fun slotKey(index: Int): String = "slot/$index"

   /** Whether [list]'s tail shows slots: more pages exist and none waits for a button press. */
   internal fun showsSlots(more: Boolean, end: ListEnd): Boolean = more && end != ListEnd.BUTTON && end != ListEnd.BUSY

   /**
    * The end of a paged grid: while [more] pages exist, [trailingSlotCount] skeleton slots keyed [slotKey] from [before] (the number of grid entries
    * emitted before the tail, headers included); the first slot coming into view tells [list] the end is near. With autoload off or a busy source,
    * the Load more button of [pagedFooter] instead.
    */
   internal fun LazyGridScope.pagedTail(list: PagedList, more: Boolean, end: ListEnd, before: Int, layout: GridLayout, portrait: Boolean = false, label: StringResource = Res.string.browse_load_more)
   ```
   Body: `if (showsSlots(more, end)) items(trailingSlotCount(layout), key = { slotKey(before + it) }, contentType = { "skeleton" }) { i -> Box(Modifier.testTag("slot")) { skeleton as loadingSkeletons draws it }; if (i == 0) { val loaded by list.loaded.collectAsState(); LaunchedEffect(loaded) { list.nearEnd() } } } else if (end != ListEnd.NONE) pagedFooter(list, label)`. Keep `moreSkeletons` only if a caller still needs it after step 4, else delete it. Keep `pagedFooter` and `loadingSkeletons`.
4. Use it at every paged call site (collect `val more by list.more.collectAsState()` next to the existing `end`):
   - `BrowseResults.kt` `SearchResults`: replace the `if (st.loading) moreSkeletons(layout) else if (end != ListEnd.NONE) pagedFooter(session.search)` block with `pagedTail(session.search, more, end, before, layout)`; `before` = 1 (head) + (1 if the channel strip shows) + for each group 1 + rows shown (`rows.take(rowsPerSource(groups.size)).size`). Compute it in a local `var` while emitting, or from the same expressions.
   - `BrowsePages.kt` `BrowseSectionScreen`: `pagedTail(feed, more, end, st.items.size, layout, portrait = section?.type == ContentType.COMIC)`; `BrowseResultsScreen`: `pagedTail(search, more, end, list.size, layout)`.
   - `FeedScreen.kt` `FeedView.ITEMS`: replace `if (feedEnd != ListEnd.NONE) pagedFooter(pager)` with `pagedTail(pager, more, feedEnd, before, layout)`, `before = days.sumOf { 1 + it.second.size }` (each day header plus its items). The existing `snapshotFlow` near-end effect stays (it now also sees the slots in `totalItemsCount`, which only pulls earlier; fine).
   - `ChannelScreen.kt` remote tabs: for `TabView.ITEMS` (the Videos-like tabs) use `pagedTail(b.holder, more, b.end, page.items.size, layout, label = Res.string.channel_load_more)`; keep the current `moreSkeletons` / `pagedFooter` code for the other tab views (community, posts, playlists). The local uploads branch above it (`list == null -> ...`) is not paged; leave it.
5. Unit tests of the pure parts in `PagedTailTest.kt`: `trailingSlotCount` (list with 1 column -> 12, grid with 3 columns -> 18), `slotKey(7) == "slot/7"`, `showsSlots` for every `ListEnd` with `more` true and false.
6. Run the acceptance commands, fix, commit (`Closes #249`).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedLogic:jvmTest --tests '*PagePullerTest*' --tests '*FeedPagerTest*' --tests '*BrowseCatalogTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedUI:jvmTest --tests '*PagedTailTest*' --tests '*FeedPagingTest*' --tests '*FeedScrollTest*' --tests '*BrowseSearchTest*' --tests '*BrowseShelvesTest*'
grep -q 'public val more: StateFlow<Boolean>' sharedLogic/src/commonMain/kotlin/library/PagePuller.kt
grep -q 'fun LazyGridScope.pagedTail' sharedUI/src/commonMain/kotlin/Media.kt
grep -q 'pagedTail(' sharedUI/src/commonMain/kotlin/FeedScreen.kt
grep -q 'pagedTail(' sharedUI/src/commonMain/kotlin/BrowseResults.kt
test "$(grep -c 'pagedTail(' sharedUI/src/commonMain/kotlin/BrowsePages.kt)" -ge 2
grep -q 'pagedTail(' sharedUI/src/commonMain/kotlin/ChannelScreen.kt
sh scripts/check.sh
mstack check
```

## Risks
- If an anchor key disappears, the lazy grid keeps the anchor's index; slot keys by grid position make the landing entry sit at exactly that index. A miscounted `before` shifts slots by a few cells; it still must never jump back to the last loaded row, which the test checks.
- `more` must stay true while a page loads (`end` is `NONE` then), otherwise the slots vanish between pages and the bug returns.
- The Feed reads its items from the database; check `FeedPagingTest` still reaches the last item (slots count in `totalItemsCount`).
- Other implementers of `PagedList` in tests: grep `PagedList` under `sharedLogic/src/commonTest` and `sharedUI/src/jvmTest` and add `more` to any fake.
