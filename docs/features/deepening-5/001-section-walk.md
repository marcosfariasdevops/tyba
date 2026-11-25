---
id: 001.1
title: One walk of a section to its end, with one cycle guard, one page cap and one entry rule
wave: 001
depends_on: []
---

## Goal
Three pieces of code walk a section of a series to its last page, each with its own rules:
- `Library.allChapters` (`core/src/commonMain/kotlin/library/Volumes.kt:117-130`): cap of 200 pages per section (a public `maxPages` parameter), no cursor-cycle guard, and it fills `EntryRef.sectionId` by hand (`:125`) with a rule that differs from `withEntry`.
- `DownloadManager.walkSection` (`core/src/commonMain/kotlin/download/Manager.kt:120-133`): a cursor-cycle guard, no cap; it drops the items of a page whose next cursor is its own cursor.
- `DownloadManager.seriesChapters` (`Manager.kt:146-156`) calls `walkSection` per section.

Deepen `SectionWalk` (`core/src/commonMain/kotlin/library/SectionWalk.kt`) so it owns "walk this section to its end": one cursor-cycle guard used by every way the walk moves (first pages, `more()`, walk to end), a cap of 1000 pages for a walk to the end, and ONE rule for filling an item's entry ref (`withEntry`). The three places above become callers. The paged view keeps its 5-page step (`WALK_MAX_PAGES = 5`).

## Scope
In scope:
- `SectionWalk.kt`: the cycle guard, `toEnd()`, the 1000-page cap, the one `withEntry` rule.
- `Volumes.kt`: `Library.allChapters` becomes a caller (only that function changes in this file).
- `download/Manager.kt`: `walkSection` is deleted; `downloadSection` and `seriesChapters` call `SectionWalk.toEnd()`.
- Tests: a new `SectionWalkTest.kt` with a cyclic-cursor fake source covering every caller in `library`, the `allChapters` tests in `VolumesTest.kt` adjusted, one cyclic-cursor test in `SeriesManagerTest.kt`.

