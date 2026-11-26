---
id: 001.1
title: One navigation module decides what plays next or previous and whether the buttons are on
wave: 001
depends_on: []
---

## Goal
What plays next or previous is decided in `core/src/commonMain/kotlin/player/Controller.kt` from four sources consulted in a hand-written priority order: the part index (`nextPart`, `:206`, and `previous()`, `:575`), the persisted queue (`library.advanceQueue()`/`retreatQueue()`, `:566`/`:577`), the section walk of the playing entry (`walkOf`, `loadEntries`, `loadMoreEntries`, `nextEntryItem`, `previousEntryItem`, `:216-282`) and the `played` back-stack (`:163`, pushed in `start()` at `:326-329`, popped in `previous()` at `:584`), plus the 5 s restart rule (`previous()`, `:574`). `updateNavigation()` (`:208-214`) re-derives `hasPrevious`/`hasNext` for the notification buttons with expressions that differ from what `next()` (`:562-570`) and `previous()` (`:572-587`) do, so the buttons drift from the behaviour. Fixes `cc372115`, `32123f2f` and `585894d5` were all in this logic.

Deepen it into one **navigation module** (`core/src/commonMain/kotlin/player/Navigation.kt`) that owns the back-stack, the last queue it saw, and the priority order, and answers both "where does next/previous go" and "can it go next/previous" from the same predicates. The queue and the section walk sit behind a seam (`NavigationSource`) with two adapters: the Library (production) and an in-memory list (tests). The controller only performs the steps (load a part, start an item, seek to 0) and pushes the buttons to the engine.

## Scope
In scope:
- New `Navigation.kt`: `NavigationSource` (seam), `LibraryNavigation` (production adapter), `EntriesPage`, `Navigation` (back-stack, queue snapshot, the decisions), the constants `PLAYED_CAP` and `RESTART_MILLIS` (moved from `Controller.kt:142,144`).
- `Controller.kt`: `played`, `queueHasNext`, `queueHasPrevious`, `nextPart`, `walkOf`, `nextEntryItem`, `previousEntryItem` go; `updateNavigation`, `next`, `previous`, `start` (the push), `loadEntries`, `loadMoreEntries` and the queue collector in `init` call the module.
- New `core/src/commonTest/kotlin/player/NavigationTest.kt` (no FakeEngine, no coroutines beyond `runBlocking`).
- `ControllerTest.kt`: one new test for the button change (below); every existing test keeps passing unchanged.

Behaviour to preserve (read from the current code; every item stays true):
1. `next()`: when the playing item has parts and is not on the last one, part `partIndex + 1` loads (reusing the detail) and nothing else is asked. This runs outside `launchLoad`'s queue/entry decision.
2. Otherwise, inside one `launchLoad` (so a later `open` cancels a slow decision, test `laterOpenWinsOverSlowNext`): `advanceQueue()` is tried first, always (even when the cached queue says there is nothing, because the cached list can lag the database by one emission; test `theQueueWinsOverTheNextEntry` enqueues and ends at once); only when it returns null is the next entry of the section walk asked. A target is started with `push = true` unless `handedOver` sends it to the `UnplayableSink` (a comic); then nothing else happens (test `theQueueStopsBeforeAComicAndHandsItToTheSink`).
3. A failing source in the entry walk logs `(tyba.player) next entry failed: …` / `previous entry failed: …` and counts as "no entry" (test `aFailingSourceDoesNotBreakPrevious`).
4. `previous()`: nothing when nothing plays. When the engine position is over 5 000 ms, seek to 0 and stop. Else, when `partIndex > 0`, part `partIndex - 1` loads. Else, inside one `launchLoad`: `retreatQueue(np.item)` first (it also clears the pointer when the playing item is the first row; keep calling it whenever this branch runs); only if it returned null is the previous entry asked (`// why:` at `:578` stays). Then: a queued or entry target starts with `push = false` unless handed over; else the back-stack's last item starts with `push = false` (and is removed from the stack); else seek to 0.
5. `start(item, push = true)` pushes the item that was playing onto the back-stack; the stack keeps the last 50 (`PLAYED_CAP`), dropping the oldest.
6. The `Ended` branch of `onEvent` calls `next()` (unchanged; it goes through the module).
7. `loadEntries`: only when the entry ref has a section id; `SectionWalk(library, source, ref).load(itemId, cached = true)`; on failure logs `(tyba.player) section <series>/<section> failed: …` and leaves `entries` empty; on success updates `entries`, `lastEntry = walk.isLast(itemId)`, `entriesCursor = walk.cursor` only if the same item still plays. `loadMoreEntries`: nothing without an entry ref or a cursor, or while a page loads (`moreEntries` job); appends via `walk.more()`, logs `… page failed: …` on failure, updates only if the item and the cursor are unchanged. Every one of these ends with `updateNavigation()`.
8. The buttons are recomputed on every queue emission, at `start()` (twice: before and after the load), after entries load and after more entries load.

