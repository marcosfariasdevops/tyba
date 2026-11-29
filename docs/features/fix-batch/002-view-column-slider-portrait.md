---
id: 002.2
title: "View menu: column slider on a phone in portrait"
wave: 002
depends_on: []
---

## Goal
Issue #396. On Android in portrait, turning Auto off in the View menu does not show the column-count slider; it shows only in landscape. After this plan, on a phone in portrait (a window about 360-412dp wide) View > Auto off shows the "Columns" slider in grid mode, and moving it changes the number of columns of the grid. Every screen that has the View button behaves the same, because they all share one `ViewAction` / `LayoutPanel`.

## Scope
In: the width-to-maximum-columns rule in sharedLogic (`maxColumns`), so the slider appears and a stored column count of 2 is honoured on a phone; tests in sharedLogic and sharedUI.
Not in: list mode (a list column needs about 360dp, so one column is all a phone fits and the slider stays hidden there, as today); `LayoutPanel` / `ViewAction` code in `Media.kt` (it already shows the slider whenever `max > 1`); Browse's View behaviour (plan 002.6 touches `BrowseCatalogUi.kt` only); strings.

## Files
- `sharedLogic/src/commonMain/kotlin/library/FeedDensity.kt`
- `sharedLogic/src/commonTest/kotlin/library/FeedDensityTest.kt`
- `sharedUI/src/jvmTest/kotlin/ViewColumnSliderTest.kt` (new)

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #396`, except the last commit of this plan, which ends with `Closes #396`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). This plan adds none.
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (a wrapper that takes the lock), with targeted tasks; never the full `check`, never a whole module's tests, never `koverXmlReport`. Never `./gradlew`.
- No mocks (use fakes from `testing`); tests use `runComposeUiTest` and Turbine as `docs/testing.md` says.

### Where things are today (verified)
- `sharedLogic/src/commonMain/kotlin/library/FeedDensity.kt`:
  - `FEED_MIN_CARD_DP = 200`, `FEED_AUTO_CARD_DP = 260`, `LIST_MIN_COLUMN_DP = 360`, `FEED_MAX_GRID = 8`, `FEED_MAX_LIST = 4`; `PLAYLIST_MIN_CARD_DP = 240`, `CHANNEL_MIN_CARD_DP = 100`.
  - line 71: `public fun maxColumns(list: Boolean, widthDp: Int, minCardDp: Int = FEED_MIN_CARD_DP): Int = if (list) (widthDp / LIST_MIN_COLUMN_DP).coerceIn(1, FEED_MAX_LIST) else (widthDp / minCardDp).coerceIn(1, FEED_MAX_GRID)`
  - line 74: `feedColumns(density, widthDp, autoCardDp, minCardDp)` returns `density.columns?.coerceIn(1, maxColumns(density.list, widthDp, minCardDp)) ?: <auto>`: a stored count is clamped to `maxColumns`.
  - lines 77, 79: `LayoutScreen.columnsFor(density, widthDp)` and `LayoutScreen.maxColumnsFor(list, widthDp)` bind the per-screen `minCardDp` (FEED/HISTORY/DOWNLOADS/BROWSE/CHANNEL/REMOTE_PLAYLIST/SERIES/SEARCH = 200, PLAYLISTS and GROUPS = 240, SUBSCRIPTIONS = 100).
- `sharedUI/src/commonMain/kotlin/Media.kt`:
  - `ViewAction(library, screen, current, width)` (line ~1304): the View button. A bottom sheet (`ModalBottomSheet`) when the window is below expanded, else a `DropdownMenu`; body is `Column(Modifier.testTag("view-options"))` with a title and `LayoutPanel(screen, d, w = width.value.toInt(), set)`.
  - `LayoutPanel(screen, d, w, set)` (line ~1334): grid/list toggle, then `val max = screen.maxColumnsFor(d.list, w)` and `if (max > 1) { ...Columns title row..., Slider(valueRange = 1f..max.toFloat(), steps = max - 2) }`, then the Auto switch row (`layout_auto`, toggling `d.copy(columns = if (on) null else shown)`). The slider is therefore hidden whenever `maxColumns` is 1.
