# 0162: Ebook reader dual-page spreads, bundled fonts, fine typography, themes and controls

Status: accepted, 2026-12-11. Issue #610. Builds on [0124](0124-books-and-the-epub-reader.md), [0104](0104-reader-settings-per-work.md), [0133](0133-reader-tier-b.md) and [0139](0139-reader-orientation-and-volume-keys.md).

## Context
[0124](0124-books-and-the-epub-reader.md) shipped a single-column EPUB and HTML chapter reader with two generic system font families, six coarse size steps, four themes and basic paging keys, explicitly omitting two-page spreads ("There are no two-page spreads"). [0139](0139-reader-orientation-and-volume-keys.md) scoped orientation lock and volume-key paging to the comic reader alone.

Reading on wide desktop windows and landscape tablets benefits from two-page spreads like the comic reader ([0069](0069-image-sources-and-the-reader.md)), curated libre reading fonts, finer text sizing, low-glare reading themes, text alignment and paragraph spacing controls, keyboard and wheel shortcuts, a subtle reading status footer, jump-back history after ToC or link jumps, and parity with the comic reader's fullscreen, orientation and volume-key hooks.

## Decision

This ADR supersedes the "There are no two-page spreads" clause of [0124](0124-books-and-the-epub-reader.md) and the "Comic reader only" clause of [0139](0139-reader-orientation-and-volume-keys.md).

### Dual-page spreads
- `BookPagesPerScreenPref` (`reader.book.pagesPerScreen`, reusing `PagesPerScreen`: `AUTO`, `ONE`, `TWO`, default `AUTO`) controls paged spreads per work ([0104](0104-reader-settings-per-work.md)).
- Under `AUTO`, a window that is expanded (`>= 840 dp`) or landscape (`width > height`) lays out two text columns side by side in paged flow with a subtle center spine divider; scroll flow stays one column.
- Right-to-left books (`page-progression-direction="rtl"`) place the earlier page on the right and the later page on the left, matching the comic reader.
- Measuring and pagination run at the per-slot column width so toggling between one and two pages or resizing the window preserves the reader's current character offset.

### Bundled reading fonts and attribution
- `BookFont` expands from `SERIF` and `SANS` to include five SIL Open Font License 1.1 typefaces bundled as static TrueType fonts in `sharedUI`: `LITERATA` (Literata), `SOURCE_SERIF` (Source Serif 4), `INTER` (Inter), `ATKINSON` (Atkinson Hyperlegible Next) and `LEXEND` (Lexend).
- SIL OFL 1.1 allows bundling in GPL-3.0 applications with attribution and the license text preserved; Settings > About lists every bundled typeface under Assets and links its upstream repository.
- Compose automatically falls back to system fonts for scripts not covered by the bundled Latin faces.

### Fine sizing, typography and themes
- `BookTextSizePref` (`reader.book.size`) changes from an enum to an integer `sp` value in `12..36` (default `18`, step `1`), with a decoder that also maps legacy synced enum names (`XS` to `14`, `S` to `16`, `M` to `18`, `L` to `20`, `XL` to `24`, `XXL` to `28`) so existing synced preferences migrate seamlessly.
- `BookAlignmentPref` (`reader.book.alignment`: `LEFT`, `JUSTIFIED`, default `LEFT`) controls paragraph alignment while keeping explicitly centred blocks centred.
- `BookParagraphSpacingPref` (`reader.book.paragraphSpacing`: `TIGHT`, `NORMAL`, `LOOSE`, default `NORMAL`) controls the gap between blocks independently of line spacing.
- `BookColumnWidthPref` (`reader.book.columnWidth`: `NARROW` 560 dp, `NORMAL` 680 dp, `WIDE` 820 dp, default `NORMAL`) caps the width of each reading column.
- `BookTheme` expands to seven surfaces: `APP`, `LIGHT`, `CREAM` (warm paper), `SEPIA`, `SLATE` (soft dark gray), `DARK` and `BLACK` (pure black AMOLED).

### Controls, status footer and parity with the comic reader
- **Status footer:** `BookStatusBarPref` (`reader.book.statusBar`, default `true`) displays a low-contrast footer with the chapter title and page/spread progress (`3 / 18 · 42%` or `3–4 / 18 · 42%` in paged flow, `42%` in scroll flow) while the bars are hidden; paged mode reserves its height so text never overlaps it.
- **Navigation and jump-back:** The bottom bar adds previous/next chapter buttons (mirrored for RTL). Jumping via the table of contents, an internal link, the slider or chapter buttons pushes the prior offset onto an in-session jump-back stack (up to 20 entries); `Backspace` or the top bar's jump-back action returns there.
- **Keyboard and mouse wheel:** Paged mode turns pages on mouse wheel scroll (250 ms burst debounce) and adjusts font size on `Ctrl` + wheel. Keyboard shortcuts cover page turns (`Arrows`, `PageUp`/`PageDown`, `Space`/`Shift+Space`, `j`/`k`), chapter jumps (`[`/`]`, `Ctrl` + `Left`/`Right`), font zoom (`Ctrl+=`/`Ctrl++`, `Ctrl+-`, `Ctrl+0`), `f`/`F11` (fullscreen), `t` (contents), `s` (settings), `d` (cycle one/two/auto pages), `m`/`Enter` (toggle bars), `Backspace` (jump back) and `Esc` (close sheet, exit fullscreen, then close reader).
- **Shared reader hooks:** The book reader reuses `ReaderFullscreenPref`, `ReaderOrientationPref` and `VolumeKeysPref` per work ([0133](0133-reader-tier-b.md), [0139](0139-reader-orientation-and-volume-keys.md)).

## Alternatives
- **Free-form CSS/user font import now.** Deferred to a later issue so bundled fonts remain tested across JVM/Skiko and Android without file-picker complexity.
- **Separate per-work fullscreen/orientation/volume keys for books.** Reusing the existing `WorkReaderPrefs` keys matches `TapZonesPref` and keeps Settings > Reading cohesive.

## Consequences
- Bundled static `.ttf` files add a few megabytes to the app package, with no new library dependencies.
- Legacy `reader.book.size` values from older devices continue to decode cleanly without a database migration.
- `BookSettingsSheet` organizes book options into three tabs (`Text`, `Layout`, `Reading`) matching the comic reader's structure.
