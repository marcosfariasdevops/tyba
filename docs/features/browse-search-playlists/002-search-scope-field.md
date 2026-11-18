---
id: 002.1
title: Search scope in the search field (desktop header and phone/rail), scope panel, search keys, cached incremental scope changes; result source chips and the app bar close action removed
wave: 002
depends_on: [001.1]
---

## Goal
Grill items 1-3, "Search scope" section, UI side. One shared search scope (a set of source keys; empty = all) is picked inside the search field on both the desktop header field (`DesktopShell.kt` `SearchField`) and the phone/rail field (`BrowseScreen.kt`). A search runs only on the scoped sources, through 001.1's `searchScoped` cache, so adding a source fetches only that source and removing one filters locally. Typing `<trigger><key> ` sets the scope to that source. The result source FilterChip row and the Browse app bar close action go away; only a trailing trash icon clears. Explore follows the scope (its own source picker becomes a scope setter until 003.1 replaces the bar), and the Explore bar stays in place while searching, so no row sits alone.

## Scope
In: a new `SearchScope.kt` (state, leading control, panel), `SearchSession` and the search part of `BrowseScreen.kt`, `DesktopShell.kt` `SearchField`/`Header`/`TopNavShell`, `App.kt` wiring, the scope plumbing in `ExplorePane.kt` (`rememberExplore` follows the scope; `ExploreBar` gets `searching` and `onLeaveSearch`), strings in every locale, a test.
Not in: the bar's new look (inline section chips, "Sections" popup, source ✕ chip: 003.1), the channel strip and channels-only view (003.2: leave `ChannelChips` in place, called with the scoped list and no filter), Settings (done in 001.1).

