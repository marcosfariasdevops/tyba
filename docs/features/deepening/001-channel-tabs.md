---
id: 001.3
title: ChannelTabs state holder for the channel page tabs
wave: 001
depends_on: []
---

## Goal
Move the channel tabs' paging state machine out of `ChannelScreen.kt` (the `TabState` class, `load(...)` and the `LaunchedEffect` that starts a tab, roughly lines 106-215) into a plain, testable `ChannelTabs` class in core, with coroutine tests. The screen only renders its StateFlows and calls `select` / `loadMore`.

## Scope
In scope: new `ChannelTabs` (core), its tests, and `ChannelScreen.kt` switched to it. Behaviour stays the same:
- default tab: the saved one when the channel lists it, else VIDEOS when listed, else the first tab;
- the first time a tab is selected, its cached page (`cachedTab`) shows at once, then the fetch (`channelTab` with no cursor) replaces it; a tab starts only once;
- `loadMore` fetches with the stored cursor and merges items, playlists and posts `distinctBy { it.id }`; ignored while that tab is loading or has no cursor;
- a failed fetch stores the error message (`e.message ?: e::class.simpleName`) and, when nothing was shown yet, an empty `TabPage()`; `CancellationException` is rethrown.

Not in scope: the header, the local (non-remote) channel list, the subscribe/unsubscribe buttons, `library.db.extensions()` in this file (002.1 owns it), `Library.density(...)` (keep the call as is).

## Files
- `core/src/commonMain/kotlin/library/ChannelTabs.kt`
- `core/src/commonTest/kotlin/library/ChannelTabsTest.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `core/src/commonMain/kotlin/library/ChannelTabs.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`):
   ```kotlin
   /** One tab's paging state; [page] is null until the cached page or the first fetch arrives. */
   public data class TabState(
       val page: TabPage? = null,
       val cursor: String? = null,
       val loading: Boolean = false,
       val loadingMore: Boolean = false,
       val error: String? = null,
   )

   /** The tabs of one channel page. Not thread-safe: call from one dispatcher (the UI's). */
   public class ChannelTabs(
       private val scope: CoroutineScope,
       private val cached: suspend (CreatorTab) -> TabPage?,
       private val fetch: suspend (tab: CreatorTab, cursor: String?) -> TabPage,
   ) {
       public val tabs: StateFlow<List<CreatorTab>>
       public val selected: StateFlow<CreatorTab?>
       /** Hot per-tab state; the same flow for the same tab. */
       public fun state(tab: CreatorTab): StateFlow<TabState>
       /** The channel's tabs, once its info arrives. Selects [preferred] when listed, else VIDEOS, else the first; starts that tab. */
       public fun setTabs(available: List<CreatorTab>, preferred: CreatorTab? = null)
       /** Ignored for a tab not in [tabs]. Starts the tab the first time. */
       public fun select(tab: CreatorTab)
       /** Next page of the selected tab, merged distinctBy id. */
       public fun loadMore()
   }

   public fun Library.channelTabs(scope: CoroutineScope, source: String, creatorId: String): ChannelTabs =
       ChannelTabs(scope, { cachedTab(source, creatorId, it) }, { t, c -> channelTab(source, creatorId, t, c) })
   ```
   Keep the existing `// why: the cached first page is drawn at once, then replaced in place by the fetch` comment on the start logic. `setTabs` called again with the same list must not restart anything.
3. `ChannelScreen.kt`: delete `TabState`, `states`, `load(...)` and the start `LaunchedEffect`. Add `val holder = remember(route) { library.channelTabs(scope, route.source, route.creatorId) }`; a `LaunchedEffect(holder, info)` that calls `holder.setTabs(info.tabs, CreatorTab.entries.firstOrNull { it.name == savedTab })` when `info?.hasUploads == true`; `val tab = if (!remote) null else holder.selected.collectAsState().value`; `val state = tab?.let { holder.state(it).collectAsState().value }`. The tab row's `onClick` sets `savedTab = t.name` and calls `holder.select(t)`; "Load more" calls `holder.loadMore()`. Map the old fields one to one (`state.page`, `state.cursor`, `state.loading`, `state.loadingMore`, `state.error`). Remove imports that become unused (`cachedTab`, `channelTab`, `CancellationException`, `mutableStateOf` only if unused).
4. `core/src/commonTest/kotlin/library/ChannelTabsTest.kt` (`runTest`, the holder on `backgroundScope`, fetch driven by `CompletableDeferred` or lambdas that record calls; no Library needed):
   - `defaultTab`: `[SHORTS, VIDEOS]` selects VIDEOS; `[SHORTS, LIVE]` selects SHORTS; preferred LIVE when listed wins; preferred not listed falls back to VIDEOS.
   - `cachedPageThenFetch`: cached page A shows while the fetch is pending (`loading == true`), then page B replaces it with `cursor == B.nextCursor`, `loading == false`.
   - `loadMoreMergesDistinct`: first page items [1, 2] with cursor "p2"; `loadMore` calls fetch with "p2", returns [2, 3] and no cursor; items are [1, 2, 3], cursor null; another `loadMore` does not call fetch. Same for playlists and posts.
   - `loadMoreIgnoredWhileLoading`.
   - `startsOncePerTab`: select VIDEOS, SHORTS, VIDEOS: fetch(VIDEOS, null) ran once.
   - `errorKeepsCachedOrEmpty`: fetch throws `IllegalStateException("boom")`: `error == "boom"`, page is the cached page when there was one, else `TabPage()`; `loading == false`.
   - `selectUnknownTabIgnored`.
5. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*ChannelTabsTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest
! grep -nE 'class TabState|cachedTab\(|channelTab\(' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'channelTabs(' ui/src/commonMain/kotlin/ChannelScreen.kt
```

## Risks
- `rememberCoroutineScope()` is the holder's scope; it is cancelled when the screen leaves, which also cancels in-flight fetches, as today.
- The holder is keyed on `route`; `savedTab` (rememberSaveable) still restores the tab after a configuration change through `setTabs(..., preferred)`.
- `TabState` is a new public name in core's `library` package; check nothing else there is called `TabState` (the old one was private to the ui file).
