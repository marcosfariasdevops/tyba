---
id: 005.1
title: "#324 UI: book reader settings sheet, table of contents, Settings > Reader > Books, and the docs"
wave: 005
depends_on: [004.1, 004.2]
---

## Goal
Finish issue #324:
- the book reader's settings sheet (per work, with Use defaults; ADR 0122, "Reader settings per work", ADR 0104);
- the table of contents sheet;
- the defaults in Settings > Reader > Books;
- the present-tense docs: the PRD lines for books, the README lines in three languages, and the glossary.

This plan's commit closes #324.

## Scope
In scope:
- `book/BookSettingsSheet.kt`: flow, font, size, line spacing, margins, theme, tap zones, and Use defaults.
- `book/BookToc.kt`: the TOC list; a tap jumps.
- `book/BookChrome.kt` and `book/BookReaderScreen.kt`: the two bar buttons and the wiring.
- `ReaderDefaults.kt` and `Setting.kt`: a READER_BOOKS section with the six defaults.
- `docs/PRD.md`, `README.md`, `README.pt-BR.md`, `README.zh-CN.md` and `GLOSSARY.md`.
- A new strings file.
- Tests.

## Files
- `sharedUI/src/commonMain/kotlin/book/BookSettingsSheet.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/BookToc.kt` (new)
- `sharedUI/src/commonMain/kotlin/book/BookChrome.kt`
- `sharedUI/src/commonMain/kotlin/book/BookReaderScreen.kt`
- `sharedUI/src/commonMain/kotlin/ReaderDefaults.kt`
- `sharedUI/src/commonMain/kotlin/Setting.kt` (the `SettingsSection` enum and the reader entries)
- `sharedUI/src/commonMain/kotlin/SettingsPages.kt` (only if the new section must be listed there; check how `READER_DISPLAY` is wired)
- `sharedUI/src/commonMain/composeResources/values/strings_book_settings.xml`, `values-pt/strings_book_settings.xml`, `values-zh/strings_book_settings.xml` (new)
- `sharedUI/src/jvmTest/kotlin/book/BookSettingsTest.kt` (new)
- `docs/PRD.md`, `README.md`, `README.pt-BR.md`, `README.zh-CN.md`, `GLOSSARY.md`

## Steps
1. **Read first.** Read `reader/ReaderSettings.kt` (the comic sheet: its tabs, `rememberReaderPref`, the per-work write, and Use defaults through `resetWorkReader`/`workReaderOverridden`), `ReaderDefaults.kt` and the `Setting.kt` reader entries. The book sheet mirrors the comic sheet, with the book prefs from 002.2 (`BookFlowPref`, `BookFontPref`, `BookTextSizePref`, `BookLineSpacingPref`, `BookMarginsPref`, `BookThemePref`, plus `TapZonesPref`).
2. **Settings sheet (`BookSettingsSheet.kt`).**
   - It is a `ModalBottomSheet` on compact widths and a side sheet or dialog from medium width, the same as the comic sheet; reuse its container composable if it is `internal`.
   - **Two tabs:**
     - Text: font, size, line spacing, margins;
     - Reading: flow, theme, tap zones.
   - Each row is a choice row with the enum labels (step 5).
   - A change writes the work's value (`workReaderPref(default, source, seriesId)`) when the item has a series. Without one it writes the default itself, as the comic sheet does (ADR 0104).
   - "Use defaults" shows only while `workReaderOverridden` is true, and calls `resetWorkReader`.
   - The reader re-lays itself out on a change, because it already reads these prefs (004.1). Check that the saved offset survives a size change: the reader must re-find its page from the current offset, not from the page index.
3. **TOC (`BookToc.kt`).**
   - A sheet listing `document.toc` (`TocEntry`), indented by `depth`. The entry holding the current position is highlighted.
   - A tap navigates to `(chapter, block)` through the same navigation function the links use in `BookReaderScreen`, and closes the sheet.
   - An empty TOC is not offered: the button is hidden.
