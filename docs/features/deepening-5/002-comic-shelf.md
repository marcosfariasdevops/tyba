---
id: 002.1
title: Comic shelf in core; the series page renders it
wave: 002
depends_on: [001.1]
---

## Goal
`volumesOf` (`core/src/commonMain/kotlin/library/Volumes.kt`) is pure and tested, but the rest of a comic's shelf lives in Compose code in `ui/src/commonMain/kotlin/SeriesScreen.kt` and `ui/src/commonMain/kotlin/ComicVolumes.kt`:
- `rememberSeriesBody` (`SeriesScreen.kt:428-508`) restates the walk rule (`walkAll`, `:450`), invents a `VolumeKind.SOURCE` fallback that core never produces (`:451-454`), picks the open volume (saved id, then the volume holding the continue item, then the first, `:456-458`), walks `allChapters` in a `LaunchedEffect` with a `walked` flag and a swallowed exception (`:485-495`).
- `SeriesBody.chaptersOf` (`:399-400`), `downloadVolume` (`:211-219`), and `volumeTitle`, `volumeState`, `VolumeBook`, `volumeChapters`, `VolumeHeading` (`ComicVolumes.kt:206-349`) each branch on `VolumeKind.SOURCE`.
- `ChapterSelection` (`ComicVolumes.kt:115-123`) and the BLOCK title range (`ComicVolumes.kt:212`, `chapterRanges`) are rules in the UI.

