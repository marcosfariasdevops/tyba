---
id: 002.6
title: "Browse: the View choice applies on the home shelves and the source page"
wave: 002
depends_on: []
---

## Goal
Issue #391, grill decision 3. The View button on Browse home sets `device.browse.density`, but only the section page and the "see all" results page read it; the home shelves and the source page ignore it, so changing View there changes nothing visible. After this plan the Browse View choice applies on the screen that shows the button: the Browse home shelves (every content type, Comics included) and the source page, as well as the pages that already follow it. The button stays where it is.

## Scope
In: `ShelfRow` in `BrowseCatalogUi.kt` reads `ShelfEnv.density` (grid: card width follows the column count; list: the shelf becomes rows); tests; a screenshot check.
Not in: moving or adding View buttons (the source page keeps having none; it follows the choice made on Browse home, as the section page does); `BrowseScreen.kt` (button and its `density`), `BrowsePages.kt` (section and results pages already work), `Media.kt` / `FeedDensity.kt` (plan 002.2 changes the column ceiling in `FeedDensity.kt`; this plan must not touch it); strings.

## Files
- `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt`
- `sharedUI/src/jvmTest/kotlin/BrowseViewShelvesTest.kt` (new)
- `sharedUI/src/jvmTest/screenshots/golden/*-browse.png` (only if `verifyScreenshots` fails after the change; see step 4)

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #391`, except the last commit of this plan, which ends with `Closes #391`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). This plan adds none.
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (a wrapper that takes the lock), with targeted tasks; never the full `check`, never a whole module's tests, never `koverXmlReport`. Never `./gradlew`.
- No mocks (use fakes from `testing`); tests use `runComposeUiTest` / `runDesktopComposeUiTest` as `docs/testing.md` says.

### Where things are today (verified)
- `BrowseScreen.kt` `BrowseScreen(library, session)`: line 324 `val density by remember { library.density(LayoutScreen.BROWSE) }.collectAsState(null)`; line ~331 inside `actions = { width -> ...; ViewAction(library, LayoutScreen.BROWSE, density, width) }` (the button, in the bar of `BrowseFrame`). Home content is `TypeHome(view, type, session.homeGrid, env, onOpenSource, onOpenSection)` with `env` from `rememberShelfEnv(library, width, subscribe)` inside `BrowseFrame` (line ~269). The Browse pages that already follow the choice: `BrowsePages.kt` `BrowseSectionScreen` line ~175 and `BrowseResultsScreen` line ~222 do `val layout = env.density?.let { gridLayout(it, width) } ?: return@Column`; `TagScreen.kt` has its own View button on the same pref.
- `BrowsePages.kt:85` `rememberShelfEnv(library, width, onSubscribe): ShelfEnv` reads `library.density(LayoutScreen.BROWSE)` (line 93) and puts it in `ShelfEnv(width, subs, names, icons, density, onSubscribe)`. So `env.density` is already available to every shelf and to the source page (`BrowseSourceScreen` -> `BrowseFrame` -> `SourcePageBody(view, cat, grid, env, ...)`), and is simply never read by them. It is `null` until the pref flow emits (a frame), and `LayoutScreen.BROWSE.default` is `FeedDensity.AUTO`.
- `BrowseCatalogUi.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedui`):
  - `internal class ShelfEnv(val width: Dp, val subs, val names, val icons, val density: FeedDensity?, val onSubscribe)` (line ~156). Its constructor must not change: `BrowseShelvesTest.kt` builds `ShelfEnv(400.dp, emptyList(), mapOf("a" to "Alpha"), emptyMap(), null) {}`.
  - `private fun ShelfRow(feed: FeedState, type: ContentType?, env: ShelfEnv, rows: Int = 1)` (line ~280): computes `narrow = type == COMIC || type == MUSIC`, `cardW` = 132/160dp when narrow, 260/300dp otherwise (below/above 600dp of `env.width`), `layout = remember(cardW) { GridLayout(FeedDensity(columns = 1), cardW + Spacing.sm * 2, fixedColumns = 1) }`, then a `LazyRow` of `SourcedEntry(sourced, layout, env.subs, env.names, env.icons, env.onSubscribe, portrait = type == COMIC, showSource = false)` items, each in a `Box(Modifier.width(colW))` (or a `Column(Modifier.width(colW))` of two when `rows == 2`), with `colW = cardW + Spacing.sm * 2`, plus skeleton cards while loading. It never reads `env.density`.
  - Callers: `Shelf(view, pin, env, onOpenSection, onOpenSource, showSource, pinToggle, rows)` (line ~320) calls `ShelfRow(feed, view.state.shelfType(pin, view.labels), env, rows)`; `SkeletonShelf(env, type, rows)` (line ~356) calls `ShelfRow(FeedState(), type, env, rows)`. `TypeHome` (Browse home) and `SourcePageBody` (source page, `rows = shelfRows(pins.size)`, 2 when one pin, from `BrowseWhere.kt:59`) render `Shelf`; `HomeLoading` renders `SkeletonShelf`.
  - `SourcedEntry(sourced, layout: GridLayout, subs, names, icons, onSubscribe, portrait, showSource)` (BrowseScreen.kt, line ~365) wraps `MediaEntry`, which draws a `MediaRow` (thumbnail tag `"row-thumb"`) when `layout.list` and a `MediaCard` (thumbnail tag `"card-thumb"`) otherwise.
