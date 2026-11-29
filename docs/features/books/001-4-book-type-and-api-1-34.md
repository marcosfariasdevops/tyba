---
id: 001.4
title: "#324 core: ContentType.BOOK, extension API 1.34.0 book(itemId), traits, progress and opening"
wave: 001
depends_on: []
---

## Goal
Add the book content type and extension API 1.34.0, and the core answers every caller asks: what a book can do, how its progress reads, and how it opens. Then keep every module compiling. ADR 0122 (`docs/adr/0122-books-and-the-epub-reader.md`, sections "The book model", "API 1.34.0" and "Progress and position") is the spec. It may land in this wave, and this plan restates what you need.

## Scope
In scope:
- **`extension-api`:**
  - `ContentType.BOOK`;
  - the `BookContent` data class;
  - `defaultSectionTerm` and `defaultEntryTerm` for BOOK (volume, chapter);
  - `API_VERSION = "1.34.0"`.
- **`Compat.kt`:** `book` in `types` or in a source's `types` needs `minApi >= 1.34.0`.
- **`Runtime.kt`:**
  - `hasBook()`, true only when `minApi >= 1.34.0` and the bundle implements `book`;
  - `book(itemId)`, which validates exactly one of `epub`/`html`.
- **Harness:** the `book` call.
- **`ItemTraits.kt`:**
  - a BOOK row;
  - a new `measure` (TIME, PAGES, TEXT);
  - `readable` (opens in a reader: comic or book);
  - `portraitArt` (comic or book);
  - `OpensIn.BOOK`;
  - `hasDuration`/`seeksByTime` from `measure`.
- **`Progress.kt`:** `TextProgress`, `Progress.resumeOffset`, `Progress.percent`, and `HistoryEntry.textOffset`/`textLength` accessors in `Entities.kt`.
- **`Opening.kt`:** `Opening.ReadBook`.
- **`PlayerUi.kt`:** `readingBook` state and the `ReadBook` branch. The screen comes in plan 004.1.
- **Every exhaustive `when` over `ContentType`** gets a BOOK branch: `Tracking.kt` (score scale `tracking.scoreScale.book`, STARS_5, plus `ScoreScaleTypes`), `TrackerPush.kt` (books are not pushed), `TrackingSection.kt`, `TypeArt.kt`, `BrowseCatalogUi.kt`, `FeedScreen.kt`, `Media.kt`.
- `BROWSE_TYPE_ORDER` gets BOOK last.
- The Settings row for the book score scale.
- Strings in English, Portuguese and Chinese.
- Tests, and the version bumps in the existing API tests.

