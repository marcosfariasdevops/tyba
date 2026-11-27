---
id: 001.1
title: "Reader: the chapter transition is a stop; pages show a loading state"
wave: 001
depends_on: []
---

## Goal
Issue #253, two reader bugs.
1. Reaching the end of a chapter, the transition page ("Finished X / Next: Y") flashes and the next chapter opens by itself as soon as its first image is ready. Make the transition page a real stop: landing on it never opens the next chapter; one more forward turn from it (swipe, edge tap, key, wheel, or scrolling past the footer in vertical mode) opens it; the "Read next" button stays. A re-pair of the spreads while the user is on the end page keeps the user on it.
2. Paged modes draw nothing until a page image loads, so the user cannot tell a pending single page or spread from an empty one. Show a placeholder (portrait box on `surfaceContainer` with a `LoadingIndicator`) per page, and per slot in a spread, until the image loads; errors keep the existing per-slot Retry.

## Scope
In: the reader in `sharedUI/src/commonMain/kotlin/reader/`, its pure helpers and tests, one new string, ADR 0096 (this changes ADR 0069's "with nothing missing the next chapter opens by itself").
Not in: pairing rules (`readerLayout` stays as is; unknown size = portrait), vertical-mode placeholders (already there in `VerticalReader.kt` `ColumnPiece`), downloads, settings.

## Files
- `sharedUI/src/commonMain/kotlin/reader/ReaderScreen.kt`
- `sharedUI/src/commonMain/kotlin/reader/ReaderLayout.kt`
- `sharedUI/src/commonMain/kotlin/reader/PagedReader.kt`
- `sharedUI/src/commonMain/kotlin/reader/TransitionPage.kt`
- `sharedUI/src/commonMain/kotlin/reader/VerticalReader.kt`
- `sharedUI/src/jvmTest/kotlin/ReaderLayoutTest.kt`
- `sharedUI/src/jvmTest/kotlin/ReaderTransitionTest.kt` (new)
- `sharedUI/src/commonMain/composeResources/values/strings_reader.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_reader.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_reader.xml`
- `docs/adr/0096-chapter-transition-is-a-stop.md` (new)
- `docs/adr/0069-image-sources-and-the-reader.md`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #253`, except the last commit of this plan, which ends with `Closes #253`.
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.

### Where things are today (verified)
- `ReaderScreen.kt`, private composable `Pages(...)`: `var atEnd by remember { mutableStateOf(false) }`; the auto-open is
  `LaunchedEffect(atEnd, next, ends.end.missing) { if (atEnd && next != null && ends.end.missing == 0) onOpen(next) }` (with a `// why:` above it). The next chapter's first two images are preloaded into Coil by the `LaunchedEffect(next, page >= count - PRELOAD_AHEAD, imagesBlocked)` above it; keep that preload.
- Paged branch: `rememberPagerState(initialPage = layout.screenOf(page) + LEAD) { layoutNow.screens.size + LEAD + 1 }`; pager page 0 is the start transition page, pages `LEAD..LEAD+screens.size-1` are screens, the page after is the end transition page. `atEnd` is set only in `snapshotFlow { pager.settledPage - LEAD }.collect { s -> ... }` (`s >= l.screens.size` means end). A re-pair is handled by `LaunchedEffect(layout) { ... followScreen(old, layout, pager.targetPage - LEAD)?.let { pager.scrollToPage(it + LEAD) } }`.
- `ReaderLayout.kt`: `followScreen(old, new, shown)` returns null when `shown >= old.screens.size` (the end page), so when a late page size splits a spread the pager index that used to be the end page now points at the last screen and the user is pulled back off the end page. `ReaderLayoutTest.theEndPageIsLeftAlone` pins that behaviour.
- `Moves` (private class in `ReaderScreen.kt`) has `go` and `turn`; keys, edge taps (`tapAction` -> `moves.turn(±1)`) and the wheel (`wheelTurns`) all go through `moves.turn`.
- Vertical branch: items are `header`, the page items, `footer` (`VerticalReader.kt`, `LazyColumn` with `item(key = "header")` and `item(key = "footer")`); `atEnd = bottom && moved` where bottom is "last visible key is footer and !canScrollForward".
- `TransitionPage.kt`: `TransitionPage(end, current, edge, onGo, onClose)`; for `end && edge.missing == 0` it shows a `LoadingIndicator()` instead of the "Read next" button (`Res.string.reader_read_next`). `Edge(label, missing, known)`.
- `PagedReader.kt`: `SinglePage` draws `CoilZoomAsyncImage` with `onSuccess`/`onError` and `PageError` on error; `Spread` draws one `AsyncImage` per slot inside `Box(Modifier.weight(ratios[i]).fillMaxHeight())`; `PORTRAIT_RATIO = 2f / 3f`. `VerticalReader.kt` `ColumnPiece` already tracks `loading` with `onLoading` and shows `LoadingIndicator()`.

### 1. Tests first (red)
In `sharedUI/src/jvmTest/kotlin/ReaderTransitionTest.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedui.reader`, same as `ReaderLayoutTest`), against these new internal functions in `ReaderLayout.kt`:
```kotlin
/** The pager page of the end transition page: the one after the last screen. */
internal fun endPagerPage(layout: ReaderLayout): Int = layout.screens.size + LEAD
/** Whether a forward turn ([direction] > 0) from pager page [pagerPage] opens the next chapter: only from the end page, with a next chapter and no chapters missing in between. */
internal fun turnOpensNext(pagerPage: Int, direction: Int, layout: ReaderLayout, hasNext: Boolean, missing: Int): Boolean
```
Tests:
- `landingOnTheEndPageOpensNothing`: there is no automatic open: `turnOpensNext(endPagerPage(l), 0, l, true, 0)` is false, and a turn from the last screen (`endPagerPage(l) - 1`, direction 1) is false (that turn only lands on the end page).
- `aTurnPastTheEndPageOpensTheNextChapter`: from `endPagerPage(l)` with direction 1, `hasNext = true`, `missing = 0` -> true; with `missing = 2` -> false (the warning waits for Read next, ADR 0069); with `hasNext = false` -> false; direction -1 -> false.
- `aRePairOnTheEndPageKeepsTheEndPage`: `followScreen(before, after, shown = before.screens.size)` returns `after.screens.size` when the screen count changed (e.g. spreads of 5 unknown pages, then page 2 turns out wide), and null when the count is the same.
- A compose test `theEndPageWaitsForReadNext` (`runComposeUiTest`, `@OptIn(ExperimentalTestApi::class)`, wrap content in `TestHost(testLibrary()) { ... }` as other sharedUI tests do): `TransitionPage(true, "Ch. 1", Edge("Ch. 2"), onGo = { goes++ }, onClose = {})` shows the "Read next" button text (`getString(Res.string.reader_read_next)`) and `goes == 0` after `waitForIdle()`; clicking it makes `goes == 1`.
- A compose test `aLoadingPageShowsItsPlaceholder` (see step 4): `PagePlaceholder(PORTRAIT_RATIO)` inside `Box(Modifier.size(300.dp))` shows a node with tag `reader-page-loading`.
In `ReaderLayoutTest.kt`, replace `theEndPageIsLeftAlone` with the new expectation (`assertEquals(3, followScreen(before, after, shown = 2))` for 2 -> 3 single screens). Run and see them fail.

