---
id: 003.1
title: Browse and source pages draw their real structure as skeletons on the first frame, replaced in place shelf by shelf
wave: 003
depends_on: [002.2, 002.3]
---

## Goal
Issue #248 item 6, the last part of #248. While the catalog loads, Browse shows two generic skeleton shelves (`view == null -> Column { repeat(2) { SkeletonShelf(env) } }` in `BrowseScreen`), and a source page shows only a loading bar. The installed sources, the stored pins (`BrowseShelvesPref`) and the cached shelf labels (`BrowseShelfLabelsPref`, plan 002.3) are known before any page arrives, so draw the real structure at once: the type chips, the type's source tiles, one shelf per pin with its real title and source (name, icon) and a skeleton row; on a source page its header, its pinned shelves (two rows when it has one pin, `shelfRows` from 002.2) and placeholder chips for the other sections. Each shelf is the same lazy item (same key, same grid state) before and after loading, so nothing reflows when shelves load in any order.

## Scope
In: a provisional `CatalogState` built from synchronously known state, labels on `CatalogView`, label fallbacks in `Shelf` and `shelvesOf`, the source page's chip placeholders, the three Browse screens using the provisional view, tests. This plan's last commit ends with `Closes #248`.
Not in: the catalog's loading logic (`sharedLogic`), the search results (002.1), the shelves' row count rule (002.2, reuse it), desktop row scrolling (001.1).

## Files
- `sharedUI/src/commonMain/kotlin/BrowseWhere.kt`
- `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt`
- `sharedUI/src/commonMain/kotlin/BrowseScreen.kt`
- `sharedUI/src/commonMain/kotlin/BrowsePages.kt`
- `sharedUI/src/jvmTest/kotlin/BrowseWhereTest.kt`
- `sharedUI/src/jvmTest/kotlin/BrowseShelvesTest.kt`

## Steps
Context: read `AGENTS.md` (settings only through `pref`, `set` or `rememberPref`), `docs/adr/0080-browse-by-type.md`, `docs/adr/0088-manage-shelves-by-type-and-source.md`, `sharedLogic/src/commonMain/kotlin/library/BrowseTypes.kt` (`ShelfPin`, `ShelfLabel`, `BrowseShelvesPref`, `BrowseShelfLabelsPref`, `BROWSE_TYPE_ORDER`), `sharedLogic/.../library/BrowseCatalog.kt` (`CatalogState`, `CatalogSource`, `CatalogSection`, `FeedState`), `sharedLogic/.../library/Distractions.kt` (`HideExploreFeedsPref`), `sharedLogic/.../extension/Sources.kt` (`BrowseSource.types`, `key`), `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt` (`CatalogView`, `rememberCatalogView`, `ShelfHeader`, `Shelf`, `ShelfRow`, `SkeletonShelf`, `HomeLoading`, `TypeHome`, `SourcePageBody`), `BrowseWhere.kt` (`sectionOf`, `shelvesOf`, `shelfRows`, `pickedType`), `BrowseScreen.kt` (`BrowseScreen`), `BrowsePages.kt` (`BrowseSourceScreen`, `BrowseSectionScreen`), `Components.kt` (`SkeletonBlock`), `Prefs.kt` (`rememberPref`: holds the stored value on the first frame), tests `BrowseWhereTest.kt`, `BrowseShelvesTest.kt`. Comment style: KDoc on declarations; inline comments only `// why: <reason>`. Run Gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop`. Commit per step; messages end with `Refs #248`, the last one with `Closes #248`.

1. Pure helpers in `BrowseWhere.kt`:
   ```kotlin
   /**
    * Browse before its catalog has loaded, from what is known at once: [sources] (the feedable ones), the stored [pins] (null: never edited, so the
    * shelves last shown, [labels], stand), and [labels]' types. Sections are not listed yet (null) and the state is loading.
    */
   internal fun provisionalCatalog(sources: List<BrowseSource>, pins: List<ShelfPin>?, labels: List<ShelfLabel>, hidden: Boolean): CatalogState
   // sources -> CatalogSource(s.key, s.types + label types of s's pins (non-null), sections = null, error = null), in the given order;
   // pins = (pins ?: labels.map { it.pin }).filter { it.sourceKey in source keys } (empty when hidden);
   // types = BROWSE_TYPE_ORDER filtered to types any of those sources has; loading = true.

   /** The type of [pin]'s shelf: its section's when known, else the one it showed last time ([labels]). */
   internal fun CatalogState.shelfType(pin: ShelfPin, labels: Map<ShelfPin, ShelfLabel>): ContentType?
   ```
   Change `shelvesOf(type)` to `shelvesOf(type, labels: Map<ShelfPin, ShelfLabel> = emptyMap())` filtering on `shelfType(it, labels) == type`; existing calls keep working.
