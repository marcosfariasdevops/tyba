---
id: 002.3
title: "Settings: opening the page no longer focuses the search bar"
wave: 002
depends_on: []
---

## Goal
Issue #397. On Android, opening Settings (from the navigation, or going back from a category to the overview) focuses the search field and raises the keyboard. Only a tap on the search bar may focus it.

## Scope
In: the Settings search field in `SettingsScreen.kt` only (the field's own modifier, passed as `fieldModifier`), one new UI test.
Not in: `ScreenSearch.kt` and every other screen's search (Feed, History, Browse keep their behaviour; shared files stay untouched so the sibling plan 002.4 and others do not collide). Browse's Ctrl+K (`App.kt:312-316`) is Browse's field and stays. Settings has no keyboard shortcut that focuses its search (verified: `AppKeys.kt` has none, `App.kt` only handles Ctrl+K for Browse, `AppShortcut.OpenSettings` just opens Settings), so there is nothing to keep working on desktop; do not add one.

## Files
- `sharedUI/src/commonMain/kotlin/SettingsScreen.kt`
- `sharedUI/src/jvmTest/kotlin/SettingsSearchFocusTest.kt` (new)

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #397`, except the last commit of this plan, which ends with `Closes #397`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). This plan adds no string.
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>`, with targeted tasks; never `./gradlew`, never the full `check`.
- No mocks: tests use `testLibrary()` and the fakes in `testing` (docs/testing.md).

### Where things are today (verified)
- `SettingsScreen.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedui`), `SettingsScreen(library, section, onSection, onBack)` around line 366. It builds the search with `val search = rememberBarSearch()` and then (line ~390):
```kotlin
val searchSpec = search.spec(stringResource(Res.string.settings_search), fieldModifier = Modifier.testTag("settings-search"), clearOnCollapse = true) { ... results ... }
```
  The spec goes to `AppBar(title, onBack, search = searchSpec, scroll = scroll)`: inside the multi-pane branch above the `ListDetail`, on one pane inside the list pane.
- `ScreenSearch.kt`: `BarSearch(state: SearchBarState, query, onQuery, scope)`, `rememberBarSearch()`, `SearchSpec(..., fieldModifier, clearOnCollapse, results)`. `ScreenSearchBar` draws the field twice for a Settings-style search (it has `results`, so it is not `inline`): once collapsed in `SearchTopBar` (`SearchBar(state, inputField, ...)`) and once in `ExpandedFullScreenSearchBar` (compact) or `ExpandedDockedSearchBar` (medium+) when expanded. Both copies get `Modifier.then(spec.fieldModifier)` on `SearchBarDefaults.InputField`. `expanded = !inline && state.targetValue == SearchBarValue.Expanded`; tapping the field calls `onExpandedChange(true)` which runs `state.animateToExpanded()`.
- Nothing in the repo calls `requestFocus` for the Settings search. The field is a text field and it is the first focusable node of the screen (the list pane's `AppBar` comes first). Root-cause hypothesis: on Android, when a screen's Compose tree appears (the `ListDetailPaneScaffold` pane is composed anew, or the window regains focus), Compose's focus owner hands focus to the first focusable node, which is this text field; focusing a text field raises the keyboard. Taps on a category do the same when the list pane is composed again on return.
- Tests: `SettingsSearchScreenTest.kt` shows the host: `runComposeUiTest { setContent { TestHost(library, shell = testShell(expanded = wide)) { SettingsScreen(library, null, onSection, null) } } }`, the field is found with `onNodeWithTag("settings-search")` (after expansion there are two nodes with the tag: use `onAllNodesWithTag`), `testLibrary()` is in `TestHost.kt`.

### 1. Test first (red)
`sharedUI/src/jvmTest/kotlin/SettingsSearchFocusTest.kt`, class `SettingsSearchFocusTest`, using `androidx.compose.ui.test.v2.runComposeUiTest` and `@OptIn(ExperimentalTestApi::class)`. Helper: render `TestHost(library, shell = testShell(expanded = wide)) { SettingsScreen(library, null, {}, null); Probe() }` where `Probe` is a composable that stores `LocalFocusManager.current` into a test variable. Android's own behaviour (focus goes to the first focusable node when the tree appears) is reproduced in the test by calling `focusManager.moveFocus(FocusDirection.Next)` from the test body (inside `runOnIdle`), the same call the platform makes.
- `openingSettingsDoesNotFocusTheSearchField`: compact (`wide = false`), after `waitForIdle()` and `moveFocus(FocusDirection.Next)`, `waitForIdle()`, every node with tag `settings-search` `assertIsNotFocused()`. Repeat in a second test for `wide = true` (`openingSettingsOnTwoPanesDoesNotFocusTheSearchField`).
- `tappingTheSearchFieldFocusesIt`: compact, `onNodeWithTag("settings-search").performClick()`, `waitForIdle()`; assert that some node with tag `settings-search` is focused (`onAllNodesWithTag("settings-search").fetchSemanticsNodes().any { it.config.getOrNull(SemanticsProperties.Focused) == true }`) and that the view is expanded (a node with content description `search_close` exists, as `SettingsSearchScreenTest.closeShowing` checks).
- `searchStillWorksAfterClosingIt`: type a query as `SettingsSearchScreenTest.search` does, close with the `search_close` button, then `moveFocus(Next)` again: not focused; tap again: focused.
Run `tyba-gradle :sharedUI:jvmTest --tests '*SettingsSearchFocusTest*'`: the first two fail, the third passes. Commit "test(sharedui): Settings search must not take focus on open" (`Refs #397`).

### 2. Fix (green), in SettingsScreen.kt only
Keep the field unfocusable until the user taps it, or until the search view is expanded:
```kotlin
// in SettingsScreen, next to val search = rememberBarSearch()
var armed by remember { mutableStateOf(false) }
val expanded = search.state.targetValue == SearchBarValue.Expanded
// why: Android hands focus to the first focusable node when the screen appears, which is this field; only a tap (or the expanded view) may focus it
val searchField = Modifier.testTag("settings-search")
    .focusProperties { canFocus = armed || expanded }
    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); armed = true } }
```
- Pass `searchField` as `fieldModifier`.
- The tap sets `armed` in the Initial pass, before the text field's own click handling (an outer modifier sees the pointer first), so the same tap focuses the field. `expanded` keeps the copy inside the expanded view focusable: Material focuses it when the view opens.
- Disarm when the search is closed: `LaunchedEffect(expanded) { if (!expanded) armed = false }` (so coming back to the screen is guarded again). Make sure `armed` stays true while expanding: the effect runs only on a change of `expanded`, after the tap set `armed`; if the test shows the order is wrong, key the effect on `search.state.currentValue` instead.
- Imports: `androidx.compose.ui.focus.focusProperties`, `androidx.compose.ui.input.pointer.pointerInput`, `PointerEventPass`, `androidx.compose.foundation.gestures.awaitEachGesture`, `awaitFirstDown`, `androidx.compose.material3.SearchBarValue` (and `ExperimentalMaterial3Api` opt-in if the compiler asks; `SettingsScreen` already carries `@OptIn(ExperimentalComposeUiApi::class)`). Check which are already imported.
- If `canFocus = false` still lets the field take focus in the test (an ancestor focus group redirecting), fall back to `Modifier.focusProperties { canFocus = ... }` on the `AppBar` call's container instead, still inside SettingsScreen.kt; do not edit ScreenSearch.kt.
Run the new test and `SettingsSearchScreenTest` (it must stay green). Commit "fix(sharedui): Settings search takes focus only on a tap" with `Closes #397`.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*SettingsSearchFocusTest*' --tests '*SettingsSearchScreenTest*' --tests '*SettingsListDetailTest*'
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- Cannot be checked on a device here: the red test emulates the platform's first-focus with `moveFocus(Next)`. Manual test for the end: on Android open Settings from the nav bar, go into a category and back; the keyboard must not appear; tap the bar: keyboard and search view open; close the view and re-enter Settings: no keyboard. With a hardware keyboard, Tab may still reach the field only after one tap on it (accepted).
- Feed and History searches may have the same first-focus behaviour; they are inline filters and out of scope for #397.
- `SettingsScreen.kt` is claimed by this plan alone in wave 002; plan 002.4 does not touch it.