4. **Bar buttons.** In `BookChrome.kt`, add TOC (`Icons.AutoMirrored.Filled.List`, `book_toc`) and settings (`Icons.Default.Tune` or the icon the comic reader uses, `book_settings`) to the bottom bar. Wire them in `BookReaderScreen.kt`. While a sheet is open, Back closes the sheet first.
5. **Strings (`strings_book_settings.xml`)**, in English, Portuguese and Chinese:
   - `book_toc`: Contents / Sumário / 目录;
   - `book_settings`: Reading settings / Configurações de leitura / 阅读设置;
   - `book_tab_text`: Text / Texto / 文字;
   - `book_tab_reading`: Reading / Leitura / 阅读;
   - `book_flow`: Page turning / Virar páginas / 翻页方式;
   - `book_flow_paged`: Pages / Páginas / 分页;
   - `book_flow_scroll`: Scroll / Rolagem / 滚动;
   - `book_font`: Font / Fonte / 字体;
   - `book_font_serif`: Serif / Serifa / 衬线;
   - `book_font_sans`: Sans serif / Sem serifa / 无衬线;
   - `book_size`: Text size / Tamanho do texto / 字号;
   - `book_line_spacing`: Line spacing / Espaçamento entre linhas / 行距;
   - `book_spacing_tight`: Tight / Justo / 紧凑;
   - `book_spacing_normal`: Normal / Normal / 标准;
   - `book_spacing_loose`: Loose / Amplo / 宽松;
   - `book_margins`: Margins / Margens / 页边距;
   - `book_margins_narrow`: Narrow / Estreitas / 窄;
   - `book_margins_normal`: Normal / Normais / 标准;
   - `book_margins_wide`: Wide / Largas / 宽;
   - `book_theme`: Theme / Tema / 主题;
   - `book_theme_app`: Follow the app / Seguir o app / 跟随应用;
   - `book_theme_light`: Light / Claro / 浅色;
   - `book_theme_sepia`: Sepia / Sépia / 护眼;
   - `book_theme_dark`: Dark / Escuro / 深色;
   - the sizes `book_size_xs` … `book_size_xxl`: "Extra small", "Small", "Medium", "Large", "Extra large", "Huge" / "Muito pequeno", "Pequeno", "Médio", "Grande", "Muito grande", "Enorme" / "特小", "小", "中", "大", "特大", "超大";
   - `reader_section_books`: Books / Livros / 图书;
   - `book_defaults_hint`: "Every book opens with these until you change a setting in its reader." / "Todo livro abre com estas opções até você mudar uma configuração no leitor dele." / "每本书都按这些设置打开，直到你在它的阅读器中更改设置。".
   Reuse the comic reader's "Use defaults" and "Tap zones" strings.
6. **Settings > Reader > Books.**
   - In `Setting.kt`, add `SettingsSection.READER_BOOKS` after `READER_DISPLAY`, placed where the other reader sections are (follow how `READER_DISPLAY` is titled and ordered), and the entries `readerBooks` (the section header with `help = book_defaults_hint`), `bookFlow`, `bookFont`, `bookSize`, `bookLineSpacing`, `bookMargins` and `bookTheme`, each with `pref =` its book pref.
   - In `ReaderDefaults.kt`, add `Section(SettingsSection.READER_BOOKS, shown) { ChoiceRow(...) ×6 }` with the labels.
   - Check `SettingsPages.kt` and the settings search (`SettingsSearch.kt`) for a section list that needs the new section.