Deepen this into one **Comic shelf** module in core, made from the Library like `Library.channelTabs(...)` (`ChannelTabs.kt:183`) and StateFlow-based. Given the source and the series, it reads the own volumes, the block size pref and the continue item itself, and yields the shelf: every volume (the source's sections included, as SOURCE volumes core now produces), the open volume, the walk state (not needed, walking, done, failed), each volume's chapters, its title inputs and how far it is read, and the chapters Download volume queues. The UI renders the shelf and maps titles to strings; it no longer branches on the kind of volume except to choose a menu (an own volume's menu items, a block's Chapters per group).

## Scope
In scope:
- New `core/src/commonMain/kotlin/library/ComicShelf.kt`: `ComicShelf`, `ShelfState`, `ShelfVolume`, `VolumeTitle`, `ShelfWalk`, `Library.comicShelf(...)`; the selection of chapters and the open-volume rule live here.
- `Volumes.kt`: `volumesOf` returns the source's sections as SOURCE volumes instead of null; a `sourceVolumes(sections)` helper. `allChapters` (rewritten by 001.1) is used, not changed.
- `SeriesScreen.kt`, `ComicVolumes.kt`: render the shelf; the comic branch of `rememberSeriesBody` creates it; the non-comic path (section tabs and pages) stays as it is.
- `MediaLinkScreen.kt:171`: only if the `rememberSeriesBody` call has to change (a series tab of a media link shows a comic's shelf without selection and without volume actions).
- Tests: new `core/src/commonTest/kotlin/library/ComicShelfTest.kt`; `VolumesTest.kt` for the `volumesOf` change; `ui/src/jvmTest/kotlin/ComicOwnVolumesTest.kt` shrinks to rendering and click wiring; `ComicVolumesTest.kt` keeps passing.
- `GLOSSARY.md`: the entry **Comic shelf**.

Behaviour changes (list them in the commit body):
1. While own volumes or a one-section series are walked, a failure is shown: the shelf's walk state is FAILED and the page shows the error line it shows for a failed section page (`series_failed`). Before, the exception was swallowed (`SeriesScreen.kt:490-492`) and the shelf silently stayed on the source's sections. The fallback to the source's sections stays.
2. Download volume on a source volume queues through `DownloadManager.downloadChapters` with the chapters the shelf walked to the end (`SectionWalk.toEnd()`), instead of `downloadSection`. Same chapters, same count in the notice.
3. A source volume's chapter count in its heading uses the same rule as on its cover: the loaded count once its last page arrived without an error, else the section's `entryCount` (before, the heading ignored a failed last page, `ComicVolumes.kt:313`).
No other visible change: the open-volume rule, the walk rule, titles, read counts, covers, selection and the menus behave as today.

Not in scope:
- The non-comic series page (section tabs, `seriesBody` for video/podcast series) and `SeriesBody`'s fields that only it uses.
- `volumesOf`'s rules for own volumes, volume numbers and blocks (ADR 0088), the `custom_volumes` table and DAO, the add/move/update/delete/clear functions in `Volumes.kt`.
- `SectionWalk.kt`, `download/Manager.kt` (001.1 is merged; only call them).
- `DownloadChaptersSheet` (`SeriesScreen.kt:570-635`), `VolumeDialogs` and `VolumeForm` except for the calls that read the selection or choose a volume.
- `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/library/ComicShelf.kt`
- `core/src/commonMain/kotlin/library/Volumes.kt`
- `core/src/commonTest/kotlin/library/ComicShelfTest.kt`
- `core/src/commonTest/kotlin/library/VolumesTest.kt`
- `ui/src/commonMain/kotlin/SeriesScreen.kt`
- `ui/src/commonMain/kotlin/ComicVolumes.kt`
- `ui/src/commonMain/kotlin/MediaLinkScreen.kt`
- `ui/src/jvmTest/kotlin/ComicOwnVolumesTest.kt`
- `ui/src/jvmTest/kotlin/ComicVolumesTest.kt`
- `GLOSSARY.md`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step; end each commit message with a `Refs #196` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read ADR 0080 and 0088 (`docs/adr/0080-comic-volume-shelf.md`, `docs/adr/0088-volumes-without-source-support-and-own-volumes.md`) and `GLOSSARY.md` (Section walk, Progress) first. Branch #194 (`feat/194-chapter-languages`, unmerged) also edits `ComicVolumes.kt` and `SeriesScreen.kt`; it merges `dev` later, so keep unrelated lines of those files as they are to make that merge small.

2. `Volumes.kt`: core produces the SOURCE volumes.
   ```kotlin
   /** The source's sections as they are (ADR 0080): one SOURCE volume per section, with no item ids (its chapters are paged per section). */
   public fun sourceVolumes(sections: List<Section>): List<Volume> = sections.map { Volume(it.id, VolumeKind.SOURCE, it.title.ifBlank { null }, it.number, emptyList()) }
   ```
   `volumesOf` returns `List<Volume>` (not nullable): where it returns null today (`sections.size > 1 && custom.isEmpty()`) it returns `sourceVolumes(sections)`. Update its KDoc and the `Volume` KDoc ("empty for SOURCE"). In `VolumesTest.kt` change the null case (`:86-90`) to assert `sourceVolumes(...)` and drop the `!!` after `volumesOf(...)` calls. Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*VolumesTest*'`; commit.

3. `ComicShelf.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`), the interface:
   ```kotlin
   /** Whether a shelf needs every chapter, and how walking them went (ADR 0088). */
   public enum class ShelfWalk { NOT_NEEDED, WALKING, DONE, FAILED }

   /** What a volume is called; the UI turns it into words. */
   public sealed interface VolumeTitle {
       /** An own volume's title, or the source's section title. */
       public data class Named(val text: String) : VolumeTitle
       /** "Volume N" in the series' terms: a volume number, or a source section without a title (its number, else its place). */
       public data class Numbered(val number: Int) : VolumeTitle
       /** A block, named by the chapter numbers it holds ([io.gitlab.marcosfariasdev.tyba.core.download.chapterRanges]). */
       public data class Range(val text: String) : VolumeTitle
       /** The chapters no volume holds ("Other chapters"). */
       public data object Other : VolumeTitle
   }

   /** One volume as the shelf shows it. */
   public data class ShelfVolume(
       val volume: Volume,
       val title: VolumeTitle,
       /** The own volume behind it; null for every other kind. */
       val custom: CustomVolume?,
       /** Its chapters loaded so far, in order, each with its entry ref: all of them, except a source volume's, which page in ([ComicShelf.more]). */
       val chapters: List<Item>,
       /** Null until a source volume's first page arrives; true once every chapter is known. */
       val complete: Boolean?,
       /** A source volume has another page. */
       val more: Boolean,
       /** Why its last page failed. */
       val error: String?,
       /** Its chapter count when known: the chapters once complete without an error, else the section's entry count. */
       val count: Int?,
       /** Its chapter numbers as ranges ("1-5, 7"), once complete, for every kind but a block (whose title says it). */
       val numbers: String?,
       /** Chapters read to the end and whether one is part read, from history. */
       val finished: Int, val started: Boolean,
       /** The cover art: a source section's thumbnail, else its first chapter's; null means the series poster. Own covers are the UI's (ADR 0081). */
       val art: String?,
   ) { val id: String get() = volume.id }

   public data class ShelfState(
       val volumes: List<ShelfVolume> = emptyList(),
       /** The volume whose chapters are listed. */
       val open: ShelfVolume? = null,
       /** The volume the user chose, to keep across a recreation of the page; null when the shelf picked [open] itself. */
       val chosen: String? = null,
       val walk: ShelfWalk = ShelfWalk.NOT_NEEDED,
       /** Why the walk failed. */
       val walkError: String? = null,
       /** The first openable chapter as the source lists it: what Read starts with nothing to continue. */
       val first: Item? = null,
       /** The own volumes, by position, also while the walk runs (for Move to volume and Restore source volumes). */
       val custom: List<CustomVolume> = emptyList(),
       /** Chapters picked on the page, in the order picked; empty when none or when the shelf is not selectable. */
       val selected: List<String> = emptyList(),
       /** History of every chapter the shelf knows, by item id. */
       val progress: Map<String, HistoryEntry> = emptyMap(),
   )

   /** A comic's shelf (ADR 0080, 0088). Not thread-safe: call from one dispatcher (the UI's). */
   public class ComicShelf internal constructor(/* scope, library, source, series, chosen, selectable */) {
       public val state: StateFlow<ShelfState>
       /** Lists volume [id]; ignored while chapters are selected (a selection is of the open volume's chapters). */
       public fun open(id: String)
       /** Loads the next page of source volume [id]; a failure keeps what was loaded and sets its error. */
       public fun more(id: String)
       /** Fetches again: the open and the first source volume's pages and, when needed, the walk. Returns when they have answered. */
       public suspend fun reload()
       /** Picks or unpicks chapter [itemId]; does nothing when the shelf is not selectable. */
       public fun toggle(itemId: String)
       public fun clearSelection()
       /** The openable chapters Download volume queues for volume [id]: a source volume's walked to its end ([SectionWalk.toEnd]), else its chapters. */
       public suspend fun toDownload(id: String): List<PlayItem>
   }

   /**
    * The shelf of comic [series] on [source], living in [scope]. [chosen]: a volume the user picked before (a saved id); [selectable]: the page
    * can act on picked chapters (the series page can, a media link's tab cannot).
    */
   public fun Library.comicShelf(scope: CoroutineScope, source: String, series: Series, chosen: String? = null, selectable: Boolean = false): ComicShelf
   ```
   Rules (each written once, in this file):
   - Inputs it reads itself: `customVolumes(source, series.id)`, `pref(VolumeBlockPref)`, `seriesContinue(source, series.id)` (its `item`), `sectionReads(source, series.id)`, `seriesProgress(source, ids)` for the ids the shelf knows (re-subscribe when the set changes, `flatMapLatest` or a collector restarted on change).
   - Walk: needed when `series.sections.size <= 1 || custom.isNotEmpty()` (keep the `// why:` of `SeriesScreen.kt:449`). When it becomes needed (also later, when the first own volume is made) and on `reload()`, run `allChapters(source, series)` once; WALKING while it runs, DONE with its chapters, FAILED with `e.errorText()` on an exception (rethrow `CancellationException`).
   - Volumes: walk not needed -> `volumesOf(series.sections, emptyList(), custom, blockSize)` (the SOURCE volumes); walk DONE -> `volumesOf(series.sections, all, custom, blockSize)`, and `sourceVolumes(series.sections)` when that is empty; walking or failed -> `sourceVolumes(series.sections)` (keep the `// why:` of `:491`: the shelf falls back to the source's sections).
   - Source volume pages: one `SectionWalk` per section (`SectionWalk(this, source, EntryRef(series.id, series.title, s.id, s.number))`). The open source volume and the first section are loaded: the cached first page (`cachedSectionEntries`) at once, then `load()` replaces it; one fetch per section and reload however many ask (the rule of `SeriesScreen.kt:460-479`, keep its `// why:`); a failure keeps the cached walk and sets the error.
   - Open volume: `chosen` if a volume has that id; else the volume holding the continue item (a SOURCE volume by `item.entry?.sectionId == id`, any other by `item.itemId in itemIds`; keep the `// why:` of `:438`); else the first. `open(id)` sets `chosen` (ignored while `selected` is not empty) and loads that source volume's page.
   - Chapters: a SOURCE volume's = its walk's items; any other = its `itemIds` mapped to the walked chapters.
   - Title: SOURCE -> `Named(section.title)` when not blank, else `Numbered(section.number ?: place + 1)`; CUSTOM -> `Named(title)`; NUMBERED -> `Numbered(number ?: 1)`; BLOCK -> `Range(chapterRanges(numbers))`, or `Range((number ?: 1).toString())` when no chapter has a number; LOOSE -> `Other`.
   - Count and reads: SOURCE -> count by the rule in `ShelfVolume.count`, finished/started from `sectionReads[id]`; other kinds -> count `itemIds.size`, finished = chapters with a finished history row, started = one with an unfinished row (today's `volumeState`, `ComicVolumes.kt:219-232`).
   - `first`: the first openable (`unavailable == null`) chapter of the first section's loaded page, else of the walked chapters.
   - `toDownload`: SOURCE -> `SectionWalk(...).toEnd().items`, else the volume's chapters; keep `openable` ones; `toPlayItem(source)`.
   Implement with one `MutableStateFlow<ShelfState>` and private mutable fields (pages per section, walked chapters, walk state, chosen, selection), recomputing the state in one private function after every change, the way `ChannelTabs` publishes. Commit.

4. `ComicShelfTest.kt` in `core/src/commonTest/kotlin/library/`. No Compose. Fake sources as JS bundles, installed with `testLibrary(db)` and `installUnsigned(parseUnsignedExtension(manifest, code), approved = setOf("c.test"))` as `ComicOwnVolumesTest.kt:57-62` does (copy its one-section paging bundle `code(count, sectionOf)` at `:41-55` and `ComicVolumesTest.kt`'s two-section bundle). Run with `runBlocking`, a `CoroutineScope(Dispatchers.Default + SupervisorJob())` for the shelf cancelled at the end, and wait with `withTimeout(10_000) { shelf.state.first { ... } }`. Cases:
   - `aSingleSectionWalksEverything`: 25 chapters, 10 per page, no volume numbers: walk DONE, three BLOCK volumes holding 10, 10 and 5 chapters, every chapter in exactly one.
   - `severalSectionsWithoutOwnVolumesAreTheSourcesSectionsAndNeverWalk`: the two-section bundle: walk NOT_NEEDED, two SOURCE volumes titled `Named("Volume 1")`, `Named("Volume 2")`, the open one's chapters load.
   - `aWalkFailureFallsBackToSourceSections`: one section whose page 2 throws: walk FAILED with a non-null `walkError`; one SOURCE volume with the chapters of page 1.
   - `anOwnVolumeMadeLaterStartsTheWalk`: two sections, then `addCustomVolume(SRC, "m", "Mine", 1.0, 2.0)`: walk turns DONE; volumes are CUSTOM `Named("Mine")` and LOOSE `Other`.
   - `resumeOpensTheVolumeHoldingTheContinueItem`: one section of 25; an unfinished history row for `c14` with its entry ref: `open` is the second block; with the two-section bundle and a row in `v2`, `open` is `v2`.
   - `aChosenVolumeWinsAndIsKept`: `comicShelf(..., chosen = "block:3")` opens it; `open("block:1")` changes `open` and `chosen`.
   - `choosingIsIgnoredWhileChaptersAreSelected`: selectable shelf, `toggle("c1")`, `open("block:2")`: `open` unchanged; after `clearSelection()` it changes. A shelf made with `selectable = false` ignores `toggle`.
   - `downloadOfABlockQueuesExactlyItsChapters`: `toDownload("block:2")` ids `c11`..`c20`; with the two-section bundle `toDownload("v2")` ids are the openable chapters of `v2`.
   - `titlesOfEveryKind`: numbered volumes (`sectionOf` returning a volume number) give `Numbered(n)` and `Other` for chapters without one; a block's title is `Range(chapterRanges(listOf(1.0, ..., 10.0)))`; a source section with a blank title gives `Numbered(its number)`.
   - `readsCountFinishedChapters`: finished rows for `c1`, `c2` and an unfinished one for `c3`: the first block has `finished == 2`, `started == true`, `count == 10`.
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*ComicShelfTest*' --tests '*VolumesTest*'`; commit.

5. UI. In `SeriesScreen.kt`:
   - `rememberSeriesBody`: for a comic with a known series, `val shelf = remember(source, series) { library.comicShelf(scope, source, series, savedVolume, selectable) }` (`scope` from `rememberCoroutineScope()`, `savedVolume` a `rememberSaveable` String? updated from `state.chosen`), `val shelfState by shelf.state.collectAsState()`, and on `reload` changes after the first composition `shelf.reload()` then `settled()`. Replace the `selection: ChapterSelection?` parameter with `selectable: Boolean = false`. Drop `walkAll`, `volumes`, `all`, `walked`, the walk effect and the comic part of `loadedIds`; the non-comic fetches and tabs stay as they are and do not run for a comic.
   - `SeriesBody`: replace `volumes`, `volume`, `customVolumes`, `all`, `selection`, `walking`, `itemOf`, `chaptersOf` with `shelf: ComicShelf?` and `shelfState: ShelfState?`; `first` reads `shelfState.first?.toPlayItem(source)` for a comic.
   - `SeriesScreen`: `downloadVolume = { v -> queue { downloads.downloadChapters(shelf.toDownload(v.id).map { SeriesChapter(it, false, false) }) } }`; the selection bar reads `shelfState.selected` (count) and calls `shelf.clearSelection()`; `volumePanes` uses `shelfState.volumes.size > 1`; the overflow's Restore item uses `shelfState.custom.isNotEmpty()`. Pass `selectable = true`.
   - `MediaLinkScreen.kt:171`: keep the call compiling (no selection).
   In `ComicVolumes.kt`: delete `ChapterSelection`; `comicVolumes`, `ComicVolumePanes`, `VolumeShelf`, `VolumeBook`, `volumeChapters`, `VolumeHeading`, `ChapterRow`, `VolumeDialogs` read `ShelfState`/`ShelfVolume` and call `shelf.open`, `shelf.more`, `shelf.toggle`, `shelf.clearSelection`. `volumeTitle(b, v)` becomes a mapping of `VolumeTitle` (`Named` -> text, `Numbered` -> `sectionName(b.terms.section, n)`, `Range` -> text, `Other` -> `stringResource(Res.string.series_volume_other)`); `volumeState` maps `count`/`finished`/`started` with today's four cases; the chapter list renders `v.chapters` with the loading skeleton while `complete == null`, the error line when `error != null`, the "more" footer when `more` (keep the `// why:` at `:298`); the walk error line shows when `walk == FAILED`. The heading's menu shows the own-volume items when `v.custom != null` and Chapters per group when `v.volume.kind == VolumeKind.BLOCK` (the only kind checks left); the `// why:` at `:327` stays (actions hidden while `walk == WALKING`). Keep every test tag (`volume-shelf`, `volume-<id>`, `volume-new`, `volume-panes`, `volume-chapters`, `chapter-selection`, `volume-title`, `volume-from`, `volume-to`).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm`; commit.

6. UI tests. `ComicOwnVolumesTest.kt` keeps the tests that check rendering and click wiring: `oneSectionWithoutVolumeNumbersShelvesBlocksOfTenChapters`, `choosingABlockListsOnlyItsChapters`, `aSingleVolumeShowsNoShelfButKeepsTheDownloadHeading`, `theShelfEndsWithANewVolumeTile`, `withoutAShelfNewVolumeIsInThePageMenu`, `savingANewVolumeWithARangeSplitsTheSeriesAndChoosesIt`, `theVolumeMenuOfAnOwnVolumeOffersRenameChangeCoverAndDelete`, `changeChaptersOpensTheSameDialogPrefilledAsEditVolume`, `restoreSourceVolumesAsksThenClearsTheOwnVolumes`, `withoutOwnVolumesThePageMenuHasNoRestore`, `aLongPressStartsSelectionAndTapsToggleRows`, `movingSelectedChaptersToAnOwnVolumeCallsMoveAndEndsSelection`, `movingFromABlockToANewVolumeCreatesAnOwnVolumeHoldingTheSelection`, `downloadVolumeOnAnOwnVolumeQueuesItsChapters` (it checks the click reaches the queue). Delete the ones whose rule now lives in core and is tested in `ComicShelfTest`/`VolumesTest`: `theBlockSizeIsTheChaptersPerGroupPref`, `chaptersWithVolumeNumbersShelveNumberedVolumesAndTheRestAreOtherChapters`, `deletingAnOwnVolumeRemovesItAtOnceAndItsChaptersFallBackToBlocks`, `downloadVolumeOnABlockQueuesExactlyThatBlocksChapters`. `ComicVolumesTest.kt` must pass; change it only where it reached into removed UI types. Commit.

7. `GLOSSARY.md`: add after **Chapter download** (or after **Backup table** if 001.2 put it last):
   ```
   **Comic shelf**:
   A comic's volumes as the series page shows them: the source's sections, or the user's own volumes, the chapters' volume numbers, or blocks of chapters (ADR 0080, 0088); which one is open, each volume's chapters, title and how far it is read, and what Download volume queues. Decided in core; the page only draws it.
   _Avoid_: volume list, volume grid
   ```
   Commit.

8. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*ComicShelfTest*' --tests '*VolumesTest*' --tests '*SectionWalkTest*' --tests '*SeriesManagerTest*' --tests '*.SeriesTest'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*ComicOwnVolumesTest*' --tests '*ComicVolumesTest*' --tests '*TagChipsTest*' --tests '*PushedRoutesTest*' --tests '*MediaLinkUiTest*' --tests '*DownloadsSeriesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test "$(grep -c 'VolumeKind.SOURCE' ui/src/commonMain/kotlin/SeriesScreen.kt ui/src/commonMain/kotlin/ComicVolumes.kt | awk -F: '{s+=$2} END {print s}')" = 0
! grep -nE 'class ChapterSelection|allChapters|volumesOf|walkAll|chaptersOf' ui/src/commonMain/kotlin/SeriesScreen.kt ui/src/commonMain/kotlin/ComicVolumes.kt
grep -q 'fun Library.comicShelf(' core/src/commonMain/kotlin/library/ComicShelf.kt
grep -q '^\*\*Comic shelf\*\*:' GLOSSARY.md
```

## Risks
- Recomposition: `remember(source, series)` keys the shelf by the `Series` value; a reload that returns an equal series keeps the shelf (and its pages), a changed one makes a new shelf and loses nothing the user chose, because `chosen` is saved in the UI and passed back.
- The shelf's collectors live in the page's `rememberCoroutineScope`; they must stop when the page leaves. Do not start them in `Library.scope`.
- History-backed reads (`seriesProgress` over a changing id set) can resubscribe often while a walk adds pages; recompute the id set only when it changes.
- Branch #194 edits `ComicVolumes.kt` and `SeriesScreen.kt`; it will conflict with this rework when it merges `dev`. That is accepted in the grill; keep the diff to what the shelf needs.
