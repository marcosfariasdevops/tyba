---
id: 002.4
title: "Settings: the extension page scrolls on Android"
wave: 002
depends_on: []
---

## Goal
Issue #398. On Android the page of one extension (Settings > Extensions > Installed > an extension) cannot be scrolled, so its lower rows (instances, domains, Uninstall) are out of reach. It must scroll to its last row at compact width, in portrait and in landscape (compact height).

## Scope
In: find the cause with a failing UI test, fix it in `ExtensionPage.kt` / `ExtensionSettings.kt`.
Not in: `SettingsScreen.kt` (plan 002.3 owns it in this wave; `SettingsPage` there already scrolls every other category correctly). If the cause turns out to be in `SettingsScreen.kt` or `AdaptiveLayout.kt`, do not edit them: stop, commit the red test as `@Ignore`d with a comment naming the cause, and report it in the pull request description so the orchestrator can schedule it after 002.3.

## Files
- `sharedUI/src/commonMain/kotlin/ExtensionPage.kt`
- `sharedUI/src/commonMain/kotlin/ExtensionSettings.kt` (only if the cause is in the caller)
- `sharedUI/src/jvmTest/kotlin/ExtensionPageScrollTest.kt` (new)

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #398`, except the last commit of this plan, which ends with `Closes #398`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). This plan adds no string.
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>`, with targeted tasks; never `./gradlew`, never the full `check`.
- No mocks: tests use `testLibrary()` and the fakes in `testing` (docs/testing.md).

### Where things are today (verified)
- `SettingsScreen.kt`: `SettingsPage(heading, content)` (~line 504) is `Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), CenterHorizontally)` holding a width-capped inner column. On one pane (compact) the detail pane is `Column(Modifier.fillMaxSize()) { AppBar(inner.title ?: ..., inner.back ?: pane.back); SettingsPage { CategoryContent(library, category, null, section) } }`; on two panes (medium width and up, which includes a phone in landscape) it is a rounded `Box` with `SettingsPage(stringResource(category.title)) { CategoryContent(...) }`. `CategoryContent` maps `SettingsCategory.EXTENSIONS -> ExtensionSettings(library, section)`.
- `ExtensionSettings.kt`: `ExtensionSettings(library, section)`; `openId by rememberSaveable` picks the extension; when `open != null` it emits `ExtensionPage(library, open, grants.filter { ... }, onBack = { openId = null })` directly (no wrapper). `requestedExtensionPage: MutableState<String?>` (internal, top level) opens the Installed list and a given extension id: a test sets `requestedExtensionPage.value = "<id>"` before composing to land on the page.
- `ExtensionPage.kt:~71`: `ExtensionPage(library, ext, grants, onBack)` is `BackHandler { onBack() }` then `Column { PageBack(onBack, ext.name); Column(header...); SectionHeader; SettingsGroup { SearchKeyRows, RateLimitRow, RelayRouteRow, CommentsRow, one DeclaredSettingRow per manifest setting }; user-domain group; domains group; Box { Uninstall button } }` and a `ConfirmDialog`. The root `Column` has no modifier. `PageBack` writes `LocalInnerPage` (title/back for the app bar) and draws nothing when `inner.inAppBar` (one pane).
- Rows are `SettingRow` / `ListItem` tiles, `ChoiceRow` opens an `AlertDialog` (a `LazyColumn` only inside that dialog), `SwitchRow` is a toggleable `ListItem`. Nothing in the page is a lazy list or has a fixed height.
- The page is one level deeper than the other categories' content but sits inside the same `SettingsPage` scroll column, so the structure alone does not explain the bug: the cause must be found by reproducing it (Step 1), not assumed.
- Manifest (extension-api `Manifest`) has required fields `id, name, version, minApi, domains, capabilities`; `settings: List<SettingSpec(key, type, title, hint, options, default)>` with `type = "toggle"` giving a `SwitchRow` (`SETTING_TOGGLE`). Seed an extension as `db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))` then `db.extensions().upsertInstalled(InstalledExtension("e", "https://r/index.json", "Long Ext", "1", manifestJson, "", "sig", 0))` (see `HistorySettingsTest`), with `testDatabase()` and `testLibrary(db)` from `TestHost.kt`. `manifestJson` can be built with `lenientJson`-compatible text, e.g. `{"id":"e","name":"Long Ext","version":"1","minApi":"1.0.0","domains":["a.example"],"capabilities":[],"settings":[{"key":"s0","type":"toggle","title":"Toggle 0"}, ...30 of them]}`.
- Window faking: `testShell(...)` only offers 400x800 (compact), 1000x800, 1400x900. For landscape build the shell directly: `Shell(Navigator(ListStack(), Overlays(PlayerSheet())), NavigationSuiteType.ShortNavigationBarCompact, windowInfo(900, 400))` (`windowInfo` is in `TestHost.kt`: 900x400 is medium width, compact height), and run with `runDesktopComposeUiTest(900, 400)` so the real window is that small. Portrait: `runDesktopComposeUiTest(400, 800)` and `testShell()`. Existing example: `SettingsListDetailTest` (`runDesktopComposeUiTest(400, 800)`, `SettingsScreen(library, section, { section = it }, null)` inside `TestHost`).

### 1. Tests first (red, or the cause is Android-only)
`sharedUI/src/jvmTest/kotlin/ExtensionPageScrollTest.kt`, helper `openLongPage(wide: Boolean)` that seeds the 30-toggle extension, sets `requestedExtensionPage.value = "e"`, and renders `SettingsScreen(library, SettingsSection.INSTALLED, { }, null)` in the host above. Tests:
- `aLongExtensionPageScrollsToItsLastRowInPortrait` (400x800): the Uninstall button (text `ext_uninstall`) is not displayed at first (`assertIsNotDisplayed` or it is below the window), then `onNodeWithText(<ext_uninstall>).performScrollTo()` and `assertIsDisplayed()`; also `onNode(hasScrollAction()).performTouchInput { swipeUp() }` moves the first toggle off screen (its `positionInRoot().y` decreases).
- `aLongExtensionPageScrollsToItsLastRowInLandscape` (900x400, compact height), same assertions.
`performScrollTo` and `swipeUp` need exactly one scrollable ancestor: if there are several, that is itself the finding (nested scrollables).
Run `tyba-gradle :sharedUI:jvmTest --tests '*ExtensionPageScrollTest*'`.
- If a test is red on the JVM: it reproduces the bug; go to step 2. Commit the tests as "test(sharedui): extension page must scroll" (`Refs #398`).
- If both are green: the cause depends on Android only (touch slop, nested scroll with the app bar connection, IME insets). Then inspect, in this order, and add the matching test for the one you find: (a) `SettingsScreen`'s `Column(Modifier.fillMaxSize().barScroll(scroll))` puts a `nestedScroll` connection from the search-bar scroll behaviour above the detail pane: on one pane the page's `verticalScroll` offers scroll to a parent that may consume it; (b) a pointer-input or `toggleable`/`selectable` row consuming vertical drags (look at `SearchKeyRows`, `InputRow` in `ExtensionSettings.kt:346`, `IconAction`); (c) `BackHandler`/`PageBack` recomposition resetting scroll state: `ExtensionPage` replaces the Installed list inside the same `SettingsPage`, so the `rememberScrollState()` of `SettingsPage` is shared with the list the user scrolled before: `verticalScroll` keeps the old offset and max value is recomputed, which is fine, but a stale `ScrollState.maxValue` from a longer list could be the cause if the page measures before the list is removed. Reproduce whichever it is in a test, then fix.

