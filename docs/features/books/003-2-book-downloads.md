---
id: 003.2
title: "#324 logic: download book entries (EPUB file or HTML chapter folder)"
wave: 003
depends_on: [002.1]
---

## Goal
Download a book entry for offline reading on the downloads queue, as comic chapters do (ADR 0122, "Downloads"; ADR 0079). An EPUB-URL entry becomes a `.epub` file at the row's path. An HTML-chapter entry becomes a folder with `chapter.html`, its images and `book.json`. The reader already reads both first (plan 002.1, `localBook`).

## Scope
In scope:
- **`DownloadManager.kt`:** a `processBook` path, and `audioOnly` ignored for readable types.
- **`download/BookFiles.kt`:** the write side (`fetchBook`).
- **`DownloadStore.kt`:** delete, move and copy guards for book files and folders.
- **`download/Series.kt`:** book rows group by series like comic rows.
- Tests.

Out of scope:
- the UI;
- archive rules (books are not archivable);
- the local source.

## Files
- `sharedLogic/src/commonMain/kotlin/download/DownloadManager.kt`
- `sharedLogic/src/commonMain/kotlin/download/BookFiles.kt`
- `sharedLogic/src/commonMain/kotlin/download/DownloadStore.kt`
- `sharedLogic/src/commonMain/kotlin/download/Series.kt` (`seriesDownloads` filter)
- `sharedLogic/src/commonTest/kotlin/download/BookDownloadTest.kt` (new)

## Steps
1. **Read first:** `DownloadManager.process`, `processChapter`, `download/Chapter.kt`, `DownloadStore.kt` (`chapterDir`, `managed`, `deleteFiles`, `copyTo`, `copyChapter`) and `download/BookFiles.kt` from 002.1. The book path mirrors the chapter path.
2. **Queueing.**
   - In `download(item, audioOnly)`, change `audioOnly && !item.type.paged` to `audioOnly && !item.type.readable`.
   - `BOOK` is `downloadable` and not `archivable` (001.4), so archive paths already skip it. Check `archive()` and `queueAlwaysArchive`, and add a `readable` guard where they would accept it.
3. **`process`.** After the `paged` check, add `if (e.type == ContentType.BOOK) return processBook(e, dir, base)`.
4. **`processBook`:**
   - **Fetch the content.** Call the source through the same `callSource` path as 002.1 (`rt.hasBook()`/`rt.book(itemId)`). Expose an `internal` helper in `book/Load.kt` only if one does not exist. If you must add one, add it to `BookFiles.kt` instead, because `Load.kt` belongs to 002.1. A source without `book`, or a `BookUnsupported`, fails the row with `UNAVAILABLE_ERROR` as `processChapter` does.
   - **EPUB.**
     - `part = File(dir, "$base.epub.part")`; `fetchTo(relayOrHttp, epub, headers, part)`.
     - Check it opens: `openEpubPackage(part)` inside `use`. Catch `BookRejected` and fail the row with its message and no retries (`MAX_RETRIES + 1`), so DRM and fixed-layout files are refused when downloaded too.
     - Then `totalFile(part).delete()`, rename to `File(dir, "$base.epub")`, and complete with the same conditional write `completeIfRunning` uses (size = file length). Look at `dao.completeChapterIfRunning` and use whichever fits a single file. If none does, use `completeIfRunning` with `detailJson`/`subtitlesJson` null.
   - **HTML.** Write `fetchBook(http, content, temp)` in `BookFiles.kt`:
     - `temp = File(dir, "$base.book.part")`;
     - write `chapter.html`;
     - parse the image `src`s with `htmlBlocks(html) { resolve against baseUrl }`, collecting `Block.Image.src` values that are http(s);
     - fetch each with `fetchTo` and `content.headers` into `img-001.<ext>` (reuse `pageFileName` from `Chapter.kt` for the numbering and extension);
     - write `book.json` (`BookIndex(baseUrl, images = url -> name)`);
     - report progress through `dao.setPages(source, itemId, done, count)`, which shows "n of m" like chapters;
     - rename the temp folder to `File(dir, base)`, size = the sum of file lengths, and complete with `completeChapterIfRunning`;
     - on a pause between the check and the write, delete the folder (copy the pattern).
5. **`DownloadStore` guards:**
   - `deleteFiles`: delete a book folder only when `isBookDir()` and `managed(path)`. Delete a book file only when `isBookFile()` and managed.
   - `copyTo`/`moveTo`: copy a book folder like a chapter folder (`copyChapter` generalised to any folder with an index file: take a marker-name parameter), and copy a `.epub` like a single file.
   - Never act on a path outside a managed location. This is the same rule as ADR 0079.
6. **Grouping (`download/Series.kt`).** `seriesDownloads` filters `it.type.paged`; change that to `it.type.readable`, and update its KDoc.
7. **Tests (`BookDownloadTest`).** Use the structure of `ChapterTest`/`ManagerTest`: a `FakeDownloadHost` from `:testing`, a fake extension bundle with `book`, and `testLibrary(http = MockEngine …)` serving `testEpub()` bytes and a PNG. Cases:
   - an EPUB entry downloads to `<base>.epub`, the row is DONE, and `library.openBook` then reads it without calling the source (count the http calls);
   - an HTML entry downloads `chapter.html`, its images and `book.json`, and `openBook` returns `BookImage.Bytes` for the image;
   - a DRM EPUB (`testEpub(drm = EpubDrm.RIGHTS)`) fails the row with no retries;
   - a source without `book` fails `UNAVAILABLE_ERROR`;
   - delete removes the file or folder, and refuses a path outside the managed location (build a row whose path points elsewhere, as `StoreTest` does);
   - a book row is grouped by its series in `seriesDownloads`;
   - `audioOnly` is ignored for a book.
8. Run `tyba-gradle spotlessApply`, then commit: `feat(book): download book entries for offline reading`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*BookDownloadTest' --tests '*ChapterTest' --tests '*ManagerTest' --tests '*StoreTest' --tests '*SeriesManagerTest' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesTest' --tests '*BookLoadTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- **The guard is not optional.** A restored backup can carry any path (ADR 0079). Test the refusal.
- **Signed URLs expire.** As for chapters, a retry after a long pause may fail. The row stays queued; do not add special handling.
- **Detekt.** A broad catch needs `@Suppress("TooGenericExceptionCaught")` with a `why:` comment, and rethrows `CancellationException` first, as in `process`.
- **Siblings in wave 003.**
  - 003.1 only adds sharedUI `book/` files.
  - 003.3 edits `library/Series.kt` (not `download/Series.kt`), `ReadModels.kt` and `Startup.kt`, and adds `book/LocalBooks.kt`.
  Do not edit `book/Load.kt` (002.1) unless a test cannot pass otherwise. If you must, keep the change to one `internal` helper and say so in the commit message.
