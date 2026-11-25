---
id: 001.4
title: Browse catalog keeps one load record per source and per shelf
wave: 001
depends_on: []
---

## Goal
`BrowseCatalog` (`core/src/commonMain/kotlin/library/BrowseCatalog.kt`) keeps the state of its loads in nine parallel collections (`:83-92`): `sections`, `sectionsStarted`, `sectionsQueued`, `inFlight` (per source) and `pagesQueued`, `shownPins`, `firsts`, `wanted`, `shelfFlows`, `feedsOpen` (per source and section, keyed by `Pair<String, String>`). The invariants between them (a source's sections are asked once; a queued page has a pending `FeedState`; the queue order decides which load runs first) are spread over `startSections`, `loadFirst`, `pump` (`:166-179`), `launchLoad`, `fetchFirst`, `publish` and `update`.

Replace them with one state record per source and one per shelf key, so each invariant is written once, beside the record it is about. Internal seam only: the public interface (`state`, `show`, `shelf`, `section`, `togglePin`, `movePin`, `SectionFeed`, `CatalogState`, `FeedState`, `Library.browseCatalog`) and the observable behaviour stay; `BrowseCatalogTest` passes unchanged.

## Scope
In scope: the private state and functions of `BrowseCatalog` and its inner `OpenFeed`; two new tests in `BrowseCatalogTest.kt`.

No behaviour change. In particular the load order must stay exactly as today:
- at most `CATALOG_LOADS` (4) loads at once, at most `CATALOG_LOADS_PER_SOURCE` (2) of one source;
- a source's list of sections goes first (the first source in shown order with its sections queued);
- then a queued first page that is urgent (a shelf or feed asked for it, or it is a shown pin), taken by source in shown order and, inside one source, in the order the pages were queued;
- then any queued first page, same order;
- a page queued again (a retry) goes to the end of its source's queue, as removing and re-adding to a `LinkedHashSet` does today;
- `loading` in `CatalogState` is true while a shown source has its sections queued, a queued page, or a load in flight.

Not in scope (siblings own these files in wave 001; do not edit them): everything outside `BrowseCatalog.kt` and `BrowseCatalogTest.kt`. In particular `SourceCache.kt`, `Library.kt`, the UI's Browse screen, `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/library/BrowseCatalog.kt`
- `core/src/commonTest/kotlin/library/BrowseCatalogTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step; end each commit message with a `Refs #196` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Keep the three existing `// why:` comments (`:157`, `:165`, `:245`) next to the code they explain.

2. Add the two tests first, against today's code, and see them pass (they pin behaviour the refactor must keep):
   - `loadingEndsOnceEverySourceAndFirstPageHasAnswered`: two sources whose sections and first pages answer at once (use the fixture helpers of the file); after `show(...)` and `advanceUntilIdle()`, `state.value!!.loading` is false; with a source whose `loadSections` suspends forever (as `aSourceThatNeverAnswersDoesNotHoldBackTheOthers` sets up), `loading` is true while it is shown and false after `show(...)` is called again without it.
   - `aRetriedPageGoesAfterThePagesAlreadyQueuedOfItsSource`: one source with more untyped sections than `CATALOG_LOADS_PER_SOURCE`, whose first page for section `a` fails once; record the order of `loadPage` calls; open `section(source, "a")` and call `loadMore()` after the failure (the retry path of `OpenFeed.more`, `:301`): the retried `a` is asked after the sections that were already queued for that source, unless it is urgent and they are not. Write the assertion to match what today's code does (run it, read the recorded order, then assert that order); the point is that the refactor keeps it.
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*BrowseCatalogTest*'`; commit.

3. Replace the nine collections with:
   ```kotlin
   /** A section of a source: what a shelf, a feed and a first page are keyed by. */
   private data class ShelfKey(val sourceKey: String, val sectionId: String)

   /** One source's loads. Its sections are asked once: [sectionsAsked] turns true when they are queued and never back. */
   private class SourceLoads {
       var sections: Result<List<FeedSection>>? = null
       var sectionsAsked = false
       var sectionsQueued = false
       /** Loads of this source running now; never above [CATALOG_LOADS_PER_SOURCE]. */
       var inFlight = 0
   }

   /** One section's first page and who waits for it. A queued page has a pending [first] (loading, no error). */
   private class ShelfLoads {
       var first: FeedState? = null
       /** Place in the page queue: smaller runs first within its source; null when not queued. */
       var queuedAt: Long? = null
       /** When a shelf or a feed first asked for it; null when nobody did. Wanted pages load in this order. */
       var wantedAt: Long? = null
       /** A pin shown in the catalog now. */
       var pinned = false
       var shelfFlow: MutableStateFlow<FeedState>? = null
       var feed: OpenFeed? = null
       val urgent: Boolean get() = wantedAt != null || pinned
   }

   private val sources = HashMap<String, SourceLoads>()
   private val shelves = HashMap<ShelfKey, ShelfLoads>()
   private var ticket = 0L
   ```
   with `private fun source(key: String) = sources.getOrPut(key) { SourceLoads() }` and `private fun shelf(key: ShelfKey) = shelves.getOrPut(key) { ShelfLoads() }` (name the second one so it does not clash with the public `shelf(pin)`, for example `loads(key)`). Map each old use:
   - `sections[s]` -> `source(s).sections`; `startSections` -> `if (!sectionsAsked) { sectionsAsked = true; sectionsQueued = true }`.
   - `inFlight[s]` -> `source(s).inFlight`, summed over `sources.values` for the global limit.
   - `firsts[key]` -> `loads(key).first`.
   - `pagesQueued += key` -> `queuedAt = ticket++`; `pagesQueued -= key` -> `queuedAt = null`.
   - `wanted.add(key)` -> `if (wantedAt == null) wantedAt = ticket++` (returns whether it was new, as `add` did, for `shelf(pin)`'s `if (...) update()`); `wanted.forEach(::loadFirst)` -> the shelves with `wantedAt != null`, sorted by `wantedAt`.
   - `shownPins = ...` -> clear `pinned` on every record, then set it on each shown pin's record.
   - `shelfFlows[key]` -> `loads(key).shelfFlow`; `feedsOpen[key]` -> `loads(key).feed`; `publishAll` iterates `shelves.values`.
   - `pump()`: same three-step choice as today, over the records: the first shown source (in `shown` order, with `inFlight < CATALOG_LOADS_PER_SOURCE`) whose `sectionsQueued`; else, over those sources in shown order, that source's queued shelf with the smallest `queuedAt` among the urgent ones; else the same without the urgent filter. Keep the `// why:` at `:165`. Write the invariant of the queue once, as the KDoc of `pump`.
   - `update()`'s `loading` -> any shown source with `sectionsQueued`, `inFlight > 0`, or a queued shelf of its.
   `OpenFeed` keeps its fields (`raw`, `paged`, its flow, its puller) and reads `loads(key).first` instead of `firsts[key]`.
   Run the test command; fix until `BrowseCatalogTest` passes with no test changed; commit.

4. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*BrowseCatalogTest*' --tests '*BrowseTest*' --tests '*BrowseTypesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
! grep -nE 'sectionsStarted|sectionsQueued = LinkedHashSet|pagesQueued|shownPins|firsts|shelfFlows|feedsOpen|HashMap<Pair<String, String>' core/src/commonMain/kotlin/library/BrowseCatalog.kt
grep -q 'private class SourceLoads' core/src/commonMain/kotlin/library/BrowseCatalog.kt
grep -q 'private class ShelfLoads' core/src/commonMain/kotlin/library/BrowseCatalog.kt
```

## Risks
- Queue order is behaviour (the tests `pinnedPagesGoBeforeThePagesThatOnlyTellATypeAndInSourceOrder`, `firstPagesLoadAFewAtATimeAndNoSourceTakesEverySlot`, `sourcesListAndLoadInTheUsersSourceOrder` check it). `HashMap` iteration order must never decide a load: always sort by `queuedAt` / `wantedAt` or walk `shown`.
- `update()` runs after every load ends and calls `pump()`; a record created on read (`getOrPut`) for a key nobody wants must not be queued by that read. Only `loadFirst` queues.
- Not thread-safe by design (one dispatcher, the UI's), as before; no locks are added.
- No public API changes, so the Android compile is not needed; the UI compile checks nothing else broke.
