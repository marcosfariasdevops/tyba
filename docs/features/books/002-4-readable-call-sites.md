---
id: 002.4
title: "#324: treat books as read, not played, at every call site; portrait art; book progress in rows"
wave: 002
depends_on: [001.4]
---

## Goal
Plan 001.4 added `ContentType.BOOK` and the traits `readable` (comics and books open in a reader), `portraitArt` and `measure`. Many call sites still use `paged` or `== ContentType.COMIC` where they mean "read, not played" or "a portrait cover". Switch them, so book entries:
- get the comic's menu (no queue, no like or dislike, no audio-only download, no bookmarks);
- get portrait cards;
- get the comic layout on the series and media-link pages;
- read "Ch. 3 · 42%" in history.

This follows ADR 0122, "The book model" and "Progress and position".

## Scope
In scope:
- **sharedLogic:**
  - `ItemActions.kt` (three `paged` checks become `readable`);
  - `Bookmarks.kt` (`addBookmark` refuses every readable type);
  - `LinkSuggestions.kt` (`paged` becomes `!hasDuration`).
- **sharedUI:**
  - `HistorySection.kt`: portrait for `portraitArt`, `chapterFacts` for books with the percent;
  - `BrowsePages.kt`, `TagScreen.kt` and `BrowseCatalogUi.kt` (portrait checks);
  - `SeriesScreen.kt` and `MediaLinkScreen.kt` (`opensIn == READER` becomes `readable`);
  - `DownloadsSection.kt` and `Media.kt` (`paged` becomes `readable` where it means "a chapter, not a video").
- One new strings file.
- Tests.

Out of scope:
- `Offline.kt` (002.1);
- `History.kt` (002.2);
- `DownloadManager.kt` and `download/Series.kt` (003.2);
- the reader.

## Files
- `sharedLogic/src/commonMain/kotlin/library/ItemActions.kt`
- `sharedLogic/src/commonMain/kotlin/library/Bookmarks.kt`
- `sharedLogic/src/commonMain/kotlin/library/LinkSuggestions.kt`
- `sharedUI/src/commonMain/kotlin/HistorySection.kt`
- `sharedUI/src/commonMain/kotlin/BrowsePages.kt`
- `sharedUI/src/commonMain/kotlin/TagScreen.kt`
- `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt` (the portrait checks at about lines 307 and 335 only)
- `sharedUI/src/commonMain/kotlin/SeriesScreen.kt` (the `comic = … opensIn == OpensIn.READER` lines only)
- `sharedUI/src/commonMain/kotlin/MediaLinkScreen.kt` (the same)
- `sharedUI/src/commonMain/kotlin/DownloadsSection.kt`
- `sharedUI/src/commonMain/kotlin/Media.kt` (the `paged` uses at about lines 645 and 694 only)
- `sharedUI/src/commonMain/composeResources/values/strings_book_rows.xml`, `values-pt/strings_book_rows.xml`, `values-zh/strings_book_rows.xml` (new)
- `sharedLogic/src/commonTest/kotlin/library/ItemActionsTest.kt` (or the existing test of `itemActions`; find it with `grep -rln "ItemContext.Menu" sharedLogic/src/commonTest`)
- `sharedLogic/src/commonTest/kotlin/library/BookmarksTest.kt` (or the existing bookmark test)
- `sharedUI/src/jvmTest/kotlin/BookRowsTest.kt` (new)

## Steps
1. **Find every site.** Run `grep -rn "\.paged\b\|== ContentType.COMIC\|opensIn == OpensIn.READER" --include=*.kt sharedLogic/src/commonMain sharedUI/src/commonMain`. For each hit in this plan's files, decide what it means:
   - **"A page index"** (pageLabel, page progress): keep `paged`.
   - **"Read, not played"** (queue, like or dislike, audio-only, bookmarks, the comic series layout, the download filter between chapters and videos): use `readable`.
   - **"A portrait cover"** (card aspect, skeletons): use `portraitArt`.
   - **"Has a length in time"**: use `hasDuration`.
   Keep the existing `why:` comments, and say "a chapter or a book" where they say "a chapter".
2. **sharedLogic.**
   - `ItemActions.kt`: the three `!item.type.paged` become `!item.type.readable`.
   - `Bookmarks.kt`: `if (item.type.readable) -1`, and say "A comic or a book has no time to save" in the KDoc.
   - `LinkSuggestions.kt` line ~164: `if (!copy.type.hasDuration) null`.