## Files
- `ui/src/commonMain/kotlin/SearchScope.kt` (new)
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/kotlin/DesktopShell.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/ExplorePane.kt`
- `ui/src/commonMain/composeResources/{values,values-pt,values-zh}/strings_browse.xml` (only to drop strings this plan leaves unused)
- `ui/src/commonMain/composeResources/values/strings_search_scope.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_search_scope.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_search_scope.xml` (new)
- `ui/src/jvmTest/kotlin/SearchScopeTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/browse-search-playlists/grill.md` (whole "Search scope" section and "The bar during a search" / "Sections while searching" / "No lone rows" in the Browse bar section), `ui/src/commonMain/kotlin/BrowseScreen.kt` (`SearchSession`, `run`, the field, the source chip row, `ChannelChips`), `ExplorePane.kt` (`ExploreSession.source`, `rememberExplore`, `ExploreView`, `ExploreBar`, `SourceMenuChip`, `SectionMenuChip`), `DesktopShell.kt` (`TopNavShell`, `Header`, `HeaderRow`, `SearchField`, Ctrl+K), `App.kt` (where `SearchSession` is created and `TopNavShell` is called; `current` route), `Components.kt` (`Shell.pendingSearch`, `AppBar`, `IconAction`, `ChipRow`), `ExtensionIcon.kt`, and 001.1's `core/.../library/SearchCache.kt` (`SearchCache`, `searchScoped`) and `SearchKeys.kt` (`searchTrigger`, `searchKeyOverrides`, `searchKeys`, `parseSearchKey`). The approved prototype (look and behaviour only; it uses globals and Portuguese literals, which must not be copied): `git diff origin/dev...proto/browse-playlists -- ui/src/commonMain/kotlin/BrowseScreen.kt ui/src/commonMain/kotlin/DesktopShell.kt ui/src/commonMain/kotlin/App.kt` and `git show proto/browse-playlists:ui/src/commonMain/kotlin/ProtoSearchScope.kt` (`SearchScopeLead`, `ProtoAvatarStack`, `SearchScopePanel`, `trackBounds`, `toggle`). UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `SearchScope.kt` (new): the state, owned by `SearchSession` (no top-level mutable state):
   ```kotlin
   /** The sources a search runs on; [picked] empty = all. Shared by the header field, the phone field and Explore. */
   internal class SearchScope {
       var picked by mutableStateOf<Set<String>>(emptySet())
       var panelOpen by mutableStateOf(false)
       /** From All a click picks just that source; picking every source collapses back to All (empty). */
       fun toggle(key: String, all: List<String>)
       fun effective(all: List<String>): List<String>   // all filtered by picked; all when picked is empty or matches nothing
   }
   ```
   Plus composables used by both fields:
   - `SearchScopeLead(scope, sources, icons, names, typing: Boolean, fallback: @Composable () -> Unit)`: with fewer than 2 searchable sources it is just `fallback()` (the search icon; no panel). Otherwise a round clickable (`onClickLabel = search_scope_pick`, `Role.Button`) that opens the panel, showing `fallback()` when `picked` is empty and the field is empty, else an avatar stack of the effective sources' `ExtensionIcon`s (24.dp, overlapping by a third, max 4, each on a `surfaceContainerHigh` circle).
   - `SearchScopePanel(scope, sources, icons, names, field: IntRect?, query: String, trigger: String, keys: Map<String, String>)`: a `Popup` positioned at the field's left edge and bottom + 4.dp, clamped inside the window, as wide as the field, `focusable = false` (typing continues), `dismissOnClickOutside = true`, `onDismissRequest` closes the panel and clears focus. Content: `Surface(shape = shapes.large, surfaceContainerHighest, shadow 8.dp)` with a `FlowRow` (spacing `Spacing.sm`, padding `Spacing.md`): a "All" `FilterChip` (`search_scope_all`, selected when `picked` empty, click sets empty) and one `FilterChip` per searchable source with its `ExtensionIcon` leading; label is the name, or `search_scope_key_chip(name, trigger + key)` ("YouTube · !yt") while `query.startsWith(trigger)`. No title label. Only when 2+ searchable sources.
   - `Modifier.trackBounds(onBounds: (IntRect) -> Unit)` (window bounds via `onGloballyPositioned`).
2. `BrowseScreen.kt` `SearchSession`: constructor gains `now: () -> Long`; add `val sources = SearchScope()`, `val cache = SearchCache(now)`, `var ranScope by mutableStateOf<Set<String>>(emptySet())` (the scope the shown results were fetched for) and a private generation counter; drop `filter`. `clear()` also closes the panel and keeps `sources.picked` (scope survives clearing and section picks). `App.kt`: `SearchSession(scope, library.clock)`.
3. `BrowseScreen.kt` search logic:
   - `run(more)`: sources = `session.sources.effective(searchable keys)`. First page: `searched = query.trim()`, results/cursors/failed reset, scroll to top, `loading = true`, then `library.searchScoped(session.cache, searched, sources)`; more: `searchScoped(..., more = true)` and replace `results` with the returned merge. Every launch bumps the generation and drops its result if a newer one started. Error rule as today: `error` only when every asked source failed and there are no results.
   - Scope change while results (or an error) are on screen (`LaunchedEffect(session.sources.picked)` comparing with `ranScope`): removed sources: filter `results`, `cursors`, `failed` locally by key, no fetch. Added sources: keep results, cursors, scroll and chips; set `loading = true` only if some added source is not fresh in the cache (`isFresh`), call `searchScoped(cache, searched, sources)` and replace results with its merge (cached sources come back as they were; skeletons show only at the end through the existing `moreSkeletons` while loading). Never set `results = null` on a scope change. Update `ranScope`.
   - Search keys: collect `library.searchTrigger()` and `searchKeyOverrides()`; `keys = searchKeys(names of searchable sources in order, overrides)`. On every text change in either field: if `parseSearchKey(text, trigger, keys)` matches and there are 2+ searchable sources, set `picked = setOf(source)` and the text to the rest. Put this in one helper `SearchSession.onType(text, trigger, keys, searchable)` that returns the new text and also opens the panel when the text is not empty, so both fields use it.
   - `shell.pendingSearch` effect: unchanged apart from using the new `run`.
4. `BrowseScreen.kt` layout:
   - Remove the Browse app bar close `IconAction` (`browse_back_to_explore`) and the result source `FilterChip` row and its two loading `ChipBarSkeleton`s (grill: the scope is the only filter).
   - Phone/rail field (`!shell.topNav`): `leadingIcon = SearchScopeLead(... fallback = Icon(Search, browse_search, tint onSurfaceVariant))`; `trailingIcon` when the query is not empty: `IconAction(Icons.Default.Delete, search_clear, { session.clear() }, tint = onSurfaceVariant)`. Track its bounds; `onFocusChanged`; Esc (`onPreviewKeyEvent`, key down, while focused) closes the panel and clears focus, never the text. Typing goes through `session.onType`; clearing the text by hand (blank) while not loading calls `session.clear()` as today. Render `SearchScopePanel` right after the field.
   - Explore bar placement while searching: `exploreBar = explore?.takeIf { it.hasBar && searchable.isNotEmpty() }` (no longer hidden during results/loading/error). From rail width it stays in the `AppBar` `filters` slot, on a phone it sits under the field, both with and without a query, in the same place. Call `ExploreBar(view, icons, modifier, searching = results != null || loading || error != null, onLeaveSearch = session::clear)`.
   - `ChannelChips(list, subs, searched)` keeps working on the scoped list (drop its `filter` parameter: filter on `parseSourceKey` is no longer needed). 003.2 replaces it.
   - Panel closes on `DisposableEffect` dispose of BrowseScreen (leaving Browse).
5. `ExplorePane.kt` plumbing (003.1 redoes the bar UI; keep this minimal):
   - Remove `ExploreSession.source`. `rememberExplore(library, session, sources, scope: SearchScope)`: members = feedable keys in `scope.picked` when that is non-empty and not all of them, else all; one member -> that source (sections inline as today's single-source view); 2+ members -> the mixed newest-first feed over just those members (today's All logic over `members`).
   - `pickSource(key)` sets `scope.picked = if (key == ALL_SOURCES) emptySet() else setOf(key)`; `pickSection(s, id)` records `session.picked[s] = id` and, when there are 2+ feedable sources, sets `scope.picked = setOf(s)`.
   - `ExploreBar(view, icons, modifier, searching: Boolean = false, onLeaveSearch: () -> Unit = {})`: picking a section calls `onLeaveSearch()` before `pickSection`; while `searching` no section shows as selected (no check mark, the section chip shows the "Section" label instead of the picked title).
6. `DesktopShell.kt` + `App.kt`: `TopNavShell(..., search: SearchSession, ...)` passes the session down to `SearchField`. The header field's value becomes `search.query` (one query for header and Browse; `session.clear()` then clears the header too); submit still calls `onSearch` (`pendingSearch`). Leading: `SearchScopeLead`; trailing: when the query is not empty, the trash `IconAction` (`search_clear`, onSurfaceVariant) that calls `search.clear()`, else the existing Ctrl+K hint. Esc closes the panel and clears focus, never the text (today it clears the text: change that). Typing goes through `search.onType`. Render `SearchScopePanel` anchored to the field's bounds. When the selected nav entry changes (`LaunchedEffect(entries.indexOfFirst { it.selected })`), close the panel and clear focus. Sources, icons and names come from `rememberBrowseSources`/`rememberSourceIcons`/`LocalExtensionTexts` inside `SearchField` (pass `library` down, or compute them in `App.kt` and pass a small holder; do not use globals).
7. Strings, new `strings_search_scope.xml` in `values`, `values-pt`, `values-zh`:
   - `search_scope_all`: "All" / "Todas" / "全部"
   - `search_scope_pick`: "Choose sources" / "Escolher fontes" / "选择来源"
   - `search_scope_key_chip`: "%1$s · %2$s" (same in all three)
   - `search_clear`: "Clear search" / "Limpar busca" / "清除搜索"
   Remove `browse_all` and `browse_back_to_explore` from every locale's `strings_browse.xml` only if nothing references them any more (`grep -rn` first).
8. `SearchScopeTest.kt` (ui): `toggle` from All picks one; toggling a second adds it; toggling every source collapses to empty; toggling the only picked one leaves empty; `effective` of empty = all, of a stale key set = all. A compose test of `SearchScopePanel` in `TestHost` with two `BrowseSource`s and `field = IntRect(0, 0, 400, 48)`, `panelOpen = true`: "All" and both names show; clicking the second source sets `picked` to it; with `query = "!"` the chip reads "Beta · !be".

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*SearchScopeTest*' --tests '*ExploreMenuTest*' --tests '*StringResourcesTest*' --tests '*ScreensSemanticsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -rqn 'Proto\|protoVariant' ui/src/commonMain/kotlin
! grep -q 'var filter' ui/src/commonMain/kotlin/BrowseScreen.kt
! grep -q 'var source by' ui/src/commonMain/kotlin/ExplorePane.kt
grep -q 'searchScoped' ui/src/commonMain/kotlin/BrowseScreen.kt
for l in values values-pt values-zh; do grep -q 'name="search_clear"' ui/src/commonMain/composeResources/$l/strings_search_scope.xml || exit 1; done
```

## Risks
- `ExploreMenuTest` builds `ExploreView` positionally; keep `ExploreView`'s constructor as is (pickSource/pickSection lambdas) so it still compiles and passes; 003.1 rewrites the test.
- Desktop `Popup` with `dismissOnClickOutside` also fires for a click on the field's own leading control; make the leading control open the panel on click even right after a dismiss (check in the running app: `mst desktop`).
- `search.query` is now shared by the header and Browse: typing in the header on another tab must not run a search until submit (it only sets the text and opens the panel).
- The scope is in memory (per app run), as in the prototype; only the trigger and the keys are persisted (001.1).
