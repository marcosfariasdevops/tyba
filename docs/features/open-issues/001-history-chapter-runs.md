---
id: 001.4
title: "History: one row for a run of chapters of the same comic"
wave: 001
depends_on: []
---

## Goal
Issue #252. Reading chapters 1-20 of one comic fills History with 20 rows. Show one row for a run of consecutive chapters of the same comic instead, labelled "Ch. 1–20" (contiguous) or "Ch. 1–5, 8 · 6 chapters" (with gaps), with the latest chapter's cover, page progress and Continue; a trailing expand shows the individual chapters with their own actions; removing a run removes all its entries.

## Scope
In: a pure `collapseRuns` in sharedLogic applied per day, the History grid in sharedUI, strings, tests.
Not in: the database (the series id is already on every comic row: `HistoryEntry.entry: EntryRef?` has `seriesId`, so no migration), Stats and the device filter (they keep reading raw entries), video series episodes (later).

## Files
- `sharedLogic/src/commonMain/kotlin/library/History.kt`
- `sharedLogic/src/commonTest/kotlin/library/HistoryRunsTest.kt` (new)
- `sharedUI/src/commonMain/kotlin/HistorySection.kt`
- `sharedUI/src/jvmTest/kotlin/HistoryRunsUiTest.kt` (new)
- `sharedUI/src/commonMain/composeResources/values/strings_history.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_history.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_history.xml`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #252`, except the last commit of this plan, which ends with `Closes #252`.
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.

### Where things are today (verified)
- `History.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.library`): `Library.history(query, device): Flow<List<HistoryEntry>>` newest first; `HistoryDay` (`Today`, `Yesterday`, `On(date)`); `groupByDay(entries, today, zone, millis)`; `Library.removeFromHistory(source, itemId)`.
- `Entities.kt` `HistoryEntry(source, itemId, type, title, url, ..., lastWatchedAtMillis, finished, ..., entry: EntryRef? (column "episode"), thumbnails)`; `EntryRef(seriesId, seriesTitle, sectionId, section, number: Double?)`; `pageIndex`/`pageCount` for comics.
- `HistorySection.kt`: `val days = remember(current) { groupByDay(current, LocalDate.now(zone), zone) { it.lastWatchedAtMillis } }`, then per day `sectionHeader("day/$day", layout) { dayLabel(day) }` and `items(rows, key = { "${it.source}/${it.itemId}" }) { e -> MediaEntry(item, { onPlay(item) }, layout, meta = historyMeta(e), portrait = e.type == ContentType.COMIC, beside = if (comic) chapterFacts(e) else null, source = extras.source, actions = listOf(ItemAction(remove...)) + extras.actions) }`. `chapterFacts(e)` builds the chapter label and "page / count" facts. `MediaEntry` is in `Media.kt` (do not change it).
- `Res.string.entry_chapter_short` is `Ch. %1$s` (strings_terms.xml); `entryNumberText(n)` (Entries.kt, internal) prints 3.0 as "3".
- Existing History UI tests: `ComicPortraitTest` renders `HistorySection(lib, {}, 800.dp, SectionBar("History", null))` inside `TestHost(lib, shell = testShell(expanded = true))` after `db.history().upsert(...)` and `lib.setDensity(LayoutScreen.HISTORY, FeedDensity.AUTO)`; copy that setup. It must keep passing (one comic + one video: no run).