### 2. Pure helpers (green)
In `ReaderLayout.kt`: add `endPagerPage` and `turnOpensNext` (`direction > 0 && pagerPage >= endPagerPage(layout) && hasNext && missing == 0`), and change `followScreen`: when `shown >= old.screens.size` return `new.screens.size.takeIf { it != shown }` (the end page of the new screens) instead of null. Update its KDoc.

### 3. The stop in `ReaderScreen.kt`
- Delete the auto-open `LaunchedEffect(atEnd, next, ends.end.missing)` and its `// why:`.
- Paged: let the pager hold one more page past the end page when a turn may open the next chapter: `val beyond = turnOpensNext(endPagerPage(layout), 1, layout, next != null, ends.end.missing)`; page count `layoutNow.screens.size + LEAD + 1 + (if (beyond) 1 else 0)` (read `beyond` through `rememberUpdatedState` like `layoutNow`). Collect `snapshotFlow { pager.settledPage to layoutNow }` instead of only the settled page, so `atEnd`, `page` and `seen` are recomputed when the screens re-pair, not only on settle. When the settled page is past the end page (`> endPagerPage(l)`), call `onOpen(next)` once. In `PagedReader` the page past the end draws a centred `LoadingIndicator()` (key `"beyond"`); give `PagedReader` a `beyond: @Composable () -> Unit` slot or draw it inline for `index > layout.screens.size + LEAD`.
- `moves.turn` in the paged branch: if `turnOpensNext(pager.currentPage, d, layoutNow, next != null, ends.end.missing)` then `onOpen(next)`, else animate as today. This covers keys, edge taps and the wheel.
- Vertical: add an item after the footer only when a turn may open the next chapter: `item(key = "beyond") { Box(Modifier.fillMaxWidth().height(<viewport height>)) { LoadingIndicator(Modifier.align(Alignment.Center)) } }` (pass a `beyond` slot and its height into `VerticalReader`). `atEnd` becomes "the footer is fully visible" (footer key in `visibleItemsInfo` with its bottom inside the viewport) and the user has scrolled (`moved`, as today). When the last visible key is `"beyond"` and `!list.canScrollForward`, call `onOpen(next)` once. `moves.turn(1)` while `atEnd` with a next chapter and nothing missing opens it directly.
- Keep `seen = count - 1` on the end page so progress still records the chapter as finished.

