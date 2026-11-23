---
id: 001.4
title: One ListDetail module for Library, Settings and a bookmark channel
wave: 001
depends_on: []
---

## Goal
`LibraryScreen.kt:114-194`, `SettingsScreen.kt:280-394` and `BookmarkPages.kt:107-160` each hand-roll Material's list-detail scaffold (directive, `rememberListDetailPaneScaffoldNavigator`, `BackHandler`, `AnimatedPane` with test tag and preferred width, per-pane `BoxWithConstraints`, drag handle with anchors) and their own sync between the selection and the navigator (Library: initial history List+Detail, `:131-143`; Settings: two `LaunchedEffect`s, `:319-331`, and a `lastSection` kept during the exit animation, `:314-318`; Bookmarks: the selection is the navigator's content key with a pop-until loop, `:118-125`). One `ListDetail` module in `AdaptiveLayout.kt`, beside `HeaderBeside`, owns the invariant "on one pane, the selection is null iff the list pane shows", with Back and the navigator sync inside; the screens own only their selection.

## Scope
In scope:
- `AdaptiveLayout.kt`: new `ListDetail` and `ListDetailPane`.
- `LibraryScreen.kt`, `SettingsScreen.kt`, `BookmarkPages.kt`: render through `ListDetail`; their navigator code goes.
- The bookmark channel page's pane tags become `bookmark-list-pane` / `bookmark-detail-pane` (the handle stays `bookmark-pane-handle`, the empty state `bookmark-item-empty`); `BookmarkPanesTest.kt` follows. Library and Settings tags are unchanged (`library-*`, `settings-*`; `ShotsNav.kt:83` reads `library-list-pane`).

Behaviour is unchanged (ADR 0046, 0047, 0051 stand): Library opens on its start section with the list one Back away; on two panes Library and Settings leave Back to the screen around them, a bookmark channel's Back clears the picked item; Settings on two panes with nothing picked shows the first category; a page being left stays drawn while its pane animates out; deleting the open bookmark item's last bookmark closes its pane.