3. **History rows (`HistorySection.kt`).**
   - `portrait = e.type.portraitArt`.
   - `beside = if (e.type.readable) chapterFacts(e) else null`.
   - In `chapterFacts`, when `e.type == ContentType.BOOK`, use the percent from `e.progress.percent`. With an entry number the row reads `stringResource(Res.string.book_row_chapter_percent, number, percent)` ("Ch. %1$s · %2$d%%"); without one it reads `book_row_percent` ("%1$d%%"). A finished book shows the same finished fact as a finished comic. Read the existing function before changing it, and keep the comic path identical.
4. **Strings (`strings_book_rows.xml`)**, in all three languages:
   - `book_row_percent`: "%1$d%%" / "%1$d%%" / "%1$d%%";
   - `book_row_chapter_percent`: "Ch. %1$s · %2$d%%" / "Cap. %1$s · %2$d%%" / "第%1$s章 · %2$d%%".
5. **Portrait checks.**
   - `BrowsePages.kt`: `section?.type == ContentType.COMIC` becomes `section?.type?.portraitArt == true`.
   - `TagScreen.kt`: `portrait = it.type.portraitArt`.
   - `BrowseCatalogUi.kt`: `val portrait = type.portraitArt`, at both sites.
6. **Series and media-link pages.** `val comic = t.type.opensIn == OpensIn.READER` becomes `val comic = t.type.readable` (and the same for `type?.readable == true`). Do not rename the variables, to keep the diff small. This gives books the volume shelf and chapter rows of comics (ADR 0080, ADR 0114).
7. **Downloads and media rows.**
   - `DownloadsSection.kt`: `downloadFilters`, the `videos` split and the `paged` local at line ~540 use `readable`.
   - `Media.kt` lines ~645 and ~694 (`offerLook(a, item.type.paged)`) use `readable`.
   - Leave `Thumbnail(…, ContentType.COMIC, …)` in `DownloadsSection` as it is: it only picks an icon for a series group's cover.
8. **Tests.**
   - **Item actions:** a BOOK entry's menu has no `PlayNext`, `Queue`, like or dislike, or audio-only `Download`, and does have `Download`, `Watched` and `OpenInBrowser`.
   - **Bookmarks:** `addBookmark` on a BOOK item returns -1 and stores nothing.
   - **`BookRowsTest` (sharedUI, `runComposeUiTest`).** Build the history rows with `testLibrary()` and the `TestHost` helpers the other history tests use (see `HistoryRunsUiTest.kt`). Check:
     - a BOOK history row with entry number 3 at 42% shows "Ch. 3 · 42%";
     - a BOOK row without an entry shows "42%";
     - a comic row still shows "p. 8/20".
9. Run `tyba-gradle spotlessApply`, then commit: `refactor(book): books are read, not played, at every call site`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*ItemActions*' --tests '*Bookmark*' --tests '*LinkSuggestions*' --tests '*ItemTraitsTest'
tyba-gradle :sharedUI:jvmTest --tests '*BookRowsTest' --tests '*HistoryRunsUiTest' --tests '*ItemMenuTest' --tests '*ComicPortraitTest' --tests '*ComicVolumesTest' --tests '*DownloadsRowTest' --tests '*DownloadsSeriesTest' --tests '*MediaLinkUiTest' --tests '*StringResourcesTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lintAndroidMain
! grep -n "type.paged" sharedLogic/src/commonMain/kotlin/library/ItemActions.kt sharedLogic/src/commonMain/kotlin/library/Bookmarks.kt
```

## Risks
- **Test name globs.** If `'*ItemActions*'` or `'*Bookmark*'` match no test class, Gradle fails with "No tests found". First find the real class names with `grep -rln "ItemContext.Menu\|addBookmark" sharedLogic/src/commonTest`, put the new tests there, and use those names in the command.
- **Format strings in Compose resources.** Use `%1$d%%` for a literal percent sign. Check it with `StringResourcesTest`, and render it in `BookRowsTest`.
- **Screenshot goldens.** `verifyScreenshots` renders Feed, Library, Browse and Subscriptions with the fixture library. That fixture has no books, so the goldens should not change; if one does, look at the diff before recording.
- **Siblings in wave 002.** 002.1 owns `Offline.kt`, `Library.kt` and `TestLibrary.kt`. 002.2 owns `History.kt`, `Reader.kt` and `PrefRegistry.kt`. 002.3 owns `Paginate.kt`. None of them touches sharedUI. Do not edit `download/Series.kt` or `DownloadManager.kt` (003.2).
