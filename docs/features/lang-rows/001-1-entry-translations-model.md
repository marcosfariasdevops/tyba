---
id: 001.1
title: Group a work's translations into one entry per chapter or episode (sharedLogic) and ADR 0119
wave: 001
depends_on: []
---

## Goal
This is the logic half of issue #388, "one row per chapter with every language's flag". The series shelf gets a model where all translations of one entry (same section and number, any language or scanlation group) form one `EntryTranslations`. The translation a tap opens comes first. Grouping runs over all loaded chapters of a volume, whatever their page or position, so a translation that arrives on a later page joins its entry's row. The plan also keeps selection per entry, counts volumes per entry, keeps blocks from splitting an entry, and records the decision as ADR 0119. No UI changes here; plan 002.1 builds the rows on top of this.

## Scope
In scope:
- A new pure function that groups `List<Item>` into `List<EntryTranslations>` using the language order (ADR 0116), plus unit tests.
- `SeriesShelf` / `ShelfVolume` / `ShelfState`:
  - each volume exposes its `entries`;
  - the shelf follows the work's language order live;
  - a new `toggle(entry)` selects or unselects every translation of an entry;
  - `selectedEntries` counts picked rows;
  - volume counts and finished counts are per entry;
  - `first` (what Read starts with when nothing continues) follows the language order.
- `volumesOf` blocks: chunks of `blockSize` entries, not items, so translations of one chapter never fall in two blocks.
- ADR 0119, plus a Status-line amendment in ADRs 0089, 0114 and 0116.

Out of scope:
- Any `sharedUI` change: rows, menu, strings and the selection bar count (plan 002.1).
- `docs/adr/README.md`: do not touch it (plan 003.1 regenerates it).
- The reader's next/previous chapter and Continue (`nextEntry`, `seriesContinue`).
- `toDownload` (Download volume keeps queueing every translation, as today).
- `List<Item>.inLanguageOrder` and its callers in `Series.kt`: keep them. They still order the cached and fetched pages for other callers.
- No API change, no `minApi` bump, no DB migration.

