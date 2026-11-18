---
id: 001.2
title: Back from a search result returns to the search with its query, results and scroll position
wave: 001
depends_on: []
---

## Goal
Grill feature 1 / Q8. Opening a channel, a playlist or a video from Browse search and going back must land on the same search: same query, same results (including pages loaded with "Load more"), same source filter, same scroll position. Today it lands on an empty Browse ("use the search field", or on the desktop header layout "use the header search"), which reads as "back to main".

Root cause: `BrowseScreen` keeps `results`, `cursors`, `failed`, `error`, `searched` and `loading` in plain `remember`, and its `LazyGridState` in `rememberLazyGridState()`. A channel or remote playlist is a separate `NavHost` destination (`ChannelRoute`, `RemotePlaylistRoute` in `App.kt`), so navigating to one disposes the Browse composition; `remember` state is dropped, and coming back recomposes Browse with `results == null`. Only `query` and `filter` survive (`rememberSaveable`). The search coroutine also runs in the screen's `rememberCoroutineScope()`, so a search still loading when the user leaves is cancelled.

## Scope
In: hoist the search state out of the Browse composition into a holder owned by `App`, so it lives as long as the app UI; launch searches in the app-level scope; reset scroll on a new query; screenshot checks with assertions for the three paths.
Not in: persisting the search across process death or Android activity recreation (only `query` keeps doing that), the desktop header search field (`DesktopShell.kt`, already outside the `NavHost`), Channel/RemotePlaylist screens (their own state is out of scope).

## Files
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`

## Steps
Context: read `ui/src/commonMain/kotlin/BrowseScreen.kt` (all of it), `ui/src/commonMain/kotlin/App.kt` (`NavHost`, `Shell.openChannel`, `select()`), `ui/src/commonMain/kotlin/Components.kt` (`Shell`, `ScrollToTopOnReselect`), `ui/src/commonMain/kotlin/Media.kt` (`MediaGrid(layout, state)`), and `desktop/src/jvmTest/kotlin/shots/UiShots.kt` (`shot`, `click`, `clickDesc`, the `search()` helper near the channel shots). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `BrowseScreen.kt`: add, above `BrowseScreen`,
   ```kotlin
   /** Browse's search, owned by App so it outlives the Browse destination: back from a channel, playlist or video shows the same query, results and scroll. */
   internal class SearchSession(val scope: CoroutineScope) {
       var query by mutableStateOf("")
       var results by mutableStateOf<List<SourcedItem>?>(null)
       var cursors by mutableStateOf<Map<String, String>>(emptyMap())
       var failed by mutableStateOf<Map<String, String>>(emptyMap())
       var loading by mutableStateOf(false)
       var error by mutableStateOf<String?>(null)
       var filter by mutableStateOf<String?>(null)
       var searched by mutableStateOf("")
       val grid = LazyGridState()
   }
   ```
   Change the signature to `fun BrowseScreen(library: Library, session: SearchSession)`. Replace the local `query`, `results`, `cursors`, `failed`, `loading`, `error`, `filter`, `searched` variables and `gridState` with the session's (simplest: `val s = session` and use `s.query`, ... throughout, or local delegating getters; keep behaviour identical otherwise). Keep `subscribeTo` local. `ScrollToTopOnReselect(Routes.BROWSE, session.grid)` and `MediaGrid(layout, session.grid)`.
   In `run(more)`: launch on `session.scope` instead of the screen's scope (the existing `try/catch/finally` stays, so `loading` still resets). On a new query (`!more`) also `session.scope.launch { session.grid.scrollToItem(0) }` so a new search starts at the top. Keep the `LaunchedEffect(shell.pendingSearch, ...)` logic, writing to the session.
   The subscribe dialog's notice still uses the screen's `rememberCoroutineScope()`.
2. `App.kt`: next to `val notices = ...`, add `val search = remember { SearchSession(scope) }` (the `scope` already there is App's `rememberCoroutineScope()`), and change `composable(Routes.BROWSE) { BrowseScreen(library) }` to `BrowseScreen(library, search)`. Nothing else in `App.kt` changes.
3. `UiShots.kt`: below the `search()` helper (it types "cats" and submits), add a helper and three shots; each fails the run when the search is gone after back:
   ```kotlin
   fun ComposeUiTest.expectText(t: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty() }
   shot("browse-back-from-channel") { search(); click("Shorts Only"); clickDesc("Back"); expectText("cats 1") }
   shot("browse-back-from-video") { e -> search(); click("cats 1"); e.ui.expanded = false; settle(); expectText("cats 1") }
   shot("browse-back-from-playlist") {
       click("Browse"); onAllNodes(hasSetTextAction()).onLast().performTextInput("Fake"); onAllNodes(hasSetTextAction()).onLast().performImeAction(); settle()
       click("Fake Channel"); click("Playlists"); click("Starters"); clickDesc("Back"); clickDesc("Back"); expectText("Fake 1")
   }
   ```
   Facts these rely on (fake-channel fixture, seeded by `UiShots`): search results are titled `"<query> 1".."<query> 4"` and belong to the unsubscribed creator "Shorts Only"; the channel chips above the results list the result creators plus subscriptions whose name contains the query, so "Fake" offers the subscribed "Fake Channel" chip; that channel's Playlists tab has a playlist "Starters". `e.ui.expanded = false` is what the player's back handler does. If `click("Fake Channel")` hits a node other than the chip, match the chip more precisely (e.g. `onAllNodes(hasText("Fake Channel") and hasClickAction())`), but keep the assertion.
4. Run `sh scripts/shots.sh 'browse*'` and look at `build/shots/phone/browse-back-from-channel.png` and `build/shots/desktop/browse-back-from-channel.png`: the results grid with "cats" results must be showing.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
sh scripts/shots.sh 'browse*'
test -f build/shots/phone/browse-back-from-channel.png
test -f build/shots/desktop/browse-back-from-video.png
test -f build/shots/tablet/browse-back-from-playlist.png
grep -q 'class SearchSession' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'BrowseScreen(library, search)' ui/src/commonMain/kotlin/App.kt
! grep -q 'rememberLazyGridState()' ui/src/commonMain/kotlin/BrowseScreen.kt
```

## Risks
- `UiShots.kt` is shared: in this batch only this plan (wave 001) and 003.1 (wave 003) edit it. Add the shots next to the existing channel shots and touch nothing else there.
- Do not edit `Components.kt` (`Shell` is rebuilt when the window size class changes, so it is the wrong owner for the session).
- `shots.sh` exits non-zero when any matching shot throws; `expectText` timing out is that signal. Do not wrap it in `runCatching`.
- A `LazyGridState` created outside composition is fine to share across recompositions of one destination; do not create a new one per composition.