2. `BrowseCatalogUi.kt`:
   - `CatalogView` gains `val labels: Map<ShelfPin, ShelfLabel> = emptyMap()` and `val provisional: Boolean = false` (last, with defaults, so the tests' hand-made views compile).
   - `rememberCatalogView(library: Library, session: BrowseSession, feedable: List<BrowseSource>): CatalogView` (no longer nullable): reads `rememberPref(library, BrowseShelvesPref)`, `rememberPref(library, BrowseShelfLabelsPref)` and `rememberPref(library, HideExploreFeedsPref)`; when `session.catalog.state` is null it returns `CatalogView(provisionalCatalog(...), session.catalog::shelf, {}, { _, _ -> }, labels, provisional = true)` (shelf flows of a provisional view are the catalog's own, so a shelf that starts loading keeps its flow), else today's view plus `labels`. `labels` = `labelList.associateBy { it.pin }`, remembered on the list.
   - `ShelfHeader(title: String?, ...)`: a null or blank title draws `SkeletonBlock(Modifier.size(width = 160.dp, height = 20.dp))` in its place (the source line still shows).
   - `Shelf`: `title` = the section's title, else `view.labels[pin]?.title` (both through `texts.of(...)` as today), else null; the row's type = `view.state.shelfType(pin, view.labels)`. The pin toggle shows only when `pinToggle && !view.provisional`.
   - `TypeHome`: `val shelves = view.state.shelvesOf(type, view.labels)`; keep the item keys `"${it.sourceKey}/${it.sectionId}"` and `contentType "shelf"`; the trailing `"loading"` `SkeletonShelf` shows only while `view.state.loading && view.labels.isEmpty()` (the very first run, when no label is cached yet).
   - `SourcePageBody`: while `source.sections == null && source.error == null`, draw in place of the chip row a `Row(Modifier.padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm))` of three `SkeletonBlock(Modifier.testTag("chip-skeleton").size(width = 96.dp, height = 32.dp), MaterialTheme.shapes.small)`; the pin hint (`pins.isEmpty() && source.sections != null`) is unchanged; shelves keep `rows = shelfRows(pins.size)` from 002.2.
3. Screens:
   - `BrowseScreen`: `val view = rememberCatalogView(library, session, feedable)`; the Manage button needs `!view.provisional`; the type bar header shows `view.state.types` as today (now also before loading); drop the `view == null -> Column { repeat(2) { SkeletonShelf(env) } }` branch (the `type == null -> HomeLoading` branch still covers a first run with nothing cached); `ManageShelves` opens only for a non-provisional view. All other `view != null` checks become plain uses.
   - `BrowseSourceScreen` (`BrowsePages.kt`): with the non-null view, `cat` comes from the provisional state too, so `SourcePageBody` draws at once; keep `LoadingBar(true)` while `view.provisional || (cat.sections == null && cat.error == null)`; when `cat` is null (source not feedable) keep today's `LoadingBar(true)`.
   - `BrowseSectionScreen`: use the non-null view; its title may fall back to `view.labels[pin]?.title`; the pin action shows only for a non-provisional view.
4. Tests:
   - `BrowseWhereTest`: `provisionalCatalog` with `pins = null` takes the labels' order; drops pins of sources that are not installed; a source's types are its declared ones plus its labels' types; `hidden = true` gives no pins and `hidden`; `shelvesOf(type, labels)` includes a pin whose section is not listed yet when its label's type matches, and a listed section's own type wins over its label.
   - `BrowseShelvesTest` (hand-made `CatalogView`s as the file already does, `runDesktopComposeUiTest(400, 800)`):
     a. `TypeHome` over a provisional state (source `a` with `sections = null`, pin `a/s1`, label "Trending" VIDEO, shelf flow loading) shows "Trending" and the source name "Alpha" before anything loads; then the same composition switched to the loaded view (`mutableStateOf` swap, as `beforeAnyTypeIsKnown...` does) still shows "Trending" and now the card "Card of s1", and the grid's first visible item index did not change.
     b. `SourcePageBody` over a provisional source with one labeled pin shows the label title, at least one node tagged `chip-skeleton`, and no pin toggle (no node with the "Unpin" description); with sections listed, no `chip-skeleton` remains.
5. Run the acceptance commands, fix, commit (`Closes #248`).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedUI:jvmTest --tests '*BrowseWhereTest*' --tests '*BrowseShelvesTest*' --tests '*BrowseSessionTest*' --tests '*BrowseSearchTest*' --tests '*ScreensSemanticsTest*'
grep -q 'internal fun provisionalCatalog' sharedUI/src/commonMain/kotlin/BrowseWhere.kt
grep -q 'BrowseShelfLabelsPref' sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt
grep -q 'chip-skeleton' sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt
! grep -q 'repeat(2) { SkeletonShelf(env) } }' sharedUI/src/commonMain/kotlin/BrowseScreen.kt
sh scripts/check.sh
mstack check
```

## Risks
- A provisional view must never edit pins: toggles and moves are no-ops and the Manage button and pin toggles are hidden until the real catalog arrives.
- A stored pin whose section has since gone shows as a skeleton shelf until the sections list; the real state then drops it (the label cache drops it too, 002.3). That brief shelf is acceptable; do not wait for the catalog to draw the rest.
- With Explore feeds hidden (`HideExploreFeedsPref`) the provisional state must already say `hidden`, or shelves flash before the message.
- Keep the shelf item keys identical between the provisional and the loaded view; that is what makes the swap happen in place.