Behaviour changes (intended: the behaviour of `next()`/`previous()` wins and the buttons follow it; list them in the commit body):
1. Next button from the section walk: on only when the playing entry is in the loaded entries and is not the last (`entryIndex != null && !lastEntry`). Before: on as soon as the entry ref had a section id, also while the entries were loading or after they failed to load, when `next()` could not move.
2. Previous button from the section walk: on only when the playing entry is loaded and either is not the first loaded entry or its section number is not 1 (`entryIndex != null && (entryIndex > 0 || entryRef.section != 1)`). Before: the second part did not need the entries loaded.
3. Previous button from the queue: on only when the queue's pointer row is the playing item and is not the first row (what `retreatQueue` needs to move). Before: `pointerIndex() > 0` alone, also while another item played.
4. While nothing plays, the previous button is off (`previous()` does nothing then). Before: on when the back-stack or the queue had something. The next button with nothing playing stays "the queue has something up next" (`next()` plays it).
Unchanged on purpose: the 5 s restart is not a reason to turn the previous button on (as today); the next button does not reflect an `advanceQueue()` race (as today).

Not in scope (siblings own these in wave 001; do not edit them): `PlaybackSession.kt`, `onState`, `saveProgress`, `saveSession`, `record` (002.1 reworks them in wave 002, keep their lines as they are); `Queue.kt`, `SectionWalk.kt` (only call them); `Engine.kt`, `FakeEngine`, the Android and desktop engines; `GLOSSARY.md`; `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/player/Navigation.kt`
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/NavigationTest.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #202` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine). Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read `Controller.kt` `:142-340` and `:559-648`, `library/Queue.kt` `:110-148` and `library/SectionWalk.kt` first.