### 4. Transition page and placeholders
- `TransitionPage.kt`: for `end && edge.missing == 0` show the "Read next" `Button(onGo)` (as the missing case does) and under it a hint `Text(stringResource(Res.string.reader_turn_hint), color = hint)`. Update the KDoc (the page now always waits).
- Add `<string name="reader_turn_hint">Turn the page to keep reading</string>` to `strings_reader.xml` (pt: "Vire a página para continuar lendo", zh: "翻页继续阅读").
- `PagedReader.kt`: add an internal stateless composable
```kotlin
/** Drawn over a page slot while its image loads (#253): a portrait box of [ratio] on surfaceContainer with a LoadingIndicator, so a pending single page or spread shows its shape. */
@Composable internal fun PagePlaceholder(ratio: Float, modifier: Modifier = Modifier)
```
(`Box(modifier.aspectRatio(ratio, matchHeightConstraintsFirst = true).background(MaterialTheme.colorScheme.surfaceContainer).testTag("reader-page-loading"), contentAlignment = Alignment.Center) { LoadingIndicator() }`).
- `SinglePage`: `var loading by remember(image, attempt) { mutableStateOf(true) }`; set it from `CoilZoomAsyncImage`'s `onLoading`/`onSuccess`/`onError` (zoomimage's `CoilZoomAsyncImage` has the same callbacks as Coil's `AsyncImage`; check the signature in the zoomimage 1.7.0 sources jar if unsure). While loading and no error, draw `PagePlaceholder(sizes[page]?.let { it.width.toFloat() / it.height } ?: PORTRAIT_RATIO, Modifier.align(Alignment.Center))`.
- `Spread`: the same per slot, inside each `Box(Modifier.weight(ratios[i]).fillMaxHeight())`, with `Modifier.fillMaxSize()` so two loading slots read as a double page. The per-slot `PageError` stays.

### 5. ADR 0096
Create `docs/adr/0096-chapter-transition-is-a-stop.md` in the style of ADR 0092: Status accepted, 2026-11-27, Issue #253, amends [0069](0069-image-sources-and-the-reader.md). Context: the transition page flashed because the next chapter opened as soon as its first image was preloaded, and a late page size could move the end page. Decision: the end transition page is a stop; one more forward turn of any kind (swipe, edge tap, key, wheel, scrolling a screen past the footer) or Read next opens the next chapter; with chapters missing only Read next does; a re-pair keeps the end page; paged pages and spread slots show a portrait placeholder with a loading indicator until loaded. Consequences: one extra turn per chapter. Append to ADR 0069 a section `## Addendum 2026-11-27: the transition page is a stop` with one bullet pointing to 0096.

### 6. Check by hand (optional, not acceptance)
If time allows, use the verify-tyba journey (`./gradlew :desktopApp:journey`) on the fake-channel comic to screenshot the end page and a loading spread.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*ReaderTransitionTest*' --tests '*ReaderLayoutTest*' --tests '*ColumnLayoutTest*' --tests '*PageAlignmentTest*' --tests '*ReaderSettingsTest*' --tests '*ReaderRoutingTest*' --tests '*StringResourcesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin
test -f docs/adr/0096-chapter-transition-is-a-stop.md
```

## Risks
- `HorizontalPager`'s page count changes when `beyond` flips (the next chapter becomes known late); keep the extra page last so no index before it moves.
- `pager.settledPage` past the end can fire twice (settle + layout change); guard `onOpen` with a `remember`ed flag.
- zoomimage must be called on the Swing thread on desktop (ADR 0069); compose tests already run there.
- Do not touch `readerLayout` pairing; the issue asks only for what is drawn.