Not in scope: `HeaderBeside` (unchanged), `GroupsScreen.kt` (001.2), `SubscriptionsScreen.kt`/`FeedScreen.kt` (001.5), `DevicesSettings.kt` and the other settings pages (001.7 edits `DevicesSettings.kt`), `PlayerScreen.kt` (001.3; its `SupportingPaneScaffold` stays), the second scaffold in `LibraryScreen.kt:276` (the queue's supporting pane, keep it), `ui/src/jvmTest/kotlin/TestHost.kt`, `desktopApp/src/test/**`.

## Files
- `ui/src/commonMain/kotlin/AdaptiveLayout.kt`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/kotlin/BookmarkPages.kt`
- `ui/src/jvmTest/kotlin/ListDetailTest.kt`
- `ui/src/jvmTest/kotlin/BookmarkPanesTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. `AdaptiveLayout.kt` (package `io.gitlab.marcosfariasdev.tyba.ui`), after `HeaderBeside`:
   ```kotlin
   /** What a pane of [ListDetail] is given: its own [width], whether both panes show, and the way back to the list (null on two panes). */
   internal class ListDetailPane(val width: Dp, val twoPane: Boolean, val back: (() -> Unit)?)

   /** Two panes fit [info]'s window (Material's directive), so [ListDetail] shows the list and the detail side by side. */
   internal fun listDetailTwoPane(info: WindowAdaptiveInfo): Boolean

   /**
    * Material's list-detail layout (ADR 0046, 0047) driven by one [selected] key that the caller owns (saveable, deep links): on one pane the
    * list shows iff [selected] is null, else the detail; on two panes both show. Back, the system's or [ListDetailPane.back], calls
    * [onSelect] with null; on two panes only when [backOnTwoPanes]. [detail] gets the selection, or on one pane the last one while its pane
    * animates out; null only on two panes with nothing picked. Panes are tagged "$tag-list-pane", "$tag-detail-pane", "$tag-pane-handle";
    * [listWidth] and [anchors] size the list pane on two panes.
    */
   @Composable
   internal fun <K : Any> ListDetail(
       selected: K?,
       onSelect: (K?) -> Unit,
       tag: String,
       listWidth: Dp,
       anchors: List<PaneExpansionAnchor>,
       modifier: Modifier = Modifier,
       info: WindowAdaptiveInfo = currentWindowAdaptiveInfoV2(),
       backOnTwoPanes: Boolean = false,
       list: @Composable (ListDetailPane) -> Unit,
       detail: @Composable (key: K?, pane: ListDetailPane) -> Unit,
   )
   ```
   Implementation rules:
   - `directive = calculatePaneScaffoldDirective(info)`, `twoPane = directive.maxHorizontalPartitions > 1` (= `listDetailTwoPane`).
   - The navigator has no content key: `rememberListDetailPaneScaffoldNavigator<Nothing>(scaffoldDirective = directive, initialDestinationHistory = listOfNotNull(ThreePaneScaffoldDestinationItem<Nothing>(ListDetailPaneScaffoldRole.List), if (selected != null) ThreePaneScaffoldDestinationItem<Nothing>(ListDetailPaneScaffoldRole.Detail) else null))`.
   - Sync, one effect: `LaunchedEffect(selected != null) { val onDetail = navigator.currentDestination?.pane == ListDetailPaneScaffoldRole.Detail; if (selected != null && !onDetail) navigator.navigateTo(ListDetailPaneScaffoldRole.Detail) else if (selected == null && onDetail) navigator.navigateBack() }`.
   - `BackHandler(enabled = selected != null && (!twoPane || backOnTwoPanes)) { onSelect(null) }`; `pane.back = if (twoPane) null else ({ onSelect(null) })`.
   - The last key: a `remember`ed plain holder (not snapshot state, so composition does not write state) updated with `selected` whenever it is non-null; `detail` gets `selected ?: if (twoPane) null else last`.
   - `ListDetailPaneScaffold(directive, navigator.scaffoldState, listPane = { AnimatedPane(Modifier.testTag("$tag-list-pane").then(if (twoPane) Modifier.preferredWidth(listWidth) else Modifier)) { BoxWithConstraints(Modifier.fillMaxSize()) { list(ListDetailPane(maxWidth, twoPane, null)) } } }, detailPane = { AnimatedPane(Modifier.testTag("$tag-detail-pane")) { BoxWithConstraints(Modifier.fillMaxSize()) { detail(..., ListDetailPane(maxWidth, twoPane, back)) } } }, paneExpansionState = rememberPaneExpansionState(keyProvider = navigator.scaffoldValue, anchors = anchors), paneExpansionDragHandle = { the VerticalDragHandle block of `HeaderBeside` with testTag("$tag-pane-handle") }, modifier = modifier)`.
3. `LibraryScreen.kt` `LibraryScreen` (`:117-188`): keep `start`, `picked`, `section`, the early return, `sectionState`, `margin`, `LocalGridMargin`. Add `var onSection by rememberSaveable { mutableStateOf(true) }` (Library opens on its section with the list one Back away). `ListDetail(selected = if (onSection) section else null, onSelect = { s -> if (s == null) onSection = false else { picked = s; onSection = true } }, tag = "library", listWidth = Sizes.sideNav, anchors = LibraryPaneAnchors, list = { Column(Modifier.fillMaxSize()) { AppBar(...); SectionList(section, margin) { onSelect-equivalent } } }, detail = { key, pane -> val shown = key ?: section; val bar = SectionBar(stringResource(shown.label), pane.back); sectionState.SaveableStateProvider(shown.name) { when (shown) { ... pane.width ... } } })`. Remove the directive, navigator, `select`, `BackHandler`, the scaffold and its imports.
4. `SettingsScreen.kt` `SettingsScreen` (`:283-387`): `val multiPane = listDetailTwoPane(window)` replaces `:308-309`; keep `inner.inAppBar = !multiPane`, the two-pane `AppBar` above, `LocalSettingFocus`/`LocalInnerPage`. Replace `:310-332` and the scaffold (`:337-385`) with `ListDetail(selected = section, onSelect = { if (it == null) onSection(null) else onSection(it) }, tag = "settings", listWidth = Sizes.settingsNav, anchors = SettingsPaneAnchors, info = window, list = { Column(Modifier.fillMaxSize()) { ...today's list pane body... } }, detail = { key, pane -> val category = (key ?: SettingsSection.entries.first()).category; ...today's detail pane body, with `pane.back ?: {}` where `pageBack` was used: `AppBar(inner.title ?: stringResource(category.title), inner.back ?: pane.back)`... })`. The `category` used by `CategoryList` in the list pane is `(section ?: SettingsSection.entries.first()).category` on two panes (the list shows only on two panes or with nothing picked). Remove `lastSection` (`:314-316`), `pageBack`, both `LaunchedEffect`s and the `BackHandler`; keep the search, focus and `InnerPage` code. Keep the `// why:` comments that still apply (`:280`, `:317` moves into the null-key mapping, `:364`).
5. `BookmarkPages.kt` `BookmarkChannelPage` (`:111-151`): `var selected by rememberSaveable { mutableStateOf<String?>(null) }`; `val item = c.items.firstOrNull { it.key == selected }`; `LaunchedEffect(selected, item) { if (selected != null && item == null) selected = null }` (keep its `// why:`); `ListDetail(selected, { selected = it }, tag = "bookmark", listWidth = ItemsPaneWidth, anchors = ItemsPaneAnchors, backOnTwoPanes = true, list = { pane -> BookmarkItemsList(library, c, pane.width, selected, onBack) { g -> selected = g.key } }, detail = { key, pane -> val shown = c.items.firstOrNull { it.key == key }; if (shown == null) EmptyState(..., Modifier.testTag("bookmark-item-empty")) else BookmarkItemPage(shown, pane.back, onEdit, onDelete) })`. Remove `closeItem`, the navigator and the scaffold imports. Keep the `// why:` at `:121` only if it still explains something (Back on two panes clears the pick: move it to the `backOnTwoPanes = true` argument).
6. Tests.
   - `BookmarkPanesTest.kt`: `bookmark-items-pane` -> `bookmark-list-pane` everywhere; no other change; it must pass.
   - New `ListDetailTest.kt` (`runDesktopComposeUiTest`, a `SystemBack` helper copied from `GroupsPanesTest.kt:37-45`; host a `ListDetail<String>` over `rememberSaveable` selection with `Text` panes inside `TestHost(testLibrary())` or a bare `MaterialTheme`): `onePaneShowsTheListIffNothingIsPicked` (400x800: list only; pick "a" -> detail only and it reads "a"; system Back -> list only, selection null); `onePaneDetailBackClearsTheSelection` (`pane.back` non-null on one pane and clears it); `aSelectionMadeBeforeShowsTheDetailFirst` (start with "a" picked: detail only); `twoPanesShowBothAndLeaveBackAlone` (1200x800: both panes and the handle exist, `pane.back` null, system Back keeps "a"); `twoPanesBackClearsWhenAsked` (`backOnTwoPanes = true`: system Back clears, detail gets null); `twoPanesWithNothingPickedGiveNull`.
   - `LibraryPanesTest`, `SettingsListDetailTest`, `SettingsSearchScreenTest`, `BookmarkPanesTest`, `NavigatorTest` must pass unchanged (except the tag rename above).
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*ListDetailTest*' --tests '*LibraryPanesTest*' --tests '*SettingsListDetailTest*' --tests '*SettingsSearchScreenTest*' --tests '*BookmarkPanesTest*' --tests '*NavigatorTest*' --tests '*PaneSizeClassTest*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
grep -q 'internal fun <K : Any> ListDetail(' ui/src/commonMain/kotlin/AdaptiveLayout.kt
! grep -nE 'rememberListDetailPaneScaffoldNavigator|ListDetailPaneScaffold\(|BackHandler' ui/src/commonMain/kotlin/LibraryScreen.kt ui/src/commonMain/kotlin/SettingsScreen.kt ui/src/commonMain/kotlin/BookmarkPages.kt
test "$(grep -rl 'rememberListDetailPaneScaffoldNavigator' ui/src/commonMain)" = "ui/src/commonMain/kotlin/AdaptiveLayout.kt"
! grep -rn 'bookmark-items-pane' ui/src desktopApp/src
```

## Risks
- `preferredWidth` is now applied to the list pane only on two panes (Settings already did so); on one pane the scaffold gives the pane the full width either way, which `LibraryPanesTest` and `BookmarkPanesTest` check.
- Library used `value = navigator.scaffoldValue`; `ListDetail` uses `scaffoldState` like Settings and Bookmarks did (it also carries the predictive-back progress). Pane visibility is the same.
- A bookmark pick was the navigator's content key and now is `rememberSaveable` state: it survives recreation the same way, and the history no longer holds several items (Back always means the list, as the old pop loop forced).
- `BackHandler` order: `ListDetail`'s handler is registered inside the screen, so it still wins over the shell's Back while a page is open, as the screens' own handlers did.
- Siblings: 001.2 owns `GroupsScreen.kt`; 001.3 owns the player UI and `DesktopShell.kt`; 001.5 owns `FeedScreen.kt`, `SubscriptionsScreen.kt`; 001.7 owns `DevicesSettings.kt`. Do not edit them, nor `TestHost.kt`, `GroupsPanesTest.kt` (copy its helper, do not move it).
