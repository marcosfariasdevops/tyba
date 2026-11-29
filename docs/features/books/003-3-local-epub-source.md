---
id: 003.3
title: "#324 logic: the On this device source: import an EPUB copy, its work and its pruning"
wave: 003
depends_on: [002.1, 002.2]
---

## Goal
The local source of ADR 0122 ("Books on this device"):
- importing a picked `.epub` copies it into `Library.booksDir` under the SHA-256 of its bytes, after checking it opens (no DRM, no fixed layout);
- the work joins the library as a tracked work;
- its series page and entry come from the file without any extension;
- the source is named "On this device";
- copies whose work left the library are deleted at start;
- "Remove from this device" deletes a copy and keeps the row.

## Scope
In scope:
- **`book/LocalBooks.kt`:** `Library.importLocalBook(input)`, `localBookSeries(hash)`, `localBookEntry(hash)`, `removeLocalCopy(hash)`, `hasLocalCopy(hash)` and `pruneLocalBooks()`.
- **`library/Series.kt`:** `seriesInfo` and `sectionEntries` answer for `LOCAL_SOURCE` without calling a source, and `followSeries` refuses it.
- **`library/ReadModels.kt`:** `sourceName` names the local source.
- **`library/Startup.kt`:** call `pruneLocalBooks()` once at start.
- **`SubscriptionsScreen.kt`:** `sourceLabel` passes the translated label.
- A new strings file.
- Tests.

Out of scope: the Library menu and file picker, and the series page states (plan 004.2).

## Files
- `sharedLogic/src/commonMain/kotlin/book/LocalBooks.kt` (new)
- `sharedLogic/src/commonMain/kotlin/library/Series.kt`
- `sharedLogic/src/commonMain/kotlin/library/ReadModels.kt` (`sourceName` only)
- `sharedLogic/src/commonMain/kotlin/library/Startup.kt` (one call)
- `sharedUI/src/commonMain/kotlin/SubscriptionsScreen.kt` (`sourceLabel` only)
- `sharedUI/src/commonMain/composeResources/values/strings_local_books.xml`, `values-pt/strings_local_books.xml`, `values-zh/strings_local_books.xml` (new)
- `sharedLogic/src/commonTest/kotlin/book/LocalBooksTest.kt` (new)

## Steps
1. **Import.**
   ```kotlin
   public data class ImportedBook(val hash: String, val title: String, val alreadyThere: Boolean)
   /**
    * Copies an EPUB into [Library.booksDir] named by the SHA-256 of its bytes, checks it opens, and adds its work to the library as a tracked
    * work (Planned) of [LOCAL_SOURCE] (ADR 0122). The app keeps no reference to where it came from. Throws [BookRejected] for DRM, fixed
    * layout or a broken file, leaving nothing behind.
    */
   public suspend fun Library.importLocalBook(input: java.io.InputStream): ImportedBook
   ```
   - Run it on `ioDispatcher`. Stream into `File(booksDir, "import-<random>.part")` through a `DigestInputStream` (SHA-256), capped at `MAX_EPUB_BYTES` (`TOO_LARGE`). Compute the lowercase hex hash.
   - Open the part with `openEpubPackage(part).use { readEpub(it) }`. On `BookRejected`, delete the part and rethrow.
   - If `localBookFile(hash)` exists, delete the part (`alreadyThere = true`). Otherwise rename the part to it.
   - Upsert the tracked work when it does not exist: `TrackedWork(source = LOCAL_SOURCE, seriesId = hash, type = ContentType.BOOK, title = doc.title, url = "", poster = null, status = TrackStatus.PLANNED, addedAtMillis = clock(), updatedAtMillis = clock())`. Use the tracking functions in `Tracking.kt` if one adds a work; otherwise use `db.tracked().upsert`.
   - Leave an existing row alone, including its status.
   - Return the title from the document.
2. **The work and its entry.**
   - `localBookSeries(hash): Series`:
     - with the file: `Series(id = hash, title, url = "", poster = null, description, creator = CreatorRef(id = "", name = authors.joinToString()) when authors exist, type = BOOK, sections = listOf(Section(id = "book", title = title, number = 1, entryCount = 1)))`;
     - without the file: build it from the tracked row's title with `sections = emptyList()`.
   - `localBookEntry(hash): Item = Item(id = hash, type = BOOK, title, url = "", entry = EntryRef(seriesId = hash, seriesTitle = title, sectionId = "book", section = 1, number = 1.0))`.
   - Expose `hasLocalCopy(hash) = localBookFile(hash).isFile`.
