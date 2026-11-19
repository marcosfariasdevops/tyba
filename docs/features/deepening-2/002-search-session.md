---
id: 002.2
title: Search and Explore sessions in core (SearchSession, ExploreSession)
wave: 002
depends_on: [001.1]
---

## Goal
Move Browse's search state machine (`ui/.../BrowseScreen.kt`: the `SearchSession` results fields, `apply`, `fetch`, `run`, the scope `LaunchedEffect`, the `pendingSearch` effect) and Explore's paging (`ui/.../ExplorePane.kt`: `ExploreSession`, the rules inside `rememberExplore`) into two core holders made by `Library` factories, the same shape as `ChannelTabs` (StateFlows plus a few commands). Cache freshness (`SearchCache.isFresh`) moves behind the seam: the UI never calls it. `Shell.pendingSearch` goes away; the desktop header search calls `submit(query)`.

Depends on 001.1 for `errorText()` (`io.gitlab.marcosfariasdev.tyba.core.extension.errorText`), used for every error text here.

## Scope
In scope: new core holders and their tests; `BrowseScreen.kt`, `ExplorePane.kt`, `App.kt`, `Components.kt` (`Shell.pendingSearch`), `DesktopShell.kt` (type rename only); `SearchCache.kt` gets a test seam.

Behaviour stays the same except one choice the grill left open: `submit` while a search is loading supersedes it (the old result is dropped by generation); today the second Enter was ignored.

Not in scope: typing and scope parsing (`onType`, `SearchScope`, the scope panel), the search channels strip, `sourcedItems` and its `MediaEntry` call, `SubscribeDialog`, the layout action. `Browse.kt` (`searchAll`, `fetchSearch`, `mergeSearch`) stays as 001.1 left it.

## Files
- `core/src/commonMain/kotlin/library/SearchSession.kt` (new)
- `core/src/commonMain/kotlin/library/ExploreSession.kt` (new)
- `core/src/commonMain/kotlin/library/SearchCache.kt`
- `core/src/commonTest/kotlin/library/SearchSessionTest.kt` (new)
- `core/src/commonTest/kotlin/library/ExploreSessionTest.kt` (new)
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/kotlin/ExplorePane.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/Components.kt`
- `ui/src/commonMain/kotlin/DesktopShell.kt`
- `ui/src/jvmTest/kotlin/ExploreMenuTest.kt` (only if it stops compiling)

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `SearchCache.kt`: keep `searchScoped(cache, query, sources, more)` public with the same behaviour, now a one-liner over
   `internal suspend fun Library.searchScopedWith(fetch: suspend (query: String, targets: List<Pair<String, String?>>) -> List<SourceResult>, cache: SearchCache, query: String, sources: List<String>, more: Boolean): SearchPage`
   (the current body, calling `fetch` where it calls `fetchSearch`). `SearchCacheTest` stays green unchanged.
3. `SearchSession.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`):
   ```kotlin
   public data class SearchState(
       /** The query the shown results are for; "" before a search and after [SearchSession.clear]. */
       val searched: String = "",
       /** Null: nothing to show (Browse shows Explore) unless [loading] or [error]. */
       val results: List<SourcedItem>? = null,
       val cursors: Map<String, String> = emptyMap(),
       /** Source key -> error, for sources that failed this round while others answered. */
       val failed: Map<String, String> = emptyMap(),
       val loading: Boolean = false,
       /** Every source asked this round failed and nothing is left to show: their errors joined by "; ". */
       val error: String? = null,
   )

   /** Browse's search. Outlives the Browse destination (App holds it). Not thread-safe: call from one dispatcher (the UI's). */
   public class SearchSession internal constructor(
       private val scope: CoroutineScope,
       private val cache: SearchCache,
       private val run: suspend (cache: SearchCache, query: String, sources: List<String>, more: Boolean) -> SearchPage,
   ) {
       public val state: StateFlow<SearchState>
       /** Source keys in scope, in order. Shrinking filters what is shown; growing fetches only added sources that are not fresh in the cache. A query submitted before the first non-empty scope runs when it arrives. */
       public fun setScope(sources: List<String>)
       /** A new search for [query] (trimmed) over the scope; blank is ignored; supersedes a running one. */
       public fun submit(query: String)
       /** Next page of every source in scope with a cursor; ignored while loading or without cursors. */
       public fun loadMore()
       /** Drops a running search and the results; the scope stays. */
       public fun clear()
   }

   public fun Library.searchSession(scope: CoroutineScope): SearchSession =
       SearchSession(scope, SearchCache(clock)) { c, q, s, m -> searchScoped(c, q, s, m) }
   ```
   Port the logic exactly from `BrowseScreen.kt` (read it before deleting): generation counter (`begin` / `isCurrent`); `apply(page, asked)` (all asked failed and no items -> `error`, `failed` empty; else `failed = page.failed`); `asked` = sources with a cursor (more) or sources not fresh in the cache (new); a new search resets results/cursors/failed and records the ran scope; the fetch catches non-cancellation exceptions into `error = e.errorText()` and clears `loading` only when still current. Port the scope `LaunchedEffect` into `setScope` (the `shown` / `had` / `added` / `stale` rules and the `// why: removing a source filters ...` comment). Keep the `ranScope` bookkeeping private.