- `Media.kt`: `class GridLayout(density, width, multiColumnList = true, margin = Spacing.gutter, fixedColumns: Int? = null)` with `list`, `columns` (= `fixedColumns` or `feedColumns(density, width)`), `cardRows`, `thumbnail`, `compact`, `large`, `inset`; `gridLayout(density, width)` is the composable that adds `LocalGridMargin`. `SkeletonRow(thumbnail, large, portrait)` and `SkeletonCard(large, portrait)` are in `Components.kt`. `Sizes.singleCardMax = 960.dp` (`Theme.kt`).
- `ViewAction` for BROWSE offers grid/list and a column count up to `maxColumnsFor(false, width)` (cards of at least 200dp across the content width); list up to 4 columns.
- Screen goldens: `sharedUI/src/jvmTest/kotlin/screenshots/ScreenshotTest.kt` has `browse()` = `every("browse") { open(s(Res.string.nav_browse)) }`, goldens `sharedUI/src/jvmTest/screenshots/golden/{compact,medium,expanded}-{light,dark}-browse.png`. The showcase library installs no extension, so Browse should show its "no extensions" empty state, which has no shelf and should not change; verify rather than assume (step 4).

### Design (decided here; the implementer follows it)
The shelf stays a horizontally scrolling row in grid mode, and becomes a short vertical list of rows in list mode:
- Grid, `density.columns == null` (Auto) or `density == null` (the pref has not emitted yet): exactly today's card widths. This keeps every existing test and golden unchanged.
- Grid, `density.columns = n`: `n` is how many cards fit across the shelf. `colW = (env.width / n).coerceIn(120.dp, 480.dp)`, `cardW = colW - Spacing.sm * 2`. So 1 gives one big card, 4 gives small ones; both narrow types (comics, music) and wide ones use the same rule when a count is chosen.
- List (`density.list`): the shelf shows its items as list rows, using `val layout = gridLayout(density, env.width)` (so `layout.columns` is the list's column count: the chosen one or auto, 1 on a phone): the first `LIST_SHELF_ROWS * layout.columns` items (`private const val LIST_SHELF_ROWS = 4`) in a `Column`, chunked into `Row`s of `layout.columns` cells (each cell `Modifier.weight(1f)`, empty cells padded with `Spacer(Modifier.weight(1f))`), each cell a `SourcedEntry(..., layout, ..., portrait = type == COMIC, showSource = false)`. Horizontal padding as `MediaGrid` gives a list: `if (layout.cardRows) maxOf(0.dp, LocalGridMargin.current - Spacing.sm) else 0.dp`. Loading shows `LIST_SHELF_ROWS` x `SkeletonRow(layout.thumbnail, layout.cardRows, type == COMIC)`. "See all" in the shelf header (already there) reaches the rest. `rows` (the source page's two-row grid shelf) is ignored in list mode.
- Comics are not special-cased beyond `portrait = true` (covers) and the narrow default width in Auto.

### 1. Tests first (red)
New `sharedUI/src/jvmTest/kotlin/BrowseViewShelvesTest.kt`, class `BrowseViewShelvesTest` with `@OptIn(ExperimentalTestApi::class)`, in package `io.gitlab.marcosfariasdev.tyba.sharedui`. Copy the catalog fixtures from `BrowseShelvesTest.kt` (a `CatalogSection("s1", "Trending", ContentType.VIDEO)`, a `CatalogSource`, `ShelfPin`, and a `CatalogView(CatalogState(...), { pin -> MutableStateFlow(FeedState(items, loading = false)) }, {}, { _, _ -> })` with three items per pin); build a second source/section of `ContentType.COMIC` with three `Item(..., ContentType.COMIC, ...)` for the Comics case. Use `runDesktopComposeUiTest(400, 800)` and `TestHost(lib)`. Tests:
- `homeShelvesFollowTheViewChoice`: `lib = testLibrary()`; content is `val env = rememberShelfEnv(lib, 400.dp) {}` then `TypeHome(view, ContentType.VIDEO, rememberLazyGridState(), env, {}, {})` (this is the real path: the pref flow feeds `env.density`). Initially assert at least one node with tag `card-thumb` exists and none with `row-thumb`. Then `runBlocking { lib.setDensity(LayoutScreen.BROWSE, FeedDensity.LIST) }`, `waitForIdle()`, assert `row-thumb` exists and `card-thumb` does not. Then set `FeedDensity(columns = 1)` and `FeedDensity(columns = 2)` and assert the first `card-thumb` width (`onAllNodesWithTag("card-thumb")[0].getBoundsInRoot().width`) is strictly larger for 1 than for Auto, and strictly larger for Auto than for 2 (400dp wide window: Auto card 260dp, 1 column about 384dp, 2 columns about 184dp).
- `comicsShelvesFollowTheViewChoiceToo`: same with the COMIC section and `TypeHome(..., ContentType.COMIC, ...)`: LIST shows `row-thumb` (portrait rows) and no `card-thumb`; `FeedDensity(columns = 1)` makes the cover wider than Auto.
- `theSourcePageFollowsTheViewChoice`: `SourcePageBody(view, source, rememberLazyGridState(), env) {}` with the same live `env`; LIST turns its shelf cards into rows.
- `autoKeepsTheShelfAsItWas`: with `density == null` and with `FeedDensity.AUTO`, one card of a three-card shelf has the same bounds width as before the change (260dp card: assert `card-thumb` width is between 200dp and 260dp) and all three cards sit in one row (`top` equal).
- `listShelfCapsItsRows`: seed 10 items in one shelf, LIST on a 400dp window: exactly 4 `row-thumb` nodes exist (`LIST_SHELF_ROWS` times one column).
- `theListShelfShowsLoadingRows`: a pin whose feed is `FeedState(emptyList(), loading = true)` with LIST shows skeleton rows and no `row-thumb`; use `onAllNodesWithTag` for a tag only if the skeleton has one, otherwise assert no `card-thumb` and no `row-thumb` and no crash (skip this test if neither is checkable).
Keep `BrowseShelvesTest` untouched (it passes `null` density = Auto). Run `tyba-gradle :sharedUI:jvmTest --tests '*BrowseViewShelvesTest*'`; the new tests fail (red) because `ShelfRow` ignores the density. Commit the tests.

