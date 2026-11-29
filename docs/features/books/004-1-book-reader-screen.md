---
id: 004.1
title: "#324 UI: the book reader screen: paged and scroll, chrome, progress, next entry, refusals"
wave: 004
depends_on: [003.1, 003.2, 003.3]
---

## Goal
The book reader of ADR 0122 ("Paged and scroll", "Progress and position"). It is drawn over the whole app while `PlayerUi.readingBook` is set, and:
- opens the entry with `library.openBook`;
- lays it out paged or as a scroll column, by the work's `BookFlow`;
- turns pages by tap zones, swipe and keys;
- shows Material 3 chrome with a slider over the whole entry;
- saves progress as a text offset;
- resumes at it;
- moves to the next entry for HTML-chapter books;
- shows a clear message for refusals and for a book that is not on this device.

The settings sheet and the table of contents come in plan 005.1. This plan leaves their two bar buttons out.

## Scope
In scope:
- `BookReaderScreen.kt`: load, modes, progress, keys, next entry and errors.
- `BookChrome.kt`: the top and bottom bars and the slider.
- `Overlay.kt`: a `BookReaderOverlay` registered in `Overlays(player)`.
- `App.kt`: draw `BookReaderScreen(player)` next to `ReaderScreen(player)`.
- A new strings file.
- Tests.

Out of scope:
- the settings sheet;
- the TOC;
- Settings > Reader > Books;
- the local import UI (004.2).

## Files
- `sharedUI/src/commonMain/kotlin/book/BookReaderScreen.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/BookChrome.kt` (new)
- `sharedUI/src/commonMain/kotlin/Overlay.kt`
- `sharedUI/src/commonMain/kotlin/App.kt` (one line next to `ReaderScreen(player)`)
- `sharedUI/src/commonMain/composeResources/values/strings_book_reader.xml`, `values-pt/strings_book_reader.xml`, `values-zh/strings_book_reader.xml` (new)
- `sharedUI/src/jvmTest/kotlin/book/BookReaderTest.kt` (new)
- `sharedUI/src/jvmTest/kotlin/ReaderRoutingTest.kt` (overlay test only)

## Steps
1. **Read first.** Read `reader/ReaderScreen.kt` (the comic reader: how it reads `PlayerUi`, the keep-awake flag `library.reading`, `rememberReaderPref`, `BackHandler`, chrome toggling, `neighbour`, `nextEntry` and the transition page), `reader/ReaderLayout.kt`, and `Overlay.kt`. Mirror their structure and helpers. Do not copy-paste large blocks; call the shared helpers where they are `internal`.
2. **Overlay and App.**
   - In `Overlay.kt`, add `internal class BookReaderOverlay(private val player: PlayerUi) : Overlay { override val isOpen get() = player.readingBook != null; override fun close() { player.readingBook = null } }`, and add it to the `Overlays(player)` constructor after `ReaderOverlay`.
   - In `App.kt`, add `BookReaderScreen(player)` right after `ReaderScreen(player)`, with a `why:` comment ("ADR 0122, a book reads over the whole app like a comic").