2. `Navigation.kt` (package `io.gitlab.marcosfariasdev.tyba.core.player`), all `internal`:
   ```kotlin
   /** One page of the playing entry's section as the player keeps it. */
   internal data class EntriesPage(val items: List<Item>, val cursor: String?, val last: Boolean)

   /** What the player moves through besides the playing item's parts: the persisted queue and the playing entry's section walk. */
   internal interface NavigationSource {
       val queue: Flow<List<QueueEntry>>
       suspend fun advanceQueue(): PlayItem?
       suspend fun retreatQueue(playing: PlayItem): PlayItem?
       /** The entry after / before the playing one ([SectionWalk.next]/[SectionWalk.previous]); null at the end, when it is not loaded, or when the source fails (logged). */
       suspend fun nextEntry(np: NowPlaying): PlayItem?
       suspend fun previousEntry(np: NowPlaying): PlayItem?
       /** The section of [item]'s entry [ref], from the cache when it holds it; null when it failed (logged). */
       suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage?
       /** [np]'s entries with the next page appended; null when it failed (logged). */
       suspend fun moreEntries(np: NowPlaying, ref: EntryRef): EntriesPage?
   }

   /** [NavigationSource] over the Library: its queue table and [SectionWalk]. */
   internal class LibraryNavigation(private val library: Library) : NavigationSource

   /** Where next and previous go, and whether they can (ADR 0066 for entries). One rule answers both, so the buttons never promise what the player will not do. */
   internal class Navigation(val source: NavigationSource) {
       fun queueChanged(queue: List<QueueEntry>)
       /** [item] was playing when another one started with push: it goes on the back-stack ([PLAYED_CAP] newest kept). */
       fun left(item: PlayItem)
       /** previous() restarts the playing item instead of moving. */
       fun restarts(positionMillis: Long): Boolean
       fun nextPart(np: NowPlaying?): Int?
       fun previousPart(np: NowPlaying?): Int?
       /** The queue's next item, else the next entry when one may follow. */
       suspend fun nextItem(np: NowPlaying?): PlayItem?
       /** The queue's previous item, else the previous entry, else the back-stack's last (removed); null: restart. */
       suspend fun previousItem(np: NowPlaying): PlayItem?
       /** (hasPrevious, hasNext) for [PlayerEngine.setQueueNavigation]. */
       fun buttons(np: NowPlaying?): Pair<Boolean, Boolean>
   }
   ```
   `LibraryNavigation` moves `walkOf`, the bodies of `nextEntryItem`/`previousEntryItem` (with their try/catch and log lines, keeping `toPlayItem(np.item.source, np.item.sourceId)`), the walk calls of `loadEntries` (`SectionWalk(library, item.source, ref).load(item.itemId, cached = true)`, returning `EntriesPage(walk.items, walk.cursor, walk.isLast(item.itemId))`, null and the same log line when `load` fails, `CancellationException` rethrown; keep `isLast` outside the try as today, so its failure still propagates to `start()`'s catch) and of `loadMoreEntries` (`walkOf(np, ref).more()`, `last = walk.isLast(np.item.itemId)`). Its `queue` is `library.queue()`; `advanceQueue`/`retreatQueue` call the Library functions of the same name.

   The rules, each written once as a private predicate used by both the decision and `buttons`:
   - `nextPart(np)` = `np?.partIndex?.plus(1)?.takeIf { it < np.parts.size }` (today's `nextPart`). `previousPart(np)` = `np?.partIndex?.takeIf { it > 0 }?.minus(1)`.
   - entry may follow: `np.entryRef != null && np.entryIndex != null && !np.lastEntry`. Entry may precede: `np.entryRef != null && np.entryIndex != null && (np.entryIndex!! > 0 || np.entryRef.section != 1)`.
   - queue has next: `queue.upNext().isNotEmpty()`. Queue can go back for `item`: `queue.pointerIndex() > 0 && queue[pointerIndex()]` matches `item` by `source` and `itemId`.
   - `nextItem(np)`: `source.advanceQueue() ?: if (np != null && entryMayFollow(np)) source.nextEntry(np) else null`. Add a `// why:` on the unconditional `advanceQueue()`: the cached queue can lag the table by one emission, so the table decides.
   - `previousItem(np)`: `source.retreatQueue(np.item) ?: (if (entryMayPrecede(np)) source.previousEntry(np) else null) ?: played.removeLastOrNull()`. Keep the `// why:` of `Controller.kt:578` here.
   - `buttons(np)`: `np == null` -> `false to queueHasNext`. Else hasPrevious = `played.isNotEmpty() || queueCanGoBack(np.item) || previousPart(np) != null || entryMayPrecede(np)`; hasNext = `queueHasNext || nextPart(np) != null || entryMayFollow(np)`.
   - `restarts(p)` = `p > RESTART_MILLIS`. `left(item)`: `addLast`, then `removeFirst` while over `PLAYED_CAP`.
   `Navigation` is not thread-safe; KDoc it as "called from the controller's scope only" (the controller runs everything on its `scope`). Commit.

3. `Controller.kt`: add a constructor parameter `navigationSource: NavigationSource = LibraryNavigation(library)` (internal type: make the parameter `internal`-typed by adding a secondary internal constructor, or keep the public constructor as it is and add `internal constructor(library, engine, scope, systemLanguage, subtitleDir, navigationSource)` as the primary one; the public constructor's parameters and defaults must not change: `ui`, `androidApp` and `desktopApp` construct it). Hold `private val navigation = Navigation(navigationSource)`. Then:
   - `init`: `scope.launch { navigation.source.queue.collect { navigation.queueChanged(it); updateNavigation() } }` replaces the `queueHasNext`/`queueHasPrevious` collector.
   - `updateNavigation()`: `val (p, n) = navigation.buttons(_nowPlaying.value); engine.setQueueNavigation(p, n)`.
   - `start()`: `if (push && current != null) navigation.left(current.item)`.
   - `loadEntries(item, ref)`: `if (ref.sectionId == null) return`; `val page = navigation.source.entries(item, ref) ?: return`; the `_nowPlaying.update` with `page.items`, `page.last`, `page.cursor` as today; `updateNavigation()`.
   - `loadMoreEntries()`: same guards and job; `navigation.source.moreEntries(np, ref) ?: return@launch`; same update condition.
   - `next()`:
     ```kotlin
     navigation.nextPart(_nowPlaying.value)?.let { return partJob(it).join() }
     launchLoad {
         val target = navigation.nextItem(_nowPlaying.value)
         // why: a comic opens in the reader, which the UI owns; the player stops before it
         target?.let { if (!handedOver(it)) start(it, push = true) }
     }.join()
     ```
   - `previous()`:
     ```kotlin
     val np = _nowPlaying.value ?: return
     if (navigation.restarts(engine.state.value.positionMillis)) return seekTo(0)
     navigation.previousPart(np)?.let { return partJob(it).join() }
     launchLoad {
         val back = navigation.previousItem(np)
         if (back == null) seekTo(0) else if (!handedOver(back)) start(back, push = false)
     }.join()
     ```
   - Delete `played`, `queueHasNext`, `queueHasPrevious`, `nextPart`, `walkOf`, `nextEntryItem`, `previousEntryItem`, `PLAYED_CAP`, `RESTART_MILLIS` and the imports nothing uses any more (`advanceQueue`, `retreatQueue`, `upNext`, `pointerIndex`, `queue`, `SectionWalk`, `cachedSectionEntries` if unused).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*ControllerTest*' --tests '*MusicPlayerTest*'`; every existing test must pass unchanged. Commit.

4. `NavigationTest.kt` (package `io.gitlab.marcosfariasdev.tyba.core.player`). An in-memory adapter in the test file:
   ```kotlin
   private class ListSource(var rows: MutableList<QueueEntry>, var next: PlayItem? = null, var previous: PlayItem? = null) : NavigationSource {
       var entryCalls = 0
       override val queue = MutableStateFlow<List<QueueEntry>>(rows)
       // advanceQueue/retreatQueue: the same pointer rules as Queue.kt (advance: row after the pointer becomes current; retreat: only when the pointer row matches, moves back one, clears on the first row)
       override suspend fun nextEntry(np: NowPlaying) = next.also { entryCalls++ }
       override suspend fun previousEntry(np: NowPlaying) = previous.also { entryCalls++ }
       override suspend fun entries(item: PlayItem, ref: EntryRef) = null
       override suspend fun moreEntries(np: NowPlaying, ref: EntryRef) = null
   }
   ```
   Build `NowPlaying` values directly: `NowPlaying(item, loading = false, detail = Detail(Item(...), parts = listOf(Part("p1","1"), ...)), partIndex = …)` (check `Detail`'s parameter name for parts in `extension-api/src/commonMain/kotlin/Api.kt`), and for entries `NowPlaying(item, loading = false, entryRef = EntryRef("sr", "Show", "s1", 1), entries = listOf(item1, item2), lastEntry = …)`; `QueueEntry(position = i, source = "s", itemId = id, type = ContentType.VIDEO, title = id, url = "u", current = …)`. Use `runBlocking` for the suspend calls. Cases (one `@Test` each, or a table of rows where noted):
   - `buttonsTable` (table-driven, each row a `NowPlaying?`, a queue, a back-stack and the expected pair): nothing plays + empty queue -> `(false, false)`; nothing plays + one row up next -> `(false, true)`; part 1 of 3 -> next on; last part of 3 -> next off; entry ref with entries not loaded -> `(false, false)`; second of two loaded entries, `lastEntry = true` -> next off, previous on; first loaded entry of section 1 -> previous off; first loaded entry of section 2 -> previous on; pointer on the playing row at index 1 -> previous on; pointer at index 1 on another item -> previous off; back-stack holds one item -> previous on.
   - `buttonsAgreeWithBehaviour`: for each row of the table above, with a `ListSource` whose `next`/`previous` are non-null exactly when an entry exists in that direction, `buttons(np).second == (nextPart(np) != null || nextItem(np) != null)` and, for rows with `np != null`, `buttons(np).first == (previousPart(np) != null || previousItem(np) != null)`. Build a fresh `Navigation` per check (the decisions move the queue and pop the stack).
   - `partsComeFirst`: part 0 of 2 and a queue with up next: `nextPart == 1` (the controller never asks the queue then).
   - `theQueueWinsOverTheNextEntry`: loaded entry with a following one and a queue row up next: `nextItem` is the queue row and `entryCalls == 0`.
   - `theQueueIsAskedEvenWhenTheCachedListIsEmpty`: `queueChanged(emptyList())` but the source's rows hold one up next: `nextItem` returns it.
   - `noEntryIsAskedWhenTheEntryIsNotLoadedOrLast`: entries empty -> `nextItem == null`, `entryCalls == 0`; `lastEntry = true` -> same.
   - `previousGoesQueueThenEntryThenBackStack`: pointer on the playing row at 1 -> the row at 0; then (pointer cleared, no row) a loaded entry at index 1 -> `previous`; then no entry -> the back-stack's last, removed; then -> null.
   - `theBackStackKeepsTheNewestFifty`: `left` 51 items; popping 50 times returns the 51st down to the 2nd; the 51st pop (with nothing else) is null.
   - `restartAfterFiveSeconds`: `restarts(5_001)` true, `restarts(5_000)` false.
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*NavigationTest*'`; commit.

5. `ControllerTest.kt`: add a bundle `BROKEN_SECTION_BUNDLE` next to `FAILING_SERIES_BUNDLE` (`series` as in `SERIES_BUNDLE`, `section(...) { throw new Error("down"); }`, `streams` as in `SERIES_BUNDLE`; `FAILING_SERIES_BUNDLE` does not fit: its section loads), and the test `theNextButtonWaitsForTheEntriesToLoad`: `withSeries(BROKEN_SECTION_BUNDLE)`, play `entry("e11", 1)`, `until { c.nowPlaying.value?.loading == false }`, assert `c.nowPlaying.value!!.entries.isEmpty()` and `e.navigation == (false to false)` (no back-stack, no queue; before this change it was `(false to true)`). Do not change any existing test. Run the acceptance commands; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*NavigationTest*' --tests '*ControllerTest*' --tests '*MusicPlayerTest*' --tests '*QueueTest*' --tests '*SectionWalkTest*' --tests '*FakeEngineContractTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -nE 'queueHasNext|queueHasPrevious|private val played|fun nextEntryItem|fun previousEntryItem|fun walkOf' core/src/commonMain/kotlin/player/Controller.kt
grep -q 'class Navigation(' core/src/commonMain/kotlin/player/Navigation.kt
grep -q 'interface NavigationSource' core/src/commonMain/kotlin/player/Navigation.kt
```

## Risks
- `PlayerController`'s public constructor is called from `ui`, `androidApp` and `desktopApp`; the seam parameter must not leak an internal type into a public signature (Kotlin refuses it). The compile commands check it.
- The `previous()` branch that seeks to 0 when nothing is found runs inside `launchLoad` as today; `seekTo` is not suspending, so calling it from the load job is fine.
- 002.1 (playback-tick) edits `Controller.kt` in wave 002 after this merges. Keep `onState`, `onEvent`, `saveProgress`, `saveSession`, `record` and `apply` untouched so its plan still matches.
- Room's queue flow emits on a background thread while the controller's `scope` is the main thread in production; `queueChanged` and `buttons` run from the collector in `scope`, as the old flags did, so no new threading.