### 2. Fix (green)
Fix inside `ExtensionPage.kt` (or `ExtensionSettings.kt` if the caller is wrong). Candidate fixes by cause:
- Page and list share the parent's scroll state: key the content so the page gets fresh state, e.g. in `ExtensionSettings` wrap the page in `key(open.id) { ExtensionPage(...) }`, and scroll the parent to the top when opening it (`ScrollState` is not reachable from here: if the fix needs `SettingsPage` to reset it, report it as the `SettingsScreen.kt` follow-up instead).
- A row consumes drags: make that row not consume vertical drags (use the standard `clickable`/`toggleable`, not a custom `pointerInput`).
- Nested scroll or fixed height inside the page: remove it; the page stays a plain `Column` inside `SettingsPage`'s scroll, never a second `verticalScroll` or a lazy list (that crashes with unbounded height).
Do not change `SettingsPage`. Run the new tests green and `ExtensionSettingsTest`, `SettingsListDetailTest`. Commit "fix(sharedui): the extension page scrolls on one pane" with `Closes #398`.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*ExtensionPageScrollTest*' --tests '*ExtensionSettingsTest*' --tests '*SettingsListDetailTest*'
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- The root cause is not proven by reading code: every layout in the path looks scrollable. If the JVM tests are green, the bug is Android-specific (touch input, nested scroll, insets) and the fix is a best reproduction; say so in the PR and leave "scroll the extension page on a real phone, portrait and landscape" to the final manual test list.
- If the cause is in `SettingsScreen.kt` (shared `SettingsPage`, the `barScroll` nested-scroll connection, the detail pane), this plan must not edit it (plan 002.3 does): hand it back as described in Scope.
- `requestedExtensionPage` is a process-wide state: reset it to null at the start of each test.