Behaviour changes (all intended, list them in the commit body):
1. `allChapters` stops at a cursor it already followed (before: it would walk the cycle up to 200 pages, repeating items) and its cap is 1000 pages per section (before: 200). The public `maxPages` parameter goes.
2. `downloadSection` and `seriesChapters` stop after 1000 pages of one section (before: no cap).
3. A page whose next cursor was already followed keeps its items and ends the walk (before, `walkSection` dropped that page's items when its next cursor equalled its own cursor).
4. `more()` and the first-pages `load` also stop at a repeated cursor: the walk's `cursor` becomes null instead of fetching the same page again. The series page and the reader therefore stop paging a cyclic section instead of repeating its last page.
5. `withEntry` (used by `SectionWalk.items`, `Series.kt:89`, `MediaLinkPage.kt:164`) now also fills the section id of an entry the source sent without one (null or empty `sectionId`), from the section the walk is reading. Before, only `allChapters` did that; elsewhere such an entry kept an empty section id.

Not in scope (siblings own these files in wave 001; do not edit them):
- `Backup.kt`, `BackupRestore.kt`, `Tables.kt`, any `Backup*Test.kt`, `ModulePrefs.kt`, `PrefRegistry.kt`, `GLOSSARY.md`, `docs/adr/` (001.2).
- `Imports.kt`, `ImportsTest.kt`, `ui/.../DataSettings.kt` (001.3).
- `BrowseCatalog.kt`, `BrowseCatalogTest.kt` (001.4).
- `ui/.../SeriesScreen.kt`, `ui/.../ComicVolumes.kt`: they keep calling `allChapters(source, series)` and `downloadSection(...)` with unchanged call shapes. 002.1 reworks them in wave 002.
- `volumesOf` and every other function in `Volumes.kt` except `allChapters`.
- `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`: the batch lead updates them at the end.

## Files
- `core/src/commonMain/kotlin/library/SectionWalk.kt`
- `core/src/commonMain/kotlin/library/Volumes.kt`
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonTest/kotlin/library/SectionWalkTest.kt`
- `core/src/commonTest/kotlin/library/VolumesTest.kt`
- `core/src/commonTest/kotlin/download/SeriesManagerTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #196` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine). Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API.

2. `SectionWalk.kt`, the cycle guard. Today the class is
   `public class SectionWalk(private val library: Library, public val source: String, public val ref: EntryRef, items: List<Item> = emptyList(), public val cursor: String? = null)`.
   Keep that public constructor's parameters exactly (the UI calls it with 3 and with 5 arguments). Make the primary constructor `internal` with one more trailing parameter, `private val followed: Set<String>` (the cursors this walk has already fetched with), and add a public secondary constructor with the five old parameters that passes `emptySet()`. Rule, written once as a private helper used by every place that builds the next walk:
   - fetching a page with cursor `c` adds `c` to `followed` (the first page has no cursor and adds nothing);
   - when the page's `nextCursor` is already in `followed` (after adding `c`), the new walk's `cursor` is `null`. The page's items are kept.
   Apply it in `fetch` (the loop at `:32-43`) and in `more()` (`:46-51`). `next()` and `previous()` need no change (they go through `more()` and `fetch`).
   Add a `// why:` comment on the helper: a source whose cursors cycle would otherwise be walked, and its pages repeated, forever.

3. `SectionWalk.kt`, walk to the end. Add:
   ```kotlin
   // why: a section is walked to its end only for a whole-series view or a download; a source whose pages never end must still let them finish
   internal const val WALK_TO_END_MAX_PAGES: Int = 1000

   /** This section from its first page to its last (at most [WALK_TO_END_MAX_PAGES] pages; a cursor already followed ends it). Source errors propagate. */
   public suspend fun toEnd(): SectionWalk = toEnd(WALK_TO_END_MAX_PAGES)

   /** [toEnd] with a smaller cap, for tests. */
   internal suspend fun toEnd(maxPages: Int): SectionWalk
   ```
   `toEnd(maxPages)` fetches from page one (ignoring what this walk has loaded, like `load()` does) and keeps going while there is a cursor and fewer than `maxPages` pages were fetched. Reuse `fetch`: give it the page cap as a parameter (`fetch(maxPages: Int, done: (List<Item>) -> Boolean)`); `load` passes `WALK_MAX_PAGES`, `next`/`previous` pass `WALK_MAX_PAGES` (they call `fetch { false }` today), `toEnd` passes `maxPages` and `done = { false }`. A walk with no `ref.sectionId` returns itself, as `load` does.

4. `SectionWalk.kt`, the one entry rule. Replace `withEntry` (`:117-118`) with:
   ```kotlin
   // why: a source may leave the entry out of its items, or its section id; the section being read stands in, and a source's own values are never overwritten
   internal fun Item.withEntry(ref: EntryRef): Item = when {
       entry == null -> copy(entry = ref)
       entry.sectionId.isNullOrEmpty() && ref.sectionId != null -> copy(entry = entry.copy(sectionId = ref.sectionId))
       else -> this
   }
   ```
   (Check `EntryRef` in `extension-api` for the exact nullability of `sectionId`; adapt the null checks, not the rule.)

5. `Volumes.kt`: rewrite `Library.allChapters` (`:116-130`) as a caller, dropping `maxPages`:
   ```kotlin
   /** Every chapter of [series]: each section in order, walked to its end ([SectionWalk.toEnd]). Source errors propagate. */
   public suspend fun Library.allChapters(source: String, series: Series): List<Item> =
       series.sections.flatMap { s -> SectionWalk(this, source, EntryRef(series.id, series.title, s.id, s.number)).toEnd().items }
   ```
   Note that `SectionWalk.items` is already `distinctBy { it.id }` per section, so an item a cyclic page repeated appears once.

6. `download/Manager.kt`: delete `walkSection` (`:120-133`). `downloadSection` iterates `SectionWalk(library, source, ref).toEnd().items`; `seriesChapters` maps each section to `SectionWalk(library, source, EntryRef(seriesId, seriesTitle, section.id, section.number)).toEnd().items`. Everything else in those functions stays (openable filter, existing-row skip, `distinctBy`, finished/downloaded flags). Update their KDoc only if it names the old helper.

7. Tests.
   - New `core/src/commonTest/kotlin/library/SectionWalkTest.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`). Build the library like `VolumesTest.library(bundle)` (`VolumesTest.kt:59-74`: `Library(testDatabase(), extensionHttp = ..., scope = CoroutineScope(Dispatchers.Unconfined), clock = { 1_000_000L })`, a repo row and a signed `InstalledExtension` with `Keys()`), or the shorter `testLibrary(db)` plus `installUnsigned(parseUnsignedExtension(manifestBytes, codeBytes), approved = setOf(...))` used by `ui/src/jvmTest/kotlin/ComicOwnVolumesTest.kt:57-62`. Use `runBlocking` and cancel `l.scope` at the end, as `VolumesTest` does. Fake sources (JS bundles, `globalThis.extension = { async series(id) {...}, async section(seriesId, sectionId, cursor) {...} }`):
     - `CYCLE_BUNDLE`: one section `s1`; no cursor -> items `c1,c2`, next `"p2"`; `"p2"` -> `c3`, next `"p3"`; `"p3"` -> `c4`, next `"p2"` (cycles back). Also count calls in a global (`globalThis.calls = (globalThis.calls || 0) + 1`) only if you need it; asserting the items is enough.
     - `ENDLESS_BUNDLE`: copy `VolumesTest.kt:43-49` (cursor `n` -> item `c<n>`, next `n+1`).
     - `NO_SECTION_ID_BUNDLE`: items whose `entry` has `sectionId: ""` and one item with a full entry `sectionId: "other"`.
     Cases:
     - `toEndStopsAtACursorItAlreadyFollowed`: `SectionWalk(l, SRC, EntryRef("sr", "Show", "s1", 1)).toEnd()` has items `c1,c2,c3,c4` and `cursor == null`.
     - `toEndStopsAtItsPageCap`: with `ENDLESS_BUNDLE`, `toEnd(maxPages = 3)` has `c1,c2,c3` and a non-null cursor.
     - `moreStopsAtACursorItAlreadyFollowed`: `load()` then `more()` repeatedly until `cursor == null` (bounded loop, at most 10 iterations, fail if it does not end): items `c1..c4` once each. `load()` with no `containing` stops after page one, so `more()` does the rest.
     - `allChaptersStopsAtACycle`: `l.allChapters(SRC, Series("sr", "Show", "u", sections = listOf(Section("s1", "S1", 1))))` ids `c1,c2,c3,c4`.
     - `nextWalksPastAPageAndStopsAtTheCycle`: `l.nextEntry(SRC, EntryRef("sr","Show","s1",1), "c4")` is null (no next section, the cycle ends the walk) and `nextEntry(..., "c2")` is `c3`.
     - `anEntryWithoutSectionIdGetsTheWalksSection`: with `NO_SECTION_ID_BUNDLE`, every item of `SectionWalk(...).load().items` whose source entry had `sectionId: ""` now has `entry.sectionId == "s1"` and keeps its `section` and `number`; the item with `sectionId: "other"` keeps `"other"`; an item with no entry gets the walk's ref.
   - `VolumesTest.kt` (`:384-421`): keep `allChaptersWalksEverySectionInOrderAndEveryPage`, `allChaptersFillsTheEntryRefFromTheSectionWhenTheSourceLeftItOut`, `allChaptersOfASeriesWithoutSectionsIsEmpty`, `allChaptersLetsASourceErrorPropagate` unchanged. Delete `allChaptersStopsAtMaxPagesPerSection` (the cap is now tested on `toEnd(maxPages)`); delete `ENDLESS_BUNDLE` there if nothing else uses it. Do not touch the other tests of the file.
   - `SeriesManagerTest.kt`: add `aCyclicCursorEndsSeriesChaptersAndDownloadSection`: a second env (copy `SeriesEnv` with its bundle as a parameter, or give `SeriesEnv` a `bundle` constructor parameter defaulting to `SERIES_BUNDLE`) whose `v1` section cycles (`p2` -> next `p1` -> next `p2`, with items `c1`..`c3` as comic chapters with entries like `SERIES_BUNDLE`'s `ch(n)`); `seriesChapters(SRC, "cm", "Comic")` returns each chapter once and ends; `downloadSection(SRC, EntryRef("cm", "Comic", "v1", 1))` returns the number of distinct openable chapters of `v1` and ends.
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*SectionWalkTest*' --tests '*VolumesTest*' --tests '*SeriesManagerTest*' --tests '*ChapterTest*' --tests '*SeriesTest*'` and fix.

8. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*SectionWalkTest*' --tests '*VolumesTest*' --tests '*SeriesManagerTest*' --tests '*ChapterTest*' --tests '*.SeriesTest' --tests '*MediaLinkPageTest*' --tests '*ChapterAvailabilityTest*' --tests '*ComicTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -n 'walkSection' core/src/commonMain/kotlin/download/Manager.kt
! grep -n 'maxPages' core/src/commonMain/kotlin/library/Volumes.kt
grep -q 'WALK_TO_END_MAX_PAGES: Int = 1000' core/src/commonMain/kotlin/library/SectionWalk.kt
grep -q 'private const val WALK_MAX_PAGES = 5' core/src/commonMain/kotlin/library/SectionWalk.kt
test "$(grep -c 'sectionId = ' core/src/commonMain/kotlin/library/Volumes.kt)" = 0
```

## Risks
- `SectionWalk`'s public constructor must keep its 5-parameter shape: `ui/.../SeriesScreen.kt:419,465,467` construct it. Moving the new parameter into an internal primary constructor keeps the UI compiling; the compile commands in Acceptance check it.
- `seriesChapters` walks every section to the end; with the 1000-page cap a broken source now ends after 1000 calls instead of hanging. That is the point, but a slow source can still take long; no timeout is added here.
- The `withEntry` change reaches `Series.kt:89` (feed items of a followed series) and `MediaLinkPage.kt:164`. An entry stored with an empty section id now gets the section's id; history rows written from then on carry it, which `sectionReads` (`Series.kt:150`) then counts for that section. Old history rows are not rewritten.
- `SeriesTest` exists in both `core/.../library` and `core/.../download`; `*.SeriesTest` runs both, which is wanted (both walk series).