3. **Series paths (`library/Series.kt`).**
   - `seriesInfo`: when `source == LOCAL_SOURCE`, return `SeriesInfo(source, localBookSeries(seriesId), followed = false)` without touching the cache.
   - `sectionEntries` (and `cachedSectionEntries`): for `LOCAL_SOURCE`, return `Page(listOf(localBookEntry(seriesId)))` when the copy exists, else an empty page.
   - `followSeries`: for `LOCAL_SOURCE`, throw `IllegalArgumentException("a book on this device cannot be followed")`.
   - Check `nextEntry`/`previousEntry` (`SectionWalk`): with one entry they find nothing. No change should be needed; prove it in a test.
4. **Source name (`ReadModels.kt`).** Change the signature to `sourceName(source, extensions, rssLabel, missing = source, localLabel: String = "On this device")`, adding a branch for `LOCAL_SOURCE`. In `SubscriptionsScreen.sourceLabel`, pass `localLabel = stringResource(Res.string.local_source_name)`.
5. **Remove and prune.**
   - `removeLocalCopy(hash)` deletes `localBookFile(hash)` and any download-free cache. It keeps the tracked row and history.
   - `pruneLocalBooks()` lists `booksDir`:
     - it deletes every `*.epub` whose hash has no tracked row (`db.tracked().get(LOCAL_SOURCE, hash) == null`);
     - it deletes stale `import-*.part` files older than a day;
     - it never deletes anything outside `booksDir` or with another extension.
   - Call `pruneLocalBooks()` from `Startup.kt` where other one-off start-up work runs, after the database is ready and after sync has had no chance to run yet. Read `Startup.kt` and follow its pattern; wrap the call in the same error handling it uses.
6. **Strings (`strings_local_books.xml`).** `local_source_name`: "On this device" / "Neste dispositivo" / "本设备".
7. **Tests (`LocalBooksTest`)**, with `testLibrary()` (its `booksDir` is a temp dir) and `testEpub()` bytes as a `ByteArrayInputStream`:
   - import gives the copy named by its hash, a tracked row of type BOOK with the title, and a Planned status;
   - importing the same bytes twice gives `alreadyThere` and one row;
   - a DRM EPUB is refused, with no file left and no row;
   - a fixed-layout EPUB is refused;
   - `seriesInfo(LOCAL_SOURCE, hash)` has one section, and `sectionEntries` has one BOOK entry;
   - without the copy (deleted), `seriesInfo` still gives the title from the row and `sectionEntries` is empty;
   - `openBook(LOCAL_SOURCE, hash)` reads the copy (002.1);
   - `followSeries` refuses;
   - `nextEntry` after the entry is null;
   - `removeLocalCopy` keeps the row;
   - `pruneLocalBooks` deletes a copy whose row is gone, keeps one whose row exists, and leaves an unrelated file;
   - `sourceName(LOCAL_SOURCE, …, localLabel = "X") == "X"`.
8. Run `tyba-gradle spotlessApply`, then commit: `feat(book): open EPUB files from this device`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*LocalBooksTest' --tests '*BookLoadTest' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SeriesTest' --tests '*StartupTest' --tests '*TrackingTest'
tyba-gradle :sharedUI:jvmTest --tests '*SubscriptionsNavTest' --tests '*StringResourcesTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- **Pruning after sync.** A tracked row that a peer just deleted arrives through sync, and the copy is then pruned at the next start. That is the decision in ADR 0122. Never prune during a running sync session; starting up before sync is enough.
- **Sync of the row.** `tracked` is a synced table, so a local work appears on other devices with `source = "@device"`. Plan 004.2 shows "Not on this device" there. Make sure nothing here calls `callSource(LOCAL_SOURCE)`: `grep -rn "callSource" sharedLogic/src/commonMain` and check the tracked-work paths in `Tracking.kt` and `TrackerPush.kt` (books are skipped there by 001.4).
- **The `sourceName` signature.** It has a default for the new parameter, so other callers compile unchanged. Check them with grep.
- **Lint.** `local_source_name` is used by `sourceLabel`. Plan 004.2 adds more keys to the same file.
- **Siblings in wave 003.** 003.1 only adds sharedUI `book/` files. 003.2 edits `download/*`. Neither touches your files.
