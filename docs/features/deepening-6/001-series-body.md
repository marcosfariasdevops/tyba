---
id: 001.3
title: The series page's sections and pages live in a core holder; the screens only collect it
wave: 001
depends_on: []
---

## Goal
`rememberSeriesBody` (`ui/src/commonMain/kotlin/SeriesScreen.kt:395-460`) is a state machine inside a Composable: a `mutableStateMapOf` of pages per section (`:411`), an `inFlight` set (`:412`), a `generation == reload` dedupe (`:427`), cache-then-fetch with error-keeps-the-previous-walk (`:425-444`), two `LaunchedEffect`s calling `fetch()` (`:446-456`), a comic branch with a hand-managed `shelfScope` + `SupervisorJob` + `DisposableEffect` (`:415-422`), and the progress subscription over the loaded ids (`:457-458`). `SeriesBody.more` (`:382-392`) holds the paging rule. Its callers are `SeriesScreen.kt:176` and `MediaLinkScreen.kt:171`. None of it is testable without Compose.

Deepen it into one core **series sections holder** (`core/src/commonMain/kotlin/library/SeriesSections.kt`), made from the Library like `Library.channelTabs(...)` (`ChannelTabs.kt:183`) and StateFlow-based like `ComicShelf`. It owns the sections, the open section, the pages per section with their generation and error, "load the open and the first section", reload, paging, the progress of the loaded entries, and for a comic the hand-off to the `ComicShelf` with that shelf's scope lifetime. `rememberSeriesBody` keeps its signature and becomes a thin wrapper: it remembers the holder, tells it the series, saves the picks, and builds the `SeriesBody` the page and `ComicVolumes.kt` read today.

## Scope
In scope:
- New `SeriesSections.kt`: `SectionPage` (moved from `SeriesScreen.kt:144-153`, made public), `SeriesSectionsState`, `SeriesSections`, `Library.seriesSections(...)`.
- `SeriesScreen.kt`: `rememberSeriesBody` and `SeriesBody` read the holder; `SectionPage` is deleted from this file; `seriesBody(...)` (the grid items, `:462-516`) is unchanged except for where it reads the page.
- New `core/src/commonTest/kotlin/library/SeriesSectionsTest.kt`.