- Every View button calls `ViewAction(library, LayoutScreen.X, density, width)` with the content width of its screen: BrowseResults.kt (SEARCH), DownloadsSection.kt, FeedScreen.kt, ChannelScreen.kt, GroupsScreen.kt, TagScreen.kt (BROWSE), BrowseScreen.kt, HistorySection.kt, PlaylistsSection.kt (two), MediaLinkScreen.kt, SeriesScreen.kt, RemotePlaylistScreen.kt, SubscriptionsScreen.kt. None has its own slider logic, so fixing `maxColumns` fixes all of them.
- Existing tests in `FeedDensityTest.kt` (commonTest, package `io.gitlab.marcosfariasdev.tyba.sharedlogic.library`): `maxColumnsFollowsTheWidth` asserts `maxColumns(false, 411) == 2`, `maxColumns(false, 1360) == 6`, `maxColumns(true, 411) == 1`, `maxColumns(true, 1360) == 3`; another asserts `feedColumns(grid(3), 100) == 1`, `feedColumns(list(3), 411) == 1`, `feedColumns(grid(4), 411) == 2`; `perScreenCardSizes` asserts `LayoutScreen.SUBSCRIPTIONS.columnsFor(AUTO, 411) == 3`. `grid(n)` and `list(n)` are private helpers in that file; read the top of the file and use them.
- Test helpers in `sharedUI/src/jvmTest/kotlin/TestHost.kt`: `TestHost(library, shell = testShell(), ...)`, `testShell(rail, expanded, large)` (default is a compact 400x800 window, so `ViewAction` shows the bottom sheet), `windowInfo(widthDp, heightDp)`; `testLibrary()` makes a Library. `LayoutSectionsTest.kt` shows `runComposeUiTest` (import `androidx.compose.ui.test.v2.runComposeUiTest`) and finding the View button with `onNodeWithContentDescription(getString(Res.string.feed_view))`.

### Root cause (hypothesis backed by the code)
The slider needs `maxColumns(false, w) > 1`, i.e. `w / 200 >= 2`, so `w >= 400`. The width given to `ViewAction` is the screen's content width, which on a phone in portrait is the window width (360-412dp) less any padding, so it is often 360-399 and `maxColumns` is 1: the slider is hidden. In landscape the width is 640+ so it shows. Even where it shows at 411, 2 columns at 200dp each is the very limit. The 200dp card minimum is right for a tablet but a phone can hold two columns of about 170dp (compact cards, `GridLayout.compact`, exist for that).

Fix: a grid may always use two columns once the window is at least 300dp wide (every phone), and keep the 200dp rule above that. Auto is unchanged (it uses `autoCardDp`, not `maxColumns`); only the ceiling for a chosen count moves.