## Files
- `sharedLogic/src/commonMain/kotlin/library/EntryTranslations.kt` (new)
- `sharedLogic/src/commonMain/kotlin/library/WorkLanguages.kt` (extract the language rank; `languageOrder` takes the series' languages)
- `sharedLogic/src/commonMain/kotlin/library/SeriesShelf.kt`
- `sharedLogic/src/commonMain/kotlin/library/Volumes.kt` (`volumesOf`, block branch only)
- `sharedLogic/src/commonTest/kotlin/library/EntryTranslationsTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/library/SeriesShelfTest.kt` (add tests)
- `sharedLogic/src/commonTest/kotlin/library/VolumesTest.kt` (add tests)
- `docs/adr/0119-one-row-per-entry.md` (new)
- `docs/adr/0089-per-work-reading-languages.md`, `docs/adr/0114-every-work-is-a-shelf-grouped-by-presets.md`, `docs/adr/0116-reading-languages-are-ordered.md` (Status line only)

## Steps
In a worktree, export `ANDROID_HOME=$HOME/.local/opt/android-sdk` before running Gradle (the worktree has no `local.properties`).

1. **`WorkLanguages.kt`.**
   - Extract the local `rank` of `inLanguageOrder` into `internal fun languageRank(language: String?, languages: List<String>): Int`. It returns the index of the first tag in `languages` with `languageCovers(tag, language)`. A null language, or one not in the list, returns `languages.size`.
   - Make `inLanguageOrder` use it. Its behaviour must stay the same (`TranslationOrderTest` must still pass unchanged).
   - Change `languageOrder` to `internal suspend fun Library.languageOrder(source: String, seriesId: String, seriesLanguages: List<String>? = null): List<String>` and forward `seriesLanguages` to `workLanguages(source, seriesId, seriesLanguages)`. The existing callers in `Series.kt` keep compiling through the default.
2. **`EntryTranslations.kt` (new, package `io.gitlab.marcosfariasdev.tyba.sharedlogic.library`).**
   ```kotlin
   /** One entry of a work as one row (ADR 0119): every translation of it, the one a tap opens first. */
   public data class EntryTranslations(val key: String, val translations: List<Item>) {
       init { require(translations.isNotEmpty()) }
       /** The translation a tap opens; its read, progress and download state are the row's. */
       val shown: Item get() = translations.first()
       val itemIds: List<String> get() = translations.map { it.id }
       /** The translations' language tags, in translation order, once each (case-insensitive), blanks and nulls left out. */
       val languages: List<String> get() = translations.mapNotNull { it.language?.takeIf(String::isNotBlank) }.distinctBy { it.lowercase() }
   }
   ```
   Add `public fun List<Item>.byEntry(languages: List<String>): List<EntryTranslations>`:
   - Walk the list once into a `LinkedHashMap<String, MutableList<Item>>`.
   - The key is `"entry:${e.sectionId}:${e.number}"` when `item.entry?.number != null`, else `"item:${item.id}"`. So an entry without a number is never grouped.
   - Each group sits where its first member appears. A later item with the same key joins that group wherever it is in the list, so adjacency and pages do not matter.
   - Within a group, `distinctBy { it.id }`, then `sortedBy { languageRank(it.language, languages) }`. The sort is stable, so with several groups for one language, or no language matching, the source's order wins.
   - KDoc it in the repo's style (one sentence on what, the why in a `// why:` only if needed).
3. **`SeriesShelf.kt`.**
   - Add `val languages: List<String> = emptyList()` to `Raw`.
   - In `init`, collect `combine(library.pref(workLanguagesPref(source, series.id)), library.pref(ReadingLanguagesPref)) { _, _ -> library.languageOrder(source, series.id, series.languages) }.distinctUntilChanged()` into `raw.update { it.copy(languages = o) }`. Imports: `kotlinx.coroutines.flow.combine`, and `ReadingLanguagesPref` and `workLanguagesPref` from `...sharedlogic.extension`.
   - `ShelfVolume`: add a last constructor parameter `val entries: List<EntryTranslations>`, with KDoc: "Its chapters as rows: the translations of one entry together, over every page loaded so far (ADR 0119)." In `shelfVolume`, compute `val entries = chapters.byEntry(r.languages)` and pass it.
   - `ShelfVolume.count`: use `entries.size` where it used `chapters.size` (complete source volume) or `v.itemIds.size` (other kinds). An incomplete source volume keeps `section?.entryCount`.
   - `finished` and `started` for non-source volumes: count over `entries` using `r.progress[e.shown.id]`. `finished` = entries whose shown translation has `finished == true`; `started` = any shown translation with `finished == false`. A source volume keeps `r.reads`, but coerce `finished` to at most `count` when `count` is not null.
   - `ShelfState`: add a computed `val selectedEntries: Int get()`. It counts the entries of `open` that have any id in `selected` (convert `selected` to a set inside), 0 when `open` is null. KDoc: "Rows picked: an entry counts once however many of its translations are selected."
   - `SeriesShelf`: add `public fun toggle(entry: EntryTranslations)`.
     - Do nothing when `!selectable`.
     - When any of `entry.itemIds` is in `selected`, remove all of them; else append the missing ones in translation order.
     - Keep `toggle(itemId: String)` as it is (tests and other callers use it).
   - `shelfOf`: `first` becomes the first openable translation in language order. Take the first section's page items when present, else `walked`. Then `items.byEntry(r.languages).firstNotNullOfOrNull { e -> e.translations.firstOrNull { it.openable } }`. Keep the same fallback order as today.
4. **`Volumes.kt`, block branch of `volumesOf` only.** Keep `sorted` as it is. Then group consecutive items of `sorted` by the same key as `byEntry` (`entry:<sectionId>:<number>` when the number is not null, else one group per item). `chunked(blockSize.coerceAtLeast(1))` the groups and flatten each chunk's ids. A block then holds `blockSize` entries, and a chapter's translations stay in one block. Update the function's KDoc ("blocks of [blockSize] entries; translations of one entry stay together, ADR 0119"). Leave the custom, numbered and source branches unchanged.
5. **`EntryTranslationsTest` (new, `sharedLogic/src/commonTest/kotlin/library`).** Pure `kotlin.test`, with an item builder like `TranslationOrderTest.row`. Cases:
   - (a) `ja`, `en`, `pt-br` of chapter 1 and the same of chapter 2, with order `["pt","en","ja"]`: two entries, shown `pt-br`, translations `pt-br,en,ja`, and entry order kept.
   - (b) Translations not adjacent, `[1ja, 2ja, 1en]`: entry 1 groups `1ja,1en`, stays first, and shows `en` first with order `["en","ja"]`.
   - (c) No language in the order: the shown one is the first the source listed.
   - (d) Two groups in one language: the first listed is shown.
   - (e) Items with `entry == null` or `number == null` each stay alone, in place.
   - (f) The same number in two different `sectionId`s gives two entries.
   - (g) `languages` is distinct case-insensitively and skips null.
   - (h) A duplicated item id inside one entry appears once.
   - (i) Keys are unique.
6. **`SeriesShelfTest` (add tests).** Add a JS builder `translationsCode()` in the style of `sectionsCode()`. Two sections `v1` and `v2`. Section `v1` pages by cursor:
   - page 1: `c1-ja`, `c1-en`, `c2-ja`;
   - page 2: `c2-en`, `c2-pt` (`language: "pt-br"`).

   Each item carries an `entry` with `sectionId: "v1"`, `number` 1 or 2 and a `language`. Section `v2` has `c3-en`. Before making the shelf, set `lib.set(ReadingLanguagesPref, "pt,en,ja")`, so the host filter keeps all three languages. Tests:
   - `translationsOfAChapterAreOneEntryInTheLanguageOrder`: after the first page, `open.entries` has 2 entries. Entry 1 shows `c1-en`.
   - `aLaterPageJoinsTheEntryAlreadyShown`: after `shelf.more("v1")`, entries stay 2. Entry 2's translations are `c2-pt, c2-en, c2-ja` and it shows `c2-pt`.
   - `togglingAnEntrySelectsEveryTranslation`: selectable shelf. `toggle(entry2)` gives `selected` with all three ids and `selectedEntries == 1`; toggling again empties it.
   - `changingTheOrderReordersTheRows`: `lib.set(ReadingLanguagesPref, "ja,en,pt")`. Entry 1 then shows `c1-ja`. Wait with `until { ... }`.
   - `countAndReadsArePerEntry`: on a single-section translated work, so it walks into blocks with default block size, `count == 2` for two chapters with 3 translations each. `history("c1-pt", true)` (adapt the `history` helper's section) gives `finished == 1`.
   - `readStartsWithTheFirstLanguage`: `ShelfState.first?.id` is the pt translation of chapter 1.

   Use the existing `run`, `until` and `TestThreads` pattern. Use no mocks: fake sources are JS bundles, as in the file.
7. **`VolumesTest` (add tests).** Pure tests:
   - `blocksCountEntriesNotTranslations`: 3 chapters × 2 languages (6 items, numbers 1 to 3) with `blockSize` 2 give `block:1` holding the 4 ids of chapters 1 and 2, and `block:2` the 2 of chapter 3.
   - `chaptersWithoutANumberAreOneEntryEach`.

   Extend the `chapter(...)` helper with an optional `language` parameter (default null), so existing calls are unchanged.
8. **ADR 0119** `docs/adr/0119-one-row-per-entry.md`:
   - Title `# 0119: One row per entry, with every translation's flag`.
   - Status line: `Status: accepted, 2026-11-29. Amends [0089](0089-per-work-reading-languages.md), [0114](0114-every-work-is-a-shelf-grouped-by-presets.md) and [0116](0116-reading-languages-are-ordered.md). Issue #388.`
   - Context: duplicate translations sat side by side as rows (0089), sorted only within a page (0116), and a run spanning two pages stayed split.
   - Decision bullets:
     - A shelf's chapters and episodes are grouped per entry (same section and number) over every loaded chapter of the volume, whatever the page or position. A later page's translation joins the row already shown. An entry without a number is never grouped.
     - A tap opens the first translation in the work's language order. If none matches, or several groups share a language, the first the source listed wins.
     - The row's read check, progress and downloaded badge are the opened translation's. Read and download state stay per translation.
     - The row shows every language's flag (0115), the first few and "+N" when they overflow. A single-translation entry looks as before.
     - The item menu (right-click or long-press where the row does not start a selection, and the row's overflow button) lists every translation (flag, language, group, read mark) to open it. Its other actions act on the translation a tap opens.
     - Selecting a row selects every translation (Move to volume, New volume).
     - Blocks hold N entries, not N items. Volume counts are per entry.
     - Read with nothing to continue starts the first openable translation in the order.
     - The pages and cache keep the source order. `inLanguageOrder` stays for other callers.
   - Alternatives:
     - Hiding the other languages behind the work's pick: loses translations the user wants to see.
     - Grouping in the cache: the cache stays the source's.
   - Consequences:
     - A translation placed by hand in an own volume, or with another volume number, can still split a row across volumes.
     - Download volume still queues every translation.

   Use no backticked paths that do not exist (`scripts/check/docs.sh`). In 0089, 0114 and 0116, append to the Status line only, in the existing style: ` Amended by [0119](0119-one-row-per-entry.md): one row per entry.` In 0089 and 0116, merge it into the existing "Amended by" sentence the same way 0115 and 0116 were added. Do not regenerate `docs/adr/README.md`.
9. Run `./gradlew spotlessApply`. Commit per step with Conventional Commits headers, for example:
   - `feat(series): group translations into one entry per chapter`
   - `feat(series): shelf rows, selection and counts per entry`
   - `fix(series): blocks count entries, not translations`
   - `docs(adr): 0119 one row per entry`

   The hook adds `Refs #388`. Do not write `Closes #388` here.

## Acceptance
```sh
./gradlew :sharedLogic:jvmTest --tests '*EntryTranslationsTest' --tests '*TranslationOrderTest' --tests '*SeriesShelfTest' --tests '*VolumesTest' --tests '*WorkLanguagesTest' --tests '*SeriesSectionsTest'
./gradlew :testing:jvmTest --tests '*ArchitectureTest'
./gradlew spotlessCheck
./gradlew :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
test -f docs/adr/0119-one-row-per-entry.md
grep -q '0119' docs/adr/0089-per-work-reading-languages.md
grep -q '0119' docs/adr/0114-every-work-is-a-shelf-grouped-by-presets.md
grep -q '0119' docs/adr/0116-reading-languages-are-ordered.md
grep -q 'fun List<Item>.byEntry' sharedLogic/src/commonMain/kotlin/library/EntryTranslations.kt
git diff --quiet origin/feat/430-lang-rows -- docs/adr/README.md sharedUI
```

## Risks
- The host filter (`ContentFilter.keeps`) drops entries in languages outside the reading list. Test fixtures must set `ReadingLanguagesPref` to cover every language they use (for example `"pt,en,ja"`), or the `ja` rows vanish.
- `Raw.languages` starts empty, so the first frames group in source order. Tests must wait with `until { ... }` for the shown translation, not assert on the first state.
- `shelfOf` runs on every `raw` update. `byEntry` is O(n) with one map, so do not sort the whole list.
- Item ids must stay unique as LazyGrid keys downstream. `EntryTranslations.key` is unique by construction; keep the `entry:` and `item:` prefixes.
- Changing `ShelfVolume`'s constructor: it is only built in `shelfVolume`. Grep for `ShelfVolume(` to confirm.
- Detekt (potential-bugs, coroutines): the new `combine` collector runs in the shelf's `scope` like the others. Do not add a dispatcher.
- Not touching `sharedUI` here keeps the tree compiling: `entries` is additive and `toggle(String)` stays.