7. **Docs (present tense; they now describe what exists).**
   - **`docs/PRD.md`:**
     - Line 7 reads "A content aggregator for **video, live, podcasts, comics and books**…".
     - Under "Extensions", after the image-sources bullet, add: "- Book sources (API 1.34.0): a book work is a series of entries, each an EPUB file or an HTML chapter, read in a reader with its own renderer, paged or scrolled, with font, size, line spacing, margins and theme per work, and the place remembered as a text offset ([ADR 0122](adr/0122-books-and-the-epub-reader.md))."
     - Under "Library", add: "- Books on this device: an .epub opened from Library is copied into the app and kept in the library under On this device; its library row and progress sync, the file does not ([ADR 0122](adr/0122-books-and-the-epub-reader.md)). DRM-protected and fixed-layout books are refused."
     - Under "Downloads and archive-as-you-go", add: "- A book entry downloads as its EPUB file, or as its chapter's HTML and images, as a manual download that is never archived ([ADR 0122](adr/0122-books-and-the-epub-reader.md))."
     - Under "Device sync", in "Downloads, device settings and search history stay on each device", add "and books opened from a device's files".
   - **`README.md` line 5:** "One app for video, live, podcasts, comics and books." Line 8: "…and a comic and book reader." Make the same two edits in `README.pt-BR.md` and `README.zh-CN.md`, in their languages, matching their current wording.
   - **`GLOSSARY.md`:**
     - Extend **Progress**: "…the page and page count for a comic; the text offset and text length for a book."
     - Add **Book**: "A work of reflowable text: a series whose entries are EPUB files or HTML chapters, read in the book reader (ADR 0122). _Avoid_: ebook, novel."
     - Add **On this device**: "The built-in source of books opened from the device's files: a copy in app storage named by its hash; its library row and progress sync, the file does not (ADR 0122). _Avoid_: local library, imports."
8. **Tests (`BookSettingsTest`, `runComposeUiTest`).**
   - In the reader of a book with a series, changing the size in the sheet stores `reader.work.<source>.<series>.book.size`, and another work keeps the default.
   - Use defaults removes it.
   - A book without a series writes the default `BookTextSizePref`.
   - Settings > Reader shows the Books section, and a change there changes the default.
   - The TOC lists its entries, and a tap on the second one shows the second chapter's heading.
   - A size change keeps the reader at the same text offset: read the recorded offset before and after, and allow the debounce.
9. Run `tyba-gradle spotlessApply`, then commit with a body that ends `Closes #324`: `feat(book): book reader settings, contents and Settings > Reader > Books`.

## Acceptance
```sh
tyba-gradle :sharedUI:jvmTest --tests '*BookSettingsTest' --tests '*BookReaderTest' --tests '*ReaderSettingsTest' --tests '*SettingsCataloguePrefTest' --tests '*SettingsSearchTest' --tests '*SettingRowsTest' --tests '*StringResourcesTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:detektTestJvm
tyba-gradle :sharedUI:lintAndroidMain
grep -q 'adr/0122-books-and-the-epub-reader.md' docs/PRD.md
grep -q 'comics and books' README.md
grep -q '^\*\*On this device\*\*' GLOSSARY.md
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
```

## Risks
- **`ArchitectureTest.noSettingsFileWritesARowFromAResourceTitle`.** Every `ChoiceRow` takes a `Setting` entry, never `Res.string…` directly.
- **`SettingsCataloguePrefTest.noTwoEntriesEditTheSamePref`.** Each book pref appears in exactly one `Setting` entry.
- **`noFunctionOnlyForwardsToAPublicPref`.** Do not add wrapper functions around the book prefs.
- **Docs check.** `scripts/check/docs.sh` (CI) fails on a relative link or a backticked repo path that does not exist. Keep the PRD's links relative to `docs/` (`adr/0122-…`), and the glossary's ADR mentions as plain text, as the file already does.
- **This is the last plan.** Its commit message ends `Closes #324`; every earlier plan uses `Refs #324`, which the hooks add.

=== SUMMARY ===
- Wave 001 (4 parallel plans): ADR 0122 and the index; the book document model, XHTML to blocks and text offsets; the EPUB package reader with its refusals, fixture and fuzz target; `ContentType.BOOK`, API 1.34.0 `book(itemId)` with its compat rule, traits, text progress and opening.
- Wave 002 (4): opening a book from a download, this device, the cache or the source; book progress in history and per-work book settings; pure pagination; switching every "read, not played" call site to `readable`, with portrait art and book percent labels.
- Wave 003 (3): the Compose block, page and scroll renderer; book downloads (an EPUB file or an HTML chapter folder, with store guards); the On this device source (import by hash, work and entry without an extension, pruning, the source name).
- Wave 004 (2): the book reader screen (paged and scroll, chrome, offset progress, next entry, refusal messages, overlay wiring); the Library "Open a book file" action and the local work's series page.
- Wave 005 (1): the reader settings sheet, the table of contents, Settings > Reader > Books, and the PRD, README and glossary lines, closing #324.
