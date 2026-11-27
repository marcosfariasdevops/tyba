---
id: 002.2
title: A source page with exactly one pinned section shows its shelf two rows tall
wave: 002
depends_on: [001.1]
---

## Goal
Issue #248 item 1. Opening a source whose only pinned section is, say, "Popular" shows one row of cards and the rest of the page empty. When a source page has exactly one pinned section, its shelf shows two rows of cards that scroll sideways together (same card width); with two or more pinned sections each keeps one row. Browse's home (a type's shelves) is unchanged. Skeletons of that shelf are two rows as well.

## Scope
In: a pure `shelfRows(pinCount)`, a `rows` parameter on `Shelf` and `ShelfRow`, the two-row layout and its skeletons, the source page passing it, tests.
Not in: Browse home shelves (always one row), the skeletons drawn before the catalog loads (plan 003.1 builds those on top of this `rows` parameter), the shelf's desktop scrolling frame (001.1 wrapped `ShelfRow`'s `LazyRow` in `HorizontalScrollFrame`; keep it around the two-row layout too).

## Files
- `sharedUI/src/commonMain/kotlin/BrowseWhere.kt`
- `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt`
- `sharedUI/src/jvmTest/kotlin/BrowseWhereTest.kt`
- `sharedUI/src/jvmTest/kotlin/BrowseShelvesTest.kt`

## Steps
Context: read `AGENTS.md`, `docs/adr/0080-browse-by-type.md`, `docs/adr/0088-manage-shelves-by-type-and-source.md`, `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt` (`ShelfRow`, `Shelf`, `SkeletonShelf`, `SourcePageBody`, `TypeHome`), `sharedUI/src/commonMain/kotlin/BrowseWhere.kt` (small pure helpers such as `rowsPerSource`), `sharedUI/src/commonMain/kotlin/HorizontalScrollFrame.kt` (from 001.1), tests `BrowseWhereTest.kt` and `BrowseShelvesTest.kt` (the hand-made `CatalogView`). Comment style: KDoc on declarations; inline comments only `// why: <reason>`. Run Gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop`. Commit per step; messages end with `Refs #248`.

1. `BrowseWhere.kt`:
   ```kotlin
   /** How many rows of cards a source page's shelves show: two when the page has a single pinned section, so it fills the page; else one each. */
   internal fun shelfRows(pinCount: Int): Int = if (pinCount == 1) 2 else 1
   ```
   `BrowseWhereTest`: 0 -> 1, 1 -> 2, 2 -> 1, 5 -> 1.
2. `BrowseCatalogUi.kt`:
   - `ShelfRow(feed, type, env, rows: Int = 1)`. With `rows == 1` it stays exactly as today. With `rows == 2` lay the cards out column by column, two per column: keep the `LazyRow` (and its `HorizontalScrollFrame` and `LazyListState`) and emit `items(feed.items.chunked(2), key = { "${it.first().key}/${it.first().item.id}" }) { pair -> Column(Modifier.width(cardW + Spacing.sm * 2)) { pair.forEach { card } } }`, where the card is the same `SourcedEntry(...)` call as today. The loading skeleton is `items(6) { Column(width) { repeat(2) { SkeletonCard(...) } } }`.
     Put this reason above it as a `// why:` comment: a `LazyHorizontalGrid` inside the page's vertical lazy grid needs a fixed height, and a card's height depends on its text; columns of two cards in a row give the same two-row grid without one (the grill's "two-row `LazyHorizontalGrid`", built this way).
   - `Shelf(..., rows: Int = 1)` passes it to `ShelfRow`.
   - `SourcePageBody`: `val rows = shelfRows(pins.size)` and `Shelf(view, pin, env, ..., showSource = false, pinToggle = true, rows = rows)`.
   - `SkeletonShelf(env, type, rows: Int = 1)` passes it to `ShelfRow(FeedState(), type, env, rows)`; current callers keep one row.
   - `TypeHome` is not changed.
3. `BrowseShelvesTest`: with the existing `tube` source and one pin (`view()`), the source page shows both "Card of s1" items of a two-item first page side by side vertically: build a view whose `shelf` returns two items for the pin and assert both cards exist and the second card's top is below the first's (`onNode(card(...)).getBoundsInRoot()`), i.e. they sit in one column; with two pins (`view(listOf(ShelfPin("a","s1"), ShelfPin("a","s2")))`) each shelf's two cards sit side by side (same top). Keep existing tests passing.
4. Run the acceptance commands, fix, commit.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedUI:jvmTest --tests '*BrowseWhereTest*' --tests '*BrowseShelvesTest*' --tests '*HorizontalScrollFrameTest*'
grep -q 'internal fun shelfRows(pinCount: Int): Int' sharedUI/src/commonMain/kotlin/BrowseWhere.kt
grep -q 'shelfRows(pins.size)' sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt
grep -q 'chunked(2)' sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt
grep -q 'HorizontalScrollFrame(' sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt
sh scripts/check.sh
mstack check
```

## Risks
- Cards in one column may differ in height (titles of one or two lines); align each column `Top` and let the taller card set the column height.
- Keys: a two-card column is keyed by its first card; a page that reorders items re-keys columns, which is fine for a first page.
- 002.1 runs beside you; it does not touch `BrowseCatalogUi.kt` or `BrowseWhere.kt`. 003.1 edits both files after you merge.