### 2. `ShelfRow` follows `env.density` (green)
In `BrowseCatalogUi.kt` only:
- Add `private const val LIST_SHELF_ROWS = 4` and a private helper `private fun shelfCardWidth(type: ContentType?, density: FeedDensity?, width: Dp): Dp` that returns today's value for `density?.columns == null` and `(width / n).coerceIn(120.dp, 480.dp) - Spacing.sm * 2` for a chosen count (KDoc it).
- In `ShelfRow`: `val density = env.density`; `if (density != null && density.list) { ListShelf(feed, type, env, density); return }`; otherwise the existing `LazyRow` code with `cardW = shelfCardWidth(type, density, env.width)` (the `narrow`/`cardW` block moves into the helper; `layout` stays `remember(cardW)`).
- Add `@Composable private fun ListShelf(feed: FeedState, type: ContentType?, env: ShelfEnv, density: FeedDensity)` as in "Design" above.
- Update the KDoc of `ShelfRow`/`Shelf` ("a row of cards" -> "a row of cards, or a few list rows when Browse's View is a list"). Do not touch `BrowseScreen.kt` or `BrowsePages.kt`.
Run `tyba-gradle :sharedUI:jvmTest --tests '*BrowseViewShelvesTest*' --tests '*BrowseShelvesTest*'` (green). Run spotless, commit.

### 3. Check the neighbours
Run `tyba-gradle :sharedUI:jvmTest --tests '*BrowseSearchTest*' --tests '*BrowseWhereTest*' --tests '*BrowseSessionTest*' --tests '*PushedRoutesTest*'`; fix only what this change broke.

### 4. Screen goldens
Run `tyba-gradle :sharedUI:verifyScreenshots`. Expected: passes with no change (the showcase has no extension, so Browse draws no shelf). If it fails on a `*-browse.png`, look at the diff under `sharedUI/build/outputs/roborazzi`, confirm it is this change and intended, then `tyba-gradle :sharedUI:recordScreenshots`, look at the changed PNGs, and commit them with the code (`git add sharedUI/src/jvmTest/screenshots/golden`). If any other golden changed, stop and report: something other than Browse moved. Commit (the last commit ends with `Closes #391`; if there is nothing to commit in this step, amend nothing and put `Closes #391` in the step 3 commit or an empty-free final commit message of step 2 instead, so the last commit of the plan carries it).

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*BrowseViewShelvesTest*' --tests '*BrowseShelvesTest*' --tests '*BrowseSearchTest*' --tests '*BrowseWhereTest*' --tests '*BrowseSessionTest*' --tests '*PushedRoutesTest*'
tyba-gradle :sharedUI:verifyScreenshots
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- The list shelf is a design choice (four rows per column, then "See all"), made because a horizontal row cannot be a list; the owner may want another shape. Manual test: Browse > Comics (and Videos, Music): View > List turns every shelf into rows, View > Grid with 1, 2, 3 columns resizes the shelf cards, Auto restores today's look; open a source page and see the same; open a section and see the same choice.
- A single column of 480dp-wide cards in a shelf is large on a tablet; the 120-480dp clamp is a guess to tune by eye in the Flatpak build.
- The source page has no View button of its own (the button stays on Browse home and the Tag page, per the grill decision); it follows the choice made there. If the owner expects a button on the source page, that is a separate change touching `BrowsePages.kt`.
- Plan 002.2 (same wave) changes `maxColumns` in `FeedDensity.kt`, so on a phone the Browse slider can now pick 2 columns; this plan's tests set the density through the pref directly and do not depend on that, and the two plans share no file.
- Goldens: expected unchanged. If `verifyScreenshots` reports a diff in `*-browse.png`, record it as step 4 says; the PNG paths are the only other files this plan may touch.