Out of scope:
- loading or rendering books;
- the `paged` call-site audit (plan 002.4);
- downloads (003.2).

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Compat.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Runtime.kt` (two new functions near `hasPages`/`pages`)
- `sharedLogic/src/commonMain/kotlin/library/ItemTraits.kt`
- `sharedLogic/src/commonMain/kotlin/library/Progress.kt`
- `sharedLogic/src/commonMain/kotlin/library/Entities.kt` (two accessors on `HistoryEntry` only)
- `sharedLogic/src/commonMain/kotlin/library/Opening.kt`
- `sharedLogic/src/commonMain/kotlin/library/BrowseTypes.kt` (`BROWSE_TYPE_ORDER` only)
- `sharedLogic/src/commonMain/kotlin/library/Tracking.kt` (`ScoreScaleTypes`, `scoreScalePref`)
- `sharedLogic/src/commonMain/kotlin/trackers/TrackerPush.kt` (the `when (work.type)`)
- `harness/src/main/kotlin/Harness.kt` (`invoke`)
- `sharedUI/src/commonMain/kotlin/player/PlayerUi.kt`
- `sharedUI/src/commonMain/kotlin/TrackingSection.kt`, `TypeArt.kt`, `BrowseCatalogUi.kt`, `FeedScreen.kt`, `Media.kt` (BOOK branches only)
- `sharedUI/src/commonMain/kotlin/Setting.kt` (one `trackingScaleBook` entry), `sharedUI/src/commonMain/kotlin/PlaybackSettings.kt` (one `ChoiceRow`)
- `sharedUI/src/commonMain/composeResources/values/strings.xml`, `strings_browse_shelves.xml`, `strings_tracking.xml`, and the same three files under `values-pt/` and `values-zh/`
- `sharedLogic/src/commonTest/kotlin/extension/ApiV34Test.kt` (new)
- `sharedLogic/src/commonTest/kotlin/extension/ApiV16Test.kt` … `ApiV33Test.kt` and `ChatTest.kt` (version literals only)
- `sharedLogic/src/commonTest/kotlin/extension/ContentTypeTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/ItemTraitsTest.kt`, `ProgressTest.kt`, `OpeningTest.kt`, `ScoreScaleTest.kt` (if it lists types by hand), `PrefRegistry.kt` (only if needed, see Risks)
- `harness/src/test/kotlin/HarnessTest.kt` (one new test)
- `sharedUI/src/jvmTest/kotlin/ReaderRoutingTest.kt` (one new test)

## Steps
1. **API (`Api.kt`).**
   - Set `API_VERSION = "1.34.0"`.
   - Extend the KDoc of `ContentType`: "[BOOK] (API 1.34.0, serialized `book`) is a work of reflowable text (ADR 0122)". Add `BOOK` last to the enum.
   - In `defaultSectionTerm()` add `ContentType.COMIC, ContentType.BOOK -> SectionTerm.VOLUME`, and in `defaultEntryTerm()` add `ContentType.COMIC, ContentType.BOOK -> EntryTerm.CHAPTER`.
   - Add the class:
     ```kotlin
     /**
      * What `book(itemId)` returns (API 1.34.0), exactly one of two shapes: [epub], an http(s) URL of an EPUB file holding the whole entry, or
      * [html], the entry's text as an HTML or XHTML fragment whose relative links and images resolve against [baseUrl]. [headers] go with the
      * EPUB request and every image request of the entry.
      */
     @Serializable
     public data class BookContent(val epub: String? = null, val html: String? = null, val baseUrl: String? = null, val headers: Map<String, String> = emptyMap())
     ```
2. **Compat (`Compat.kt`, `requireLoadable`).** After the 1.31.0 `types` check, add: if `ContentType.BOOK in m.types || m.sources.any { ContentType.BOOK in it.types.orEmpty() }` and `semver(m.minApi) < semver("1.34.0")`, then throw `ExtensionRejected("${m.id} lists book but targets API ${m.minApi}; book needs 1.34.0")`.
3. **Runtime (`Runtime.kt`).** Next to `hasPages`, add:
   ```kotlin
   // why: ADR 0122, a bundle written for an older API that exports a function named book is never asked for one
   public suspend fun hasBook(): Boolean = semver(manifest.minApi) >= semver("1.34.0") && implements("book")
   /** The entry's text (API 1.34.0): an EPUB URL or an HTML fragment, exactly one; anything else is refused. */
   public suspend fun book(itemId: String): BookContent = call<BookContent>("book", JsonPrimitive(itemId)).also {
       if ((it.epub == null) == (it.html == null)) throw ExtensionRejected("${manifest.id}.book: return exactly one of epub or html")
       if (it.epub != null && !it.epub.startsWith("https://") && !it.epub.startsWith("http://")) throw ExtensionRejected("${manifest.id}.book: epub is not an http(s) URL")
   }
   ```
   `semver` and `compareTo` are `internal` in `Compat.kt`, in the same package. Use whatever comparison style that file uses.
4. **Harness (`Harness.kt`).** Add `"book" -> json.encodeToJsonElement(book(arg(0)))` next to `"pages"`.
5. **Traits (`ItemTraits.kt`).**
   - Add `public enum class Measure { TIME, PAGES, TEXT }` (KDoc: what a history row's position and duration hold).
   - Replace `paged: Boolean` in `Traits` with `measure: Measure` and add `portraitArt: Boolean`. Rows:
     - VIDEO, LIVE, PODCAST, MUSIC: TIME, no portrait.
     - COMIC: PAGES, portrait.
     - BOOK: `resumes = true, measure = TEXT, downloadable = true, archivable = false, squareArt = false, portraitArt = true`.
   - Public API:
     - `paged` (`measure == PAGES`; KDoc unchanged in meaning: position is a page index);
     - `public val ContentType.measure`;
     - `hasDuration = measure == TIME`;
     - `seeksByTime = resumes && measure == TIME`;
     - `public val ContentType.readable: Boolean get() = opensIn != OpensIn.PLAYER`, documented as "read in a reader rather than played: comics and books; never queued, no audio-only";
     - `public val ContentType.portraitArt`;
     - `shelved` includes BOOK.
   - `OpensIn` gains `BOOK`: `opensIn` = READER for PAGES, BOOK for TEXT, else PLAYER.
6. **Progress (`Progress.kt`).**
   - Add to the `Progress` interface `public val resumeOffset: Int` ("the text offset to open a book on, 0 when finished or not a book") and `public val percent: Int?` ("0..100 for a book read part way, null otherwise").
   - Implement both as `0`/`null` in `TimeProgress` and `PageProgress`.
   - Add `private class TextProgress(offset: Long, length: Long?, flag: Boolean)`:
     - `finished = flag || reached(BOOK, offset, length)`;
     - `fraction = 1f` when finished, else `offset / length` coerced to 0..1 when `length > 0`, else null;
     - `resumeMillis = 0`;
     - `resumePage = 0`;
     - `pageLabel = null`;
     - `resumeOffset = if (finished) 0 else offset.toInt().coerceAtLeast(0)`;
     - `percent = (fraction * 100).toInt()` when not finished and the fraction is known.
   - `Progress.of` dispatches on `type.measure`. `reached` for TEXT returns `durationMillis != null && durationMillis > 0 && positionMillis >= durationMillis * FINISHED_FRACTION`.
   - Update the class KDoc: "text offset and text length for a book (ADR 0122)".
7. **Accessors (`Entities.kt`, in `HistoryEntry` next to `pageIndex`).** `val textOffset: Int get() = positionMillis.toInt()` and `val textLength: Int? get() = durationMillis?.toInt()`, with KDoc naming ADR 0122.
8. **Opening (`Opening.kt`).** Add `public data object ReadBook : Opening` ("The book reader opens the entry at its saved offset (ADR 0122)"), and the case `item.type.opensIn == OpensIn.BOOK -> ReadBook` before `Play`.
9. **PlayerUi (`PlayerUi.kt`).** Add `var readingBook by mutableStateOf<PlayItem?>(null)` with the KDoc "The book entry open in the book reader, which covers the app while it is set (ADR 0122)". Add the branch `Opening.ReadBook -> { expanded = false; controller.engine.pause(); reading = null; readingBook = item }`. Also set `readingBook = null` in the `Read` branch, so only one reader is ever open. Nothing draws it yet; plan 004.1 adds the screen and its overlay.
10. **Exhaustive `when`s:**
    - `Tracking.kt`: `ContentType.BOOK -> enumPref("tracking.scoreScale.book", PrefScope.SYNCED, ScoreScale.STARS_5)`, and add BOOK to `ScoreScaleTypes`.
    - `TrackerPush.kt`: `ContentType.MUSIC, ContentType.PODCAST, ContentType.BOOK -> return@mapNotNull null`.
    - `TrackingSection.kt`: `TrackStatus.label` gets `ContentType.COMIC, ContentType.BOOK ->` (Reading terms), and `kindLabel` gets `ContentType.BOOK -> Res.string.tracking_type_books`.
    - `TypeArt.kt`, `BrowseCatalogUi.typeIcon` and `Media.kt` (the fallback icon): `ContentType.BOOK -> Icons.Default.AutoStories` from material-icons-extended, which `:sharedUI` already depends on.
    - `BrowseCatalogUi.browseTypeName`: `ContentType.BOOK -> Res.string.browse_type_book`.
    - `BrowseCatalogUi` card width (`ContentType.COMIC, ContentType.MUSIC ->`): add BOOK.
    - `FeedScreen.kt` (line ~154): `ContentType.BOOK -> Res.string.type_book`.
    - `Media.kt` line ~377 already has `else ->`. Check that it compiles.
    - Search the three modules for any other `when` that stops compiling: `tyba-gradle :sharedUI:compileKotlinJvm :desktopApp:compileKotlin`.
11. **Settings row.** In `Setting.kt`, after `trackingScaleComic`, add `val trackingScaleBook = add(SettingsSection.HISTORY, Res.string.tracking_scale_book, pref = scoreScalePref(ContentType.BOOK))`. In `PlaybackSettings.kt`, after the comic row, add `ChoiceRow(Setting.trackingScaleBook, library, scales)`.
12. **Strings.** Add each key with the same name in `values/`, `values-pt/` and `values-zh/`:
    - `type_book` in `strings.xml`: Book / Livro / 图书.
    - `browse_type_book` in `strings_browse_shelves.xml`: Books / Livros / 图书.
    - In `strings_tracking.xml`:
      - `tracking_type_books`: Books / Livros / 图书;
      - `tracking_scale_book`: Books / Livros / 图书.
13. **Tests.**
    - **Version literals.** Every `assertEquals("1.33.0", API_VERSION)` becomes `"1.34.0"` (ApiV28–ApiV33). Every `requireLoadable(manifest(minApi = "1.34.0"))` that expects a failure becomes `"1.35.0"` (ApiV16–ApiV33, ChatTest). Use `grep -rln '1\.34\.0\|"1.33.0", API_VERSION' sharedLogic/src/commonTest/kotlin/extension` to find them. Do not change the `minApi = "1.33.0"` manifest values in `ApiV33Test` or in the harness tests.
    - **`ApiV34Test` (new).** Use `manifest(...)` and `ExtensionRuntime.load` as `ApiV26Test` does:
      - `minApi`: 1.34.0 loads, and 1.35.0 is refused;
      - `"book"` round-trips through `ContentType`;
      - a manifest with `types = listOf(BOOK)` at minApi 1.33.0 is refused, and at 1.34.0 loads;
      - the same for a `SourceSpec.types`;
      - `book()` returns the EPUB shape, and the HTML shape with `baseUrl` and `headers`;
      - both shapes or neither is refused;
      - a non-http epub URL is refused;
      - `hasBook()` is false for a bundle without `book`, and false for a bundle that exports `book` under a 1.33.0 manifest;
      - `Series(type = BOOK)` terms are volume and chapter.
    - **`ContentTypeTest`:** `readsEveryKnownType` also reads `book`.
    - **`ItemTraitsTest`:** add `measure`, `readable` and `portraitArt` to `Row`. Add the BOOK row `Row(resumes = true, paged = false, hasDuration = false, seeksByTime = false, downloadable = true, archivable = false, squareArt = false, opensIn = OpensIn.BOOK, …)`, and update the other rows.
    - **`ProgressTest`** for a book:
      - a fraction and percent part way;
      - finished at 95% and by the flag;
      - `resumeOffset` 0 when finished;
      - `pageLabel` null;
      - `resumeMillis` 0.
    - **`OpeningTest`:** a BOOK item opens `ReadBook`, a book series card still opens `SeriesPage`, and an unavailable book is `Unavailable`.
    - **`HarnessTest`:** one test that records a `book` call from a tiny bundle (see the existing tests for `record`/`replay`).
    - **`ReaderRoutingTest`:** a BOOK item sets `readingBook`, leaves `reading` null, pauses the engine, and hands nothing to the player.
14. Run `tyba-gradle spotlessApply`, then commit in two steps: `feat(extension-api): 1.34.0 book type and book(itemId)`, then `feat(book): book traits, text progress and opening`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*ApiV16Test' --tests '*ApiV17Test' --tests '*ApiV18Test' --tests '*ApiV19Test' --tests '*ApiV20Test' --tests '*ApiV21Test' --tests '*ApiV22Test' --tests '*ApiV23Test' --tests '*ApiV24Test' --tests '*ApiV25Test' --tests '*ApiV26Test' --tests '*ApiV27Test' --tests '*ApiV28Test' --tests '*ApiV29Test' --tests '*ApiV30Test' --tests '*ApiV31Test' --tests '*ApiV32Test' --tests '*ApiV33Test' --tests '*ApiV34Test' --tests '*ChatTest' --tests '*ContentTypeTest'
tyba-gradle :sharedLogic:jvmTest --tests '*ItemTraitsTest' --tests '*ProgressTest' --tests '*OpeningTest' --tests '*ScoreScaleTest' --tests '*BrowseTypesTest' --tests '*PrefTest' --tests '*HistoryTest'
tyba-gradle :harness:test --tests '*HarnessTest' --tests '*SettingsArgsTest'
tyba-gradle :sharedUI:jvmTest --tests '*ReaderRoutingTest' --tests '*StringResourcesTest' --tests '*ScoreScaleUiTest' --tests '*SettingsCataloguePrefTest'
tyba-gradle :desktopApp:compileKotlin
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :extension-api:detekt :extension-api:detektMainJvm
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :harness:detektMain :harness:detektTest
tyba-gradle :sharedUI:lintAndroidMain
grep -q 'API_VERSION: String = "1.34.0"' extension-api/src/commonMain/kotlin/Api.kt
! grep -rq 'assertEquals("1.33.0", API_VERSION)' sharedLogic/src/commonTest/kotlin/extension
```