Behaviour to preserve (read from the current code; every item stays true):
1. The open section is the one the user picked (saved across recreation with `rememberSaveable`), else the first; a picked id the series no longer has falls back to the first.
2. A non-comic series loads the open section and, for Play with nothing to continue, also the first section (`// why:` at `:452`).
3. Fetching a section: when it has no page yet, the cached first page (`cachedSectionEntries`) shows at once as a page with generation -1; then `SectionWalk(...).load()` replaces it with the current generation. A failure keeps the page's walk (the cached one, or what was there, else an empty walk) with the error text (`errorText()`) and the current generation. `CancellationException` is rethrown. Keep the `// why:` at `:425`.
4. One fetch per section and generation: a section whose page has the current generation is not fetched again, and a section already being fetched is not fetched a second time.
5. A reload (the screen's `reload` counter changing after the first composition) fetches the open section again under a new generation; the screen's `onSettled` runs once that answered (and also after the very first fetch, as now). For a comic, a reload calls `ComicShelf.reload()` instead, then `onSettled`.
6. Paging (`more(sectionId)`): appends the next page (`walk.more()`) keeping the page's generation; a failure keeps the loaded items, sets the error and drops the cursor (the walk is rebuilt without it, so the footer stops pulling), as `:390` does.
7. `progress` is the history of every loaded entry of every section (`seriesProgress(source, ids)`), re-subscribed when the set of ids changes; empty for a comic.
8. A comic (`series.type.opensIn == OpensIn.READER` once the series is known) never fetches sections; once its series is known it gets a `ComicShelf` (`library.comicShelf(scope, source, series, savedVolume, selectable)`) living in its own child scope; a different `Series` value (or `comic` flipping) makes a new shelf and cancels the old one's scope; leaving the page cancels it (`// why:` at `:416` stays, moved). The shelf's `chosen` volume is saved across recreation and passed to the next shelf.
9. `SeriesBody.first`: a comic's `shelfState.first`, else the first openable entry of the first section's page.
10. `Terms` (a UI type) and the page's `comic` flag are still computed in the UI on every composition from the series or the fallback type (`tracked?.type` arrives after the first composition, so the holder must not freeze it).

Behaviour changes (list them in the commit body):
1. A reload while the open section is still being fetched waits for that fetch instead of cancelling and restarting it (the old `LaunchedEffect` restart cancelled it), and `onSettled` runs when it answers. The tests below pin "no second fetch".
2. Picking another section while one is being fetched lets that fetch finish in the background (before, the effect restart cancelled it and the section kept only its cached copy until visited again).
3. The unused `SeriesBody.load` field goes (no caller; check with grep before deleting).

Not in scope (siblings own these in wave 001, or wave 002 reworks them; do not edit them): `ComicShelf.kt`, `SectionWalk.kt`, `Series.kt` (only call them); `ComicVolumes.kt` (keep every `SeriesBody` member it reads: `info`, `comic`, `terms`, `source`, `shelf`, `shelfState`, `selectable`); `MediaLinkScreen.kt` (keep `rememberSeriesBody`'s parameters and defaults exactly so it compiles untouched); the `queue` launcher and the other `scope.launch { try/catch }` blocks of `SeriesScreen.kt` (002.2 converts them in wave 002; keep their lines as they are); `DownloadChaptersSheet`; `GLOSSARY.md`; `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/library/SeriesSections.kt`
- `core/src/commonTest/kotlin/library/SeriesSectionsTest.kt`
- `ui/src/commonMain/kotlin/SeriesScreen.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #202` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read `SeriesScreen.kt:140-176,354-516`, `ComicVolumes.kt` (what it reads from `SeriesBody`), `MediaLinkScreen.kt:160-172`, `core/.../library/ChannelTabs.kt:40-190`, `ComicShelf.kt:100-180,300-320`, `SectionWalk.kt` and `GLOSSARY.md` (Section walk, Comic shelf).

2. `SeriesSections.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`), the interface:
   ```kotlin
   /** What a series page knows of one section's entries: the pages loaded so far, in order, and when they were fetched. */
   public class SectionPage(
       public val walk: SectionWalk,
       /** The reload generation this was fetched at; -1 for a copy from the cache. */
       public val generation: Int = -1,
       public val error: String? = null,
   ) {
       public val items: List<PlayItem> = walk.items.map { it.toPlayItem(walk.source) }
       public val next: String? get() = walk.cursor
   }

   public data class SeriesSectionsState(
       val series: Series? = null,
       val comic: Boolean = false,
       val sections: List<Section> = emptyList(),
       /** The open section: the picked one, else the first. */
       val section: Section? = null,
       /** The section the user picked, to keep across a recreation of the page. */
       val chosenSection: String? = null,
       /** The comic shelf's chosen volume, to keep across a recreation of the page. */
       val chosenVolume: String? = null,
       val pages: Map<String, SectionPage> = emptyMap(),
       /** History of every loaded entry, by item id; empty for a comic. */
       val progress: Map<String, HistoryEntry> = emptyMap(),
       /** A comic's shelf (ADR 0088) once its series is known; null for any other series. */
       val shelf: ComicShelf? = null,
   )

   /** A series page's sections, pages and comic shelf. Not thread-safe: call from one dispatcher (the UI's). */
   public class SeriesSections internal constructor(/* see below */) {
       public val state: StateFlow<SeriesSectionsState>
       /** The series is known (or was fetched again): loads what the page shows, or hands a comic to its shelf. */
       public fun show(series: Series?)
       public fun select(sectionId: String)
       /** Loads section [sectionId]'s next page; a failure keeps what was loaded, shows the error and stops paging. */
       public fun more(sectionId: String)
       /** Fetches the open section again (a comic: its shelf); returns once that answered. */
       public suspend fun reload()
       /** Ends the shelf and every fetch. */
       public fun close()
   }

   /** The sections holder of series [seriesId] on [source]; it does nothing until [SeriesSections.show] gives it the series. */
   public fun Library.seriesSections(
       scope: CoroutineScope, source: String, seriesId: String,
       chosenSection: String? = null, chosenVolume: String? = null, selectable: Boolean = false,
   ): SeriesSections
   ```
   The internal constructor takes the seam the tests fake, as `ChannelTabs` does:
   `scope: CoroutineScope, library: Library, source: String, chosenSection: String?, chosenVolume: String?,`
   `cached: suspend (EntryRef) -> SectionWalk?` (production: `library.cachedSectionEntries(source, ref.seriesId, ref.sectionId!!)?.let { SectionWalk(library, source, ref, it.items, it.nextCursor) }`),
   `load: suspend (SectionWalk) -> SectionWalk = { it.load() }`, `next: suspend (SectionWalk) -> SectionWalk = { it.more() }`,
   `progressOf: (List<String>) -> Flow<Map<String, HistoryEntry>>` (production `{ library.seriesProgress(source, it) }`),
   `shelfOf: (CoroutineScope, Series, String?) -> ComicShelf` (production `{ s, series, volume -> library.comicShelf(s, source, series, volume, selectable) }`).
   Rules (each written once, in this file):
   - Own job: `SupervisorJob(scope.coroutineContext[Job])`; every fetch, paging and the progress collector run in it; `close()` cancels it (and so the shelf's child scope).
   - `show(series)`: `null` -> nothing (the state keeps what it had). Else `comic = series.type.opensIn == OpensIn.READER`. Comic: when (no shelf yet, or `series != shelfSeries`, or comic flipped), cancel the old shelf scope, make `CoroutineScope(ownContext + SupervisorJob(ownJob))`, `shelfOf(it, series, chosenVolume)`, and collect its `state.chosen` into `chosenVolume`. Non-comic: drop any shelf; fetch the open section and the first section.
   - Open section: `sections.firstOrNull { it.id == chosenSection } ?: sections.firstOrNull()`. `select(id)` sets `chosenSection` and fetches it.
   - `fetch(section)`: `if (pages[id]?.generation == generation) return`; one in-flight `Deferred` per section id: when one exists, `await` it and return; else start it in the own job: cached copy when there is no page, then `load(empty)`, failure keeps `pages[id]?.walk ?: empty` with the error (item 3). `empty = SectionWalk(library, source, EntryRef(series.id, series.title, section.id, section.number))`. Remove the section's `Deferred` when it ends, also on failure or cancellation.
   - `reload()`: `generation++`; comic: `shelf?.reload()`; else fetch the open section and await it.
   - `more(id)`: one paging job per section at a time; rule of item 6 (`SectionWalk(library, source, cur.walk.ref, cur.walk.items)` on failure).
   - Progress: a `MutableStateFlow<List<String>>` of the distinct loaded item ids (all sections, in order), `flatMapLatest { progressOf(it) }` collected into `state.progress`; empty for a comic.
   - Publish every change through one private `publish()` that rebuilds `SeriesSectionsState`, as `ChannelTabs` and `ComicShelf` do.
   Commit.

3. `SeriesSectionsTest.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`). Use the internal constructor with fakes; `testLibrary()` only to build `SectionWalk` values (`SectionWalk(l, SRC, ref, items, cursor)`; never call their network methods). Items: `Item("c1", ContentType.VIDEO, "C1", "u")`. Gate fakes with `CompletableDeferred` and count calls. Run with `runBlocking` and a `CoroutineScope(Dispatchers.Default + SupervisorJob())` cancelled at the end; wait with `withTimeout(5_000) { holder.state.first { ... } }`. Series: `Series("sr", "Show", "u", sections = listOf(Section("s1", "S1", 1), Section("s2", "S2", 2)))` (check `Series`/`Section` constructors in `extension-api/src/commonMain/kotlin/Api.kt`). Cases:
   - `theCachedPageShowsThenTheFetchReplacesIt`: `cached` gives `c0`; `load` waits on a gate: the page of `s1` holds `c0` with generation -1; open the gate with `c1,c2`: items `c1,c2`, generation 0.
   - `theOpenAndTheFirstSectionLoad`: `chosenSection = "s2"`: `load` is called for `s2` and `s1` once each; `state.section?.id == "s2"`.
   - `aPickedSectionTheSeriesLacksFallsBackToTheFirst`: `chosenSection = "gone"`: `section?.id == "s1"`.
   - `showingTheSameSeriesAgainFetchesNothing`: `show(series)` twice, `select("s1")`: one `load` for `s1`.
   - `aReloadMidFlightDoesNotFetchTwice`: `load` gated; `show(series)`; start `reload()` in a `launch`; `load` call count for the open section stays 1; open the gate: `reload()` returns; a second `reload()` calls `load` again (count 2) with generation 2 on the page.
   - `anErrorKeepsThePreviousItems`: first load `c1,c2`; `reload()` with `load` throwing `IllegalStateException("boom")`: items `c1,c2`, `error == "boom"`, generation 1.
   - `anErrorWithNothingLoadedKeepsTheCachedCopy`: `cached` gives `c0`, `load` throws: items `c0`, error set.
   - `moreAppendsAndAFailureStopsPaging`: page with cursor `"p2"`; `next` returns the walk with `c3` appended: items end with `c3`; then a page with a cursor and `next` throwing: items kept, error set, `next == null` on the page.
   - `progressFollowsTheLoadedIds`: `progressOf` records each id list it is asked for: after both sections load, the last list holds every loaded id once.
   - `aComicHandsOverToItsShelfAndClosingCancelsIt`: series with `type = ContentType.COMIC`: `load` is never called; `shelfOf` is called once with a scope that is active; `close()` -> that scope is not active. For the returned shelf use `l.comicShelf(scope, SRC, series)` on the `testLibrary()` (no extension is needed for the test to pass; its walk fails quietly into `ShelfWalk.FAILED`).
   - `aChangedSeriesMakesANewShelf`: comic; `show(series)`, `show(series)` (equal) -> `shelfOf` once; `show(series.copy(title = "Other"))` -> twice, and the first scope is cancelled.
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*SeriesSectionsTest*'`; commit.

4. `SeriesScreen.kt`:
   - Delete the `SectionPage` class (now in core; import it).
   - `rememberSeriesBody` keeps its signature. Body:
     ```kotlin
     var savedSection by rememberSaveable(source, seriesId) { mutableStateOf<String?>(null) }
     var savedVolume by rememberSaveable(source, seriesId) { mutableStateOf<String?>(null) }
     val scope = rememberCoroutineScope()
     val holder = remember(source, seriesId) { library.seriesSections(scope, source, seriesId, savedSection, savedVolume, selectable) }
     DisposableEffect(holder) { onDispose { holder.close() } }
     val st by holder.state.collectAsState()
     val series = info?.series
     LaunchedEffect(holder, series) { holder.show(series) }
     LaunchedEffect(st.chosenSection) { st.chosenSection?.let { savedSection = it } }
     LaunchedEffect(st.chosenVolume) { st.chosenVolume?.let { savedVolume = it } }
     val settled by rememberUpdatedState(onSettled)
     val firstReload = remember(source, seriesId) { reload }
     LaunchedEffect(reload) { try { if (reload != firstReload) holder.reload() } finally { settled() } }
     val shelfState = st.shelf?.state?.collectAsState()?.value
     ```
     then build `SeriesBody` from `st` (sections, section, pages, progress, shelf) plus `info`, `terms` and `comic` (both computed here as today, from `series ?: fallbackType`; for a comic whose series is not known yet `shelf` is null as today), `select = holder::select`, `more = holder::more`, `selectable`. For the very first fetch `onSettled` also runs (the `LaunchedEffect(reload)` runs once at first composition), as today.
   - `SeriesBody`: replace `private val library`, `pages: MutableMap`, `load` and the `suspend fun more` with `pages: Map<String, SectionPage>` and `val more: (String) -> Unit`; keep every other member and its meaning (`page`, `first`, `select`, `info`, `comic`, `terms`, `source`, `shelf`, `shelfState`, `selectable`, `sections`, `section`, `progress`). The footer's `LaunchedEffect(more) { b.more(section.id) }` (`:511`) keeps working with the non-suspending `more`.
   - Remove the imports nothing uses any more (`mutableStateMapOf`, `SupervisorJob`, `Job`, `cancel`, `CoroutineScope` if unused, `cachedSectionEntries`, `comicShelf`, `seriesProgress` if unused).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm`, then the UI tests of the acceptance; commit.

5. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*SeriesSectionsTest*' --tests '*ComicShelfTest*' --tests '*SectionWalkTest*' --tests '*.SeriesTest' --tests '*ChannelTabsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*ComicOwnVolumesTest*' --tests '*ComicVolumesTest*' --tests '*MediaLinkUiTest*' --tests '*SeriesLanguagesTest*' --tests '*TagChipsTest*' --tests '*HeaderPanesTest*' --tests '*PushedRoutesTest*' --tests '*LanguageFlagTest*' --tests '*NavigatorTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -nE 'mutableStateMapOf<String, SectionPage>|inFlight|SupervisorJob|class SectionPage' ui/src/commonMain/kotlin/SeriesScreen.kt
grep -q 'fun Library.seriesSections(' core/src/commonMain/kotlin/library/SeriesSections.kt
```

## Risks
- `LaunchedEffect(holder, series)` runs `show` on every new `Series` value; `Series` is a data class, so an equal series after a reload keeps the shelf (item 8) and fetches nothing new (item 4).
- The holder's jobs live in the page's `rememberCoroutineScope`, never in `Library.scope`; `close()` in `onDispose` and the scope's own end both stop them.
- `MediaLinkScreen` composes `rememberSeriesBody` inside `key(memberKey)`; the holder is remembered per `(source, seriesId)`, so switching tabs makes a new one and disposes the old, as the old state did.
- 002.2 (action-runner) edits `SeriesScreen.kt` and `MediaLinkScreen.kt` in wave 002; keep this diff to `SectionPage`, `SeriesBody` and `rememberSeriesBody`.