### 1. Tests first (red)
`sharedLogic/src/commonTest/kotlin/library/HistoryRunsTest.kt` against:
```kotlin
/** One row of History (#252): one entry, or a run of chapters of one comic read one after another. */
public sealed interface HistoryRow {
    /** The newest entry: what the row opens and whose progress it shows. */
    public val latest: HistoryEntry
    public data class Single(val entry: HistoryEntry) : HistoryRow
    /** Two or more comic chapters of one series on one source, adjacent in time, newest first. */
    public data class Run(val entries: List<HistoryEntry>) : HistoryRow
}
/** [rows] (newest first, one day) with each stretch of adjacent comic rows of the same source and series made one [HistoryRow.Run]; everything else stays a [HistoryRow.Single], in order. */
public fun collapseRuns(rows: List<HistoryEntry>): List<HistoryRow>
```
Tests: `adjacentChaptersOfOneComicAreOneRun` (3 chapters -> one Run of 3, `latest` is the newest); `aLoneChapterStaysSingle`; `interleavedSeriesSplitRuns` (A1, B1, A2 -> three Singles; A1, A2, B1, B2 -> two Runs); `otherSourcesSplitRuns` (same seriesId on two sources); `nonComicRowsAreUntouched` (videos with an `EntryRef` of one series stay Singles; a video between two chapters splits them); `runsAcrossDaysStaySplit` (apply `groupByDay` then `collapseRuns` per day: chapters on two days give one Run per day); `aComicRowWithoutEntryIsSingle`.
`sharedUI/src/jvmTest/kotlin/HistoryRunsUiTest.kt`:
- pure: `chapterRangesText(listOf(1.0, 2.0, 3.0)) == "1–3"`, `chapterRangesText(listOf(8.0, 5.0, 4.0, 3.0, 2.0, 1.0)) == "1–5, 8"`, `chapterRangesText(listOf(10.5, 11.0)) == "10.5–11"`, unknown numbers are ignored (an internal function in HistorySection.kt; numbers within 1.0 of each other join; uses an en dash `–`).
- compose: seed three chapters (`EntryRef("cm", "Moon Saga", null, 1, n)`, COMIC, same source, `lastWatchedAtMillis` 1, 2, 3) and one video; History shows one comic row whose text includes "Ch. 1–3" and the video row; tapping the row's expand button (content description from `history_run_expand`) shows the three chapters' own rows ("Ch. 1", "Ch. 2", "Ch. 3"); the run's overflow "Remove from history" (`history_remove`) leaves only the video in `db.history()`.

### 2. sharedLogic (green)
Add `HistoryRow` and `collapseRuns` to `History.kt` next to `groupByDay`. Membership: `type == ContentType.COMIC && entry != null`; same `source` and `entry.seriesId` as the previous row; a different row ends the run. Override `latest` in each class (`entry` / `entries.first()`).

### 3. sharedUI
- In `HistorySection.kt`, per day: `val rows = remember(dayRows) { collapseRuns(dayRows) }`; `items(rows, key = { r -> when (r) { is Single -> "${r.entry.source}/${r.entry.itemId}"; is Run -> "run/${r.latest.source}/${r.latest.entry!!.seriesId}/${r.latest.itemId}" } })`.
- A `Single` draws exactly what it draws today.
- A `Run` draws one `MediaEntry` for `latest` (its cover, page progress, `onPlay(latest.toPlayItem())` = Continue) with `beside` facts: the run label `stringResource(Res.string.entry_chapter_short, chapterRangesText(numbers))`, plus " · " + `pluralStringResource(Res.plurals.history_run_count, n, n)` when the numbers are not one contiguous range, then the latest chapter's "page / count" fact as `chapterFacts` does; `meta` is the series title. Its actions: "Remove from history" removes every entry of the run (`entries.forEach { library.removeFromHistory(it.source, it.itemId) }` in one `scope.launch`), plus an "expand"/"collapse" action (`ItemAction` with `Icons.Default.ExpandMore`/`ExpandLess`, text `history_run_expand`/`history_run_collapse`) — if `MediaEntry`'s `primary: ItemAction?` draws a trailing button, use `primary` for expand so it is one tap.
- Expanded runs: `var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }` keyed by the run key; when expanded, the run's entries follow it as ordinary single rows (same code path as `Single`).
- Strings (`strings_history.xml`): `<plurals name="history_run_count"><item quantity="one">%1$d chapter</item><item quantity="other">%1$d chapters</item></plurals>`, `history_run_expand` "Show chapters", `history_run_collapse` "Hide chapters". pt: "%1$d capítulo"/"%1$d capítulos", "Mostrar capítulos", "Ocultar capítulos"; zh: "%1$d 章" (one and other), "显示章节", "隐藏章节". Check how other files declare plurals (e.g. `reader_missing` in strings_reader.xml) and follow it.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*HistoryRunsTest*' --tests '*HistoryTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*HistoryRunsUiTest*' --tests '*ComicPortraitTest*' --tests '*AppBarTest*' --tests '*StringResourcesTest*'
```

## Risks
- `MediaEntry` merges its semantics; find text with `useUnmergedTree = true` or `hasText(..., substring = true)` as `ComicPortraitTest` does.
- The search filter (`query`) runs before collapsing, so a search shows runs of what matched; that is fine.
- Keys must stay unique in the grid: a chapter shown both inside an expanded run and on its own never happens, since expanded rows replace nothing else.