## Risks
- **`paged` keeps its meaning.** It means "position is a page index". A book is not paged. Several callers use `paged` to mean "read, not played" (`ItemActions`, `Bookmarks`, `DownloadManager`, `Offline.kt`, the download grouping in `download/Series.kt`, `DownloadsSection`, `Media.kt`, `HistorySection`). Plans 002.1, 002.2, 002.4 and 003.2 switch them to `readable`. Do not edit those call sites here, except where compilation forces it.
- **`PrefTest.everyDeclaredPrefIsListedAndScoped`.** `scoreScalePref` is a registered family (`TrackingKt.scoreScalePref` in `PrefRegistry.kt`), so a new key it returns needs no new entry. Run `PrefTest`. If it complains, add `scoreScalePref(ContentType.BOOK)` to `AllPrefs`.
- **`ScoreScaleTest`** may list the types by hand. It iterates `ScoreScaleTypes`, so it should pass unchanged; fix it only if it fails.
- **Lint (warnings as errors).** Every new string must be used. `tracking_scale_book` is used by step 11, `browse_type_book` by `browseTypeName`, `type_book` by `FeedScreen`, and `tracking_type_books` by `kindLabel`.
- **Older peers.** A device on an older version receives `type = "BOOK"` rows through sync. ADR 0122 records this as a known consequence. Do not try to fix it here.
- **`RuntimeTest.hungCallsTimeOut` fails locally.** Do not run `*RuntimeTest`.
- **Siblings.** 001.2 and 001.3 only add files under `sharedLogic/.../book/`, `testing/` and `FuzzTests.kt`, and 001.1 adds docs. None of them touches your files.