3. **The screen (`BookReaderScreen.kt`).**
   - `@Composable internal fun BookReaderScreen(player: PlayerUi)`. It returns when `player.readingBook == null`, sets `library.reading.value = true` in a `DisposableEffect` as the comic reader does, and keys the body on `(source, itemId)`.
   - **Settings.** Read every book setting per work: `rememberReaderPref(library, BookFlowPref, item)` and the others, the same helper the comic reader uses, which resolves the work from `item.entry`. Read `TapZonesPref` too.
   - **Load.** In `produceState`, call `library.openBook(item.source, item.itemId, title = item.title)` and `library.resumeOffset(item)`. The states are:
     - Loading;
     - Ready(book, startOffset);
     - Unsupported (`BookUnsupported`);
     - NotOnDevice (`BookNotOnDevice`);
     - Refused(`BookRejected.reason`);
     - Failed(errorText).
     Close the `OpenedBook` in `onDispose` / `awaitDispose`.
   - **Style.** `bookStyle(...)` (003.1). The `Surface` colour and content colour come from it.
   - **Paged mode.**
     - Keep a `chapter` index state, starting at `document.positionOf(startOffset).chapter`.
     - Inside a `BoxWithConstraints`, measure the chapter with `measureChapter` (003.1) at the column width (`min(maxWidth - 2 * margin, style.maxColumn)`) and the page height (`maxHeight - 2 * margin`), then `paginate` (002.3). Remember by `(chapter, width, height, style)`, and compute it off the main thread with `produceState` and the injected `defaultDispatcher`/`Dispatchers.Default`. A progress indicator shows meanwhile.
     - Use a `HorizontalPager(state, reverseLayout = document.rightToLeft)` with `pageCount = pages.size + 2`. Index 0 is the previous chapter and the last index is the next chapter. When the pager settles on one of them, switch `chapter` and scroll to the last or first page of the new chapter. At the first chapter and the last chapter, those pages are the transition page (step 6) or nothing.
     - The initial page is `pages.pageOf(measured, block, char)`, from the start position and the `prefixLength` mapping in 003.1.
     - **Taps:** `tapAction(zones, if (rtl) ReadingMode.PAGED_RTL else ReadingMode.PAGED_LTR, x, y)` from `library/Reader.kt`. NEXT and PREVIOUS animate the pager, and MENU toggles the chrome.
     - **Keys** (desktop; `onPreviewKeyEvent` as the comic reader does): Left/Right, Page Up/Down and Space turn pages, and Home/End go to the first or last page of the chapter.
   - **Scroll mode.**
     - Use a `LazyColumn` of every block of every chapter, flattened (`key = chapter to block`), with each block drawn by `BookBlock` (003.1). The column is capped at `style.maxColumn` and centred. Put a chapter break (a larger gap) before each chapter's first block.
     - The start is `scrollToItem(flatIndex(start))`.
     - Taps in the middle toggle the chrome. The top and bottom thirds scroll by 0.75 of the viewport, as `tapAction` does for vertical mode.
     - **Keys:** Page Up/Down, Space and the arrows scroll.
   - **Links** (`onLink`):
     - a target with `#` or a known chapter href gives the chapter index from `document.chapters.indexOfFirst { it.href == href }` and the block from `anchors[frag]`, then navigates there in either mode;
     - an http(s) target calls `openWeb(...)` (the app's only link opener; read `OpenWeb.kt` for the composable or function to use);
     - anything else is ignored.
   - **Progress.**
     - The current offset is `document.offsetOf(BookPosition(chapter, block, char))`, where (block, char) come from the page start (`BookPageSlice.start`) in paged mode, or from the first visible item plus `firstVisibleItemScrollOffset / itemHeight * block.length` in scroll mode.
     - `atEnd` is true on the last page of the last chapter, or when the list cannot scroll forward.
     - Save with `library.recordBookProgress(item, offset, document.length, atEnd)` (002.2) debounced by 1 s (`snapshotFlow` + `debounce`), and once more in `onDispose` through `library.scope.launch`, since the composition scope is gone.
   - **Next entry.**
     - When `item.entry != null` and the end is reached, show a transition page: "Next: <label>", with a Read next button that sets `player.readingBook = next`. It works like the comic reader's transition page (ADR 0096: a stop, never automatic). Use `library.nextEntry`/`previousEntry` (or `nextUnreadEntry` under `SkipReadPref`, as the comic reader does).
     - An EPUB entry, or one without a next, shows "End of the book".
   - **Errors.** Each state shows a centred message with Close and, where it makes sense, Retry:
     - Unsupported: `book_reader_unsupported`;
     - NotOnDevice: `book_reader_not_on_device`;
     - DRM: `book_reader_drm`;
     - FIXED_LAYOUT: `book_reader_fixed_layout`;
     - TOO_LARGE, BROKEN or NOT_EPUB: `book_reader_broken`;
     - Failed: the error text with Retry.
   - **Back.** `BackHandler { player.readingBook = null }`.
4. **Chrome (`BookChrome.kt`).**
   - **Top app bar:** back, the work title (`entry.seriesTitle` or document title) and the chapter title.
   - **Bottom bar:** a `Slider` over 0..`document.length`, showing the percent. On release it jumps to `positionOf(value)`.
   - Both are drawn over the content and shown or hidden by a tap, as `reader/ReaderScreen.kt` does with ADR 0050's overlays, and keep clear of the system bars.
   - Leave room for two `IconButton`s (TOC, settings) that plan 005.1 adds. Do not add them now, or lint flags unused strings.
5. **Strings (`strings_book_reader.xml`)**, in all three languages:
   - `book_reader_unsupported`: "This source cannot open books" / "Esta fonte não abre livros" / "此来源无法打开图书";
   - `book_reader_not_on_device`: "This book is not on this device. Open its file here to read it." / "Este livro não está neste dispositivo. Abra o arquivo aqui para lê-lo." / "此图书不在本设备上。在这里打开它的文件即可阅读。";
   - `book_reader_drm`: "This book is protected by DRM, which Tyba cannot open." / "Este livro tem DRM, que o Tyba não abre." / "此图书受 DRM 保护，Tyba 无法打开。";
   - `book_reader_fixed_layout`: "Fixed-layout books are not supported." / "Livros de layout fixo não são compatíveis." / "不支持固定版式图书。";
   - `book_reader_broken`: "This file is not a readable EPUB." / "Este arquivo não é um EPUB legível." / "此文件不是可读的 EPUB。";
   - `book_reader_end`: "End of the book" / "Fim do livro" / "全书完";
   - `book_reader_next`: "Next: %1$s" / "Próximo: %1$s" / "下一章：%1$s";
   - `book_reader_read_next`: "Read next" / "Ler o próximo" / "阅读下一章";
   - `book_reader_progress`: "%1$d%%" / "%1$d%%" / "%1$d%%";
   - `book_reader_close`: "Close" / "Fechar" / "关闭";
   - `book_reader_retry`: "Retry" / "Tentar de novo" / "重试".
   Reuse existing generic strings instead where the comic reader already has them (check `strings_reader.xml`), and drop the duplicates.
6. **Tests (`BookReaderTest`, `runComposeUiTest`).** Use `testPlayerUi(testLibrary())` as `ReaderRoutingTest` does. For the HTML shape, use a fake extension bundle with `book` that returns HTML (see the bundle setup in `ComicTest`/`BookLoadTest`). For EPUBs, use a local book copied into `library.localBookFile(hash)` and opened as `PlayItem(LOCAL_SOURCE, hash, ContentType.BOOK, …)`. Cases:
   - the HTML shape shows its heading text;
   - a tap on the right edge in paged mode turns to page 2 of a long chapter (check the text shown changes) and saves progress within the debounce (advance the test clock, or `waitUntil` with a `why:` comment: the debounce is clock-driven);
   - reopening resumes on the saved page;
   - scroll mode (`library.set(workReaderPref(BookFlowPref, …), BookFlow.SCROLL)`, or the global pref for a book with no series) shows the blocks in a column;
   - the end of the last page records `finished`;
   - a DRM local file shows the DRM message, and a missing local file shows "not on this device";
   - a source without `book` shows the unsupported message;
   - an internal link jumps to its chapter;
   - Back closes the reader (`readingBook == null`).
   In `ReaderRoutingTest`, extend `theReaderAndThePlayerAreOneOverlayAnswer` so a book opens `BookReaderOverlay` and `closeAll` clears it.
7. Run `tyba-gradle spotlessApply`, then commit: `feat(book): the book reader, paged and scroll`.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*BookReaderTest' --tests '*ReaderRoutingTest' --tests '*BookPageTest' --tests '*StringResourcesTest' --tests '*ScreensSemanticsTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lintAndroidMain
```

## Risks
- **Room-backed tests.** `testLibrary()` opens Room unconfined, so assert right after `waitForIdle()` for database reads (docs/testing.md). A `waitUntil` is only for clock- or IO-driven work (the book load on the IO dispatcher, the debounce), each with a `why:` comment.
- **Pager sentinel pages.** Settling on index 0 or the last index must not flash an empty page. Switch the chapter in a `LaunchedEffect(pagerState.settledPage)` and `scrollToPage` without animation.
- **The keep-awake flag is shared with the comic reader.** Only one reader is open at a time (001.4 sets the other to null), so setting it to true and back is safe.
- **Text measuring runs off the main thread**, but `TextMeasurer` must be created in composition (`rememberTextMeasurer()`) and is safe to use from another thread for measuring only. If detekt or tests complain, measure on the main thread for small chapters and keep a `why:`.
- **Compose detekt rules.** Pass the `modifier` parameter down, give no composable a side effect outside an effect, and use `rememberUpdatedState` for callbacks used in effects.
- **Sibling in wave 004.** 004.2 edits `LibraryScreen.kt`, `SeriesScreen.kt` and `strings_local_books.xml`. Do not touch them.