### 1. Tests first (red)
`sharedLogic/src/commonTest/kotlin/library/FeedDensityTest.kt`, add (using the file's `grid` and `list` helpers):
- `aPhoneGridFitsTwoColumns`: `maxColumns(false, 360) == 2`, `maxColumns(false, 300) == 2`, `maxColumns(false, 299) == 1`, `maxColumns(false, 100) == 1`, `maxColumns(false, 411) == 2` (unchanged), `maxColumns(false, 1360) == 6` (unchanged).
- `aPhoneKeepsAChosenSecondColumn`: `feedColumns(grid(2), 360) == 2`, `feedColumns(grid(4), 360) == 2`, `feedColumns(grid(1), 360) == 1`, `feedColumns(grid(3), 100) == 1` (the existing assertion stays true).
- `everyScreenFitsTwoColumnsOnAPhone`: for every `screen in LayoutScreen.entries`, `screen.maxColumnsFor(false, 360) >= 2` (PLAYLISTS and GROUPS have a 240dp minimum, which gives 1 today: this is the case that proves the floor lives in `maxColumns`, not in the 200dp default).
- `aPhoneListStaysOneColumn`: `maxColumns(true, 360) == 1`, `maxColumns(true, 411) == 1`.
`sharedUI/src/jvmTest/kotlin/ViewColumnSliderTest.kt` (new), class `ViewColumnSliderTest` with `@OptIn(ExperimentalTestApi::class)`:
- `viewMenuShowsTheColumnSliderOnAPhoneInPortrait`: for each `screen` in `LayoutScreen.entries` (loop, one `runComposeUiTest` per screen): `lib = testLibrary()`, `lib.setDensity(screen, FeedDensity(columns = 2))` inside `runBlocking`; `setContent { TestHost(lib) { ViewAction(lib, screen, FeedDensity(columns = 2), 360.dp) } }` (default `testShell()` is the compact 400x800 window, so the options open as a bottom sheet); click the node with content description `getString(Res.string.feed_view)`; assert `onNodeWithText(getString(Res.string.layout_columns_title))` exists and `onNodeWithText(getString(Res.string.layout_columns, 2))` exists. Skip no screen; for `LayoutScreen.PLAYLIST` and `SEARCH`, whose default is a list, pass `FeedDensity(columns = 2)` (a grid) as well, since the test checks the grid slider.
- `listModeOnAPhoneHasNothingToChoose`: `ViewAction(lib, LayoutScreen.FEED, FeedDensity.LIST, 360.dp)`, open it, `onNodeWithText("Columns")` does not exist (use the string resource).
- `movingTheSliderChangesTheStoredCount`: with `FeedDensity(columns = 2)` stored for `LayoutScreen.FEED` and `ViewAction(lib, LayoutScreen.FEED, density, 360.dp)` collecting the real density (`val d by remember { lib.density(LayoutScreen.FEED) }.collectAsState(FeedDensity.AUTO)`), after opening the sheet turn Auto off (click `layout_auto` row so the stored value is `columns = 2` from `shown`), then `onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate).not())`-style lookups are fragile: instead find the slider with `onNode(hasSetProgressAction())`, `performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }`, `waitForIdle()`, and assert `runBlocking { lib.density(LayoutScreen.FEED).first() } == FeedDensity(columns = 1)`. If this proves flaky on the sheet, keep the two tests above and drop this one, noting it in the commit body.
Run `tyba-gradle :sharedLogic:jvmTest --tests '*FeedDensityTest*'` and `tyba-gradle :sharedUI:jvmTest --tests '*ViewColumnSliderTest*'`; they fail (red). Commit the tests.

### 2. The fix (green)
In `FeedDensity.kt`:
```kotlin
/** The narrowest window, in dp, that still fits two grid columns: every phone, in portrait too. */
public const val FEED_TWO_COLUMN_DP: Int = 300

public fun maxColumns(list: Boolean, widthDp: Int, minCardDp: Int = FEED_MIN_CARD_DP): Int =
    if (list) {
        (widthDp / LIST_MIN_COLUMN_DP).coerceIn(1, FEED_MAX_LIST)
    } else {
        // why: a phone in portrait is 360-412dp wide; two compact cards fit, so the column slider must not vanish there (#396)
        (widthDp / minCardDp).coerceIn(if (widthDp >= FEED_TWO_COLUMN_DP) 2 else 1, FEED_MAX_GRID)
    }
```
Update the KDoc of `maxColumns` ("cards no narrower than ~200dp, but two columns from 300dp; list rows ...") and of `feedColumns` if it says the count never exceeds the width rule. Nothing in sharedUI changes. Fix any existing assertion that the new rule contradicts (none is expected: `feedColumns(grid(3), 100) == 1`, `maxColumns(false, 411) == 2` still hold).
Run the two commands above (green). Run `tyba-gradle spotlessApply`, commit; this is the last commit: end it with `Closes #396`.

### 3. Check the neighbours
Run `tyba-gradle :sharedUI:jvmTest --tests '*LayoutSectionsTest*' --tests '*AppearanceSettingsTest*'`: Appearance settings picks a column count with `columnsFor`, which now allows 2 on a narrow window; its tests must stay green. If one pins the old clamp, update that assertion and say why in the commit body.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*FeedDensityTest*'
tyba-gradle :sharedUI:jvmTest --tests '*ViewColumnSliderTest*' --tests '*LayoutSectionsTest*' --tests '*AppearanceSettingsTest*'
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm
tyba-gradle :sharedLogic:lintAndroidMain
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- A 2-column grid at 360dp gives cards of about 170dp; `GridLayout.compact` (artwork below `Sizes.compactCard`) already handles narrow cards, but check by eye in the Flatpak/Android build (manual test list: Feed, History, Subscriptions, Playlists, Groups on a phone in portrait: View > Auto off > slider shows; 2 columns draw readable cards).
- PLAYLISTS and GROUPS use a 240dp minimum; their 2-column cards at 360dp are about 170dp. Same manual check.
- List mode on a phone still has no slider (one 360dp column is the most that fits). That matches "nothing to choose"; if the owner wants multi-column lists on phones that is a separate decision.
- The Android window cannot be driven here; the Compose tests fake the width by passing `360.dp` to `ViewAction` and use the compact `testShell()`. Real portrait widths depend on the device; the 300dp floor covers every width a phone has.
- Screen goldens (`ScreenshotTest`) never open the View menu and use Auto, which this change does not touch, so none is expected to change; plan 002.6 owns running `verifyScreenshots`.
