---
id: 004.2
title: "#324 UI: open a book file from Library, and the series page of a book on this device"
wave: 004
depends_on: [003.3]
---

## Goal
The UI of ADR 0122, "Books on this device":
- Library's menu has "Open a book file", which picks an `.epub`, imports it (003.3) and opens its series page;
- a work of the local source hides Follow;
- the series page shows "Not on this device" with Open a book file when the copy is missing;
- the series page offers "Remove from this device" when the copy is there.

## Scope
In scope:
- `LibraryScreen.kt`: the overflow action, the FileKit picker and import feedback.
- `SeriesScreen.kt`: the local work's header actions and empty state.
- `strings_local_books.xml` (add keys).
- Tests.

Out of scope: the reader (004.1).

## Files
- `sharedUI/src/commonMain/kotlin/LibraryScreen.kt`
- `sharedUI/src/commonMain/kotlin/SeriesScreen.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_local_books.xml`, `values-pt/strings_local_books.xml`, `values-zh/strings_local_books.xml`
- `sharedUI/src/jvmTest/kotlin/LocalBookUiTest.kt` (new)

## Steps
1. **Read first.** Read how other screens pick files with FileKit: `ManualInstall.kt` (`rememberFilePickerLauncher(type = FileKitType.File(), …)`) and `DataSettings.kt` (reading the picked file's bytes or stream on each platform). Read how `LibraryScreen.kt` builds its top bar overflow (ADR 0054: one bar pattern), and how it shows notices (`notices` / snackbar).
2. **The Library action.**
   - Add an overflow item "Open a book file" (`local_open_file`, icon `Icons.Default.AutoStories`). It launches `rememberFilePickerLauncher(type = FileKitType.File(extensions = listOf("epub")))`.
   - On a pick, read the file as an `InputStream` (or bytes) and call `library.importLocalBook(...)` in a coroutine off the main thread. The result:
     - success opens the series page of `(LOCAL_SOURCE, hash)` through the same navigation callback a tracked work row uses (find it in `LibraryScreen.kt`/`Navigator.kt`, `Destination` or `PushedRoute`), and shows a notice `local_added` ("Added “%1$s” to your library");
     - `alreadyThere` shows `local_already` ("“%1$s” is already on this device") and opens it too;
     - `BookRejected` shows its reason with the same reader strings: DRM, fixed layout or broken. Reference `Res.string.book_reader_drm`, `book_reader_fixed_layout` and `book_reader_broken`, which plan 004.1 adds in the same wave. If they are not merged yet when you build, add your own `local_refused_drm`, `local_refused_fixed` and `local_refused_broken` keys instead (preferred, to keep the plans independent).
3. **Series page (`SeriesScreen.kt`)** for `source == LOCAL_SOURCE`:
   - Hide Follow (and any notify bell or follow-group UI). Keep Add to library / tracking and the reader settings entry.
   - When `library.hasLocalCopy(seriesId)` is false, the entries area shows `local_not_here` ("Not on this device") with an "Open a book file" button that launches the same picker. Extract the picker and import into a small `internal` composable or function in `LibraryScreen.kt`, and call it from both screens.
   - When the copy is there, add a header overflow action "Remove from this device" (`local_remove`). It confirms with an `AlertDialog` (`local_remove_confirm`: "Remove the file of “%1$s” from this device? It stays in your library, and so does your progress."), then calls `library.removeLocalCopy(seriesId)` and refreshes the page.
   - Read `hasLocalCopy` in `produceState`, keyed on a refresh counter, on the IO dispatcher.
4. **Strings (add to `strings_local_books.xml` in all three languages):**
   - `local_open_file`: "Open a book file" / "Abrir arquivo de livro" / "打开图书文件";
   - `local_added`: "Added “%1$s” to your library" / "“%1$s” foi adicionado à sua biblioteca" / "已将“%1$s”加入你的书库";
   - `local_already`: "“%1$s” is already on this device" / "“%1$s” já está neste dispositivo" / "“%1$s”已在本设备上";
   - `local_not_here`: "Not on this device" / "Não está neste dispositivo" / "不在本设备上";
   - `local_remove`: "Remove from this device" / "Remover deste dispositivo" / "从本设备移除";
   - `local_remove_confirm`: "Remove the file of “%1$s” from this device? It stays in your library, and so does your progress." / "Remover o arquivo de “%1$s” deste dispositivo? Ele continua na sua biblioteca, assim como seu progresso." / "要从本设备移除“%1$s”的文件吗？它仍会留在你的书库中，阅读进度也会保留。";
   - `local_refused_drm`, `local_refused_fixed`, `local_refused_broken`: the same texts as the reader's (see 004.1).
5. **Tests (`LocalBookUiTest`, `runComposeUiTest`, `testLibrary()`).** The file picker cannot run in a test, so test the import result handling by calling the extracted `internal` function with a `ByteArrayInputStream` of `testEpub()`. Check:
   - after import the series page of the local work shows the book title, has no Follow button, and has its single entry;
   - with the copy deleted (`library.removeLocalCopy(hash)`), the page shows "Not on this device" and "Open a book file";
   - Remove from this device asks for confirmation, then shows "Not on this device";
   - a DRM EPUB import shows the DRM notice;
   - the Library overflow has "Open a book file".
6. Run `tyba-gradle spotlessApply`, then commit: `feat(book): open a book file from Library`.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*LocalBookUiTest' --tests '*LibraryPanesTest' --tests '*ComicVolumesTest' --tests '*SeriesLanguagesTest' --tests '*StringResourcesTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- **FileKit on Android** gives a content URI. Read it through FileKit's `PlatformFile` stream or bytes API, as `DataSettings.kt` does. Never keep the path or URI (ADR 0122).
- **Screenshot goldens.** Library's overflow gains an item. If `verifyScreenshots` renders the open overflow menu (it should not), record the new golden after looking at it. Do not run the screenshot task otherwise.
- **Lint.** Every new string must be used. If you use the reader's strings from 004.1, do not also add the `local_refused_*` keys.
- **Sibling in wave 004.** 004.1 owns `book/BookReaderScreen.kt`, `book/BookChrome.kt`, `Overlay.kt`, `App.kt` and `strings_book_reader.xml`. Do not edit them.