4. `ExploreSession.kt`:
   ```kotlin
   public const val EXPLORE_ALL: String = "*"
   public data class FeedState(val items: List<SourcedItem> = emptyList(), val cursor: String? = null, val loading: Boolean = true, val error: String? = null)
   public data class ExploreState(
       /** A source key, or [EXPLORE_ALL]. */
       val source: String,
       /** Loaded, non-empty sections per member source key, in member order; null while none has loaded. */
       val sections: List<Pair<String, List<FeedSection>>>?,
       /** The shown section; null under All. */
       val section: FeedSection?,
       val sectionsError: String?,
       val feed: FeedState?,
   )
   /** Explore's feeds. Not thread-safe: call from one dispatcher (the UI's). */
   public class ExploreSession internal constructor(
       private val scope: CoroutineScope,
       private val loadSections: suspend (sourceKey: String) -> List<FeedSection>,
       private val loadPage: suspend (sourceKey: String, sectionId: String, cursor: String?) -> Page<Item>,
   ) {
       /** Null until [show] gets a non-empty [feedable]. */
       public val state: StateFlow<ExploreState?>
       /** [feedable]: every source key with feeds, in order; [picked]: the search scope. A scope of all of them, or none, is All. Loads missing sections, then the first page of every feed shown. */
       public fun show(feedable: List<String>, picked: Set<String>)
       public fun pickSection(source: String, sectionId: String)
       public fun loadMore()
   }
   public fun Library.exploreSession(scope: CoroutineScope): ExploreSession
   ```
   Port from `ExplorePane.kt`: `loadSections` (once per source, failure kept), `load` (the guards; `distinctBy { it.item.id }` on more; `nextCursor?.takeIf { items.isNotEmpty() }`; error keeps the previous items on more), the member rule, the section pick (picked id else first), "under All each source shows its first section" (keep that `// why:`), the merged `FeedState` (All: `newestFirst` of each source's items; cursor = first non-null; loading = sections pending or any feed missing or loading; errors joined by "; "), and `sectionsError` only when nothing loaded and nothing pending. The factory wraps items as `SourcedItem(ext, item, sid)` from `parseSourceKey(key)` over `feeds(ext, sid)` / `feed(ext, section, cursor, sid)`. Recompute `state` after every sections or feed change and start the first page of any newly shown feed.
5. UI:
   - `BrowseScreen.kt`: rename the UI class to `BrowseSession` holding only UI state: `query` (the text field), `sources = SearchScope()`, `grid`, `exploreGrid`, `search = library.searchSession(scope)`, `explore = library.exploreSession(scope)`, `onType(...)` unchanged, `clear()` (query "", panel closed, `search.clear()`), and `submit(q)` (query = q, scroll `grid` to 0, `search.submit(q)`, panel closed). `BrowseScreen` collects `search.state`; a `LaunchedEffect(session.sources.picked, keys) { session.search.setScope(session.sources.effective(keys)) }`; Enter calls `session.submit(query)`; "Load more" calls `search.loadMore()`. Delete `apply`, `fetch`, `run`, the scope effect, the `pendingSearch` effect and the `var x by session::x` lines. Keep the "set before the next frame" behaviour: `submit` sets `loading` synchronously before launching.
   - `ExplorePane.kt`: delete `ExploreSession`, `FeedState`; keep `ExploreView` with the same constructor (its `state` is the core `FeedState?`) so `ExploreMenuTest` compiles; keep `internal const val ALL_SOURCES = EXPLORE_ALL`. `rememberExplore(library, session.explore, sources, scope)` becomes: `LaunchedEffect(ids, scope.picked) { explore.show(ids, scope.picked) }`, collect `explore.state`, scroll `exploreGrid` to 0 on a change of `(source, section?.id)`, and map to `ExploreView` (`loadMore = explore::loadMore`, `pickSection = { s, id -> explore.pickSection(s, id); if (ids.size > 1) scope.picked = setOf(s) }`, `resetScope` as today). `ExplorePane` takes the grid state instead of the old session.
   - `Components.kt`: remove `pendingSearch` from `Shell`.
   - `App.kt`: `val search = remember { BrowseSession(library, scope) }`; `onSearch = { q -> search.submit(q); if (current != Routes.BROWSE) select(Destination.Browse) }`.
   - `DesktopShell.kt`: `SearchSession` -> `BrowseSession` in the parameter types; nothing else.
6. Tests (`runTest`, holders on `backgroundScope`, fetches driven by `CompletableDeferred` or recording lambdas, like `ChannelTabsTest`):
   - `SearchSessionTest.kt`, with `SearchSession(backgroundScope, SearchCache({ t })) { c, q, s, m -> lib.searchScopedWith(fake, c, q, s, m) }` over `testLibrary()` and a `fake` that records `(query, targets)` and returns `SourceResult`s:
     - `staleGenerationDropped`: submit "a" (held), submit "b", release "a": state shows b's items only; `clearDropsRunning`.
     - `allSourcesFailedIsError` (error = both messages joined, `failed` empty) vs `partialFailure` (items shown, `failed` has one key, `error` null).
     - `scopeGrowFetchesOnlyAdded`: scope [a], search, scope [a, b]: the fake's next targets are only b; items from both, a's from the cache.
     - `scopeShrinkFilters`: scope [a, b] -> [a]: results, cursors and failed keep only a; no fetch.
     - `repeatedQueryHitsCache`: submit "q" twice within the TTL: the second round fetches nothing; after the TTL (advance `t`) it fetches again.
     - `submitBeforeScopeRunsLater`: submit with no scope set, then `setScope([a])`: one search for the query.
     - `loadMoreAppendsAndIgnoredWhileLoading`.
   - `ExploreSessionTest.kt`, with fake `loadSections` / `loadPage`:
     - `singleSourcePaging`: page 1 items [1, 2] cursor "p2"; `loadMore` -> [1, 2, 3], cursor null; a page with no items drops the cursor.
     - `allMergesNewestFirst`: two sources picked none -> `source == EXPLORE_ALL`, each source's first section loaded, items in `newestFirst` order, cursor from the first that has one.
     - `memberRule`: picked = all feedable -> All; picked = one -> that source.
     - `pickSection`: loads that section's first page; `section` follows.
     - `sectionsErrorOnlyWhenNothingLoaded`: one fails, one loads -> no `sectionsError`; both fail -> the first error's text.
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*SearchSessionTest*' --tests '*ExploreSessionTest*' --tests '*SearchCacheTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
! grep -rn 'pendingSearch' ui/src
! grep -rn 'isFresh' ui/src
! grep -nE 'class ExploreSession|searchScoped\(|simpleName' ui/src/commonMain/kotlin/BrowseScreen.kt ui/src/commonMain/kotlin/ExplorePane.kt
grep -q 'searchSession(' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'exploreSession(' ui/src/commonMain/kotlin/BrowseScreen.kt
```

## Risks
- `searchSession` / `exploreSession` live on App's `rememberCoroutineScope()`, as the old session did, so results survive navigation within the app and are cancelled with the window.
- The core holders read and write `MutableStateFlow`s from the UI dispatcher only; do not add locks.
- `ExploreView` keeps its constructor for `ExploreMenuTest`; if a field type change still breaks that test, adapt the test's arguments only.
- Scroll-to-top on a new search moved from the session into `BrowseSession.submit`; the desktop header search goes through the same method.
