# Reader

The reader opens comics (`ContentType.COMIC`, a chapter is an ordered list of page images) and books (`ContentType.BOOK`, reflowable text). One Compose Multiplatform screen per kind runs on desktop and Android, with Material 3 overlays.

## Comic model

- A work is a `Series` of type comic; volumes are `Section`s (one section when the source has none) and chapters are `Item`s with an `EntryRef`. Following, refresh, the Feed, new-chapter notifications, groups, smart playlists, backup and sync use the series paths.
- The extension call is `pages(itemId)` (API 1.26.0): `images` in reading order (each `url`, optional `width` and `height`) and `headers` sent with every image request of the chapter. For a `webview` extension, missing `Cookie` and `User-Agent` headers in that map are filled from the extension's allowlisted WebView session at read time (the extension's explicit headers win, cookies must match the chapter's image URLs, and cached pages never store session headers); page requests carry the owning extension id so Coil attaches per-URL cookies when images span hosts, re-resolving them on every redirect hop and keeping explicit headers while dropping session headers for disallowed hosts. Without `pages`, an item shows "This source cannot open chapters". `Series.readingMode` (`vertical`, `paged-ltr`, `paged-rtl`) is a hint. Image addresses a source signs may expire while the chapter's pages are still kept (`cache.reusePages`), so Retry on a failed page asks `pages` again first, and a download always does.
- Every place that plays an item (cards, series page, history, queue, links) opens the reader when the item is a comic.
- History is per chapter. The row's position and duration hold the page index and page count (`pageIndex`, `pageCount`, never read as time). A chapter is finished when its last page has been seen. Rows read "Ch. 12 · p. 8/20". Continue reopens the last chapter at its page or moves to the next one. Finishing a chapter feeds tracking like finishing an episode.
- Chapters download for offline reading. `StreamRepository.localPages` restores local file URLs and optional reconstruction metadata from `pages.json`. The files contain the original response bytes, and indexes written before API 2.4.0 still open.
- **Comic files.** A chapter may also be one CBZ, a zip of page images. `SeriesRepository.openChapter` takes it from any built-in source as a `SourceFile`, so this knows nothing of where it came from. It is fetched whole, with the share that is here on the screen, and unpacked into a cache folder that goes when the reader closes, or at the next start after a crash.
  - `unpackComic` orders the pages folder by folder and name by name, with 2 before 10, and leaves out what is no picture. Pages get file names of the app's own, so a name in the zip never becomes a path.
  - Anyone may have made the file, so `ComicLimits` holds it to 1 GB, 10,000 entries, 64 MB for a page and 2 GB unpacked, and its list of files to 8 MB with 100,000 folders whose paths take 16 MB. The reader says whether a file is too large, damaged or without pages.

## Comic reader

- **Modes**: vertical (one continuous column; page gap none, small or large), left to right and right to left (paged: one swipe, key or edge tap per screen). The mode is the work's pick, else the source's hint, else the default.
- **Layout**: compact and medium widths, or a window taller than wide, show one page per screen; expanded and wider, or any window wider than tall, show two pages side by side in paged modes, in reading order. A wide page (a double-page scan) stands alone; "First page alone" shifts the pairing. "Pages per screen" (auto, one, two) overrides. Fit is screen, width, height or original size. In vertical mode the column is capped at a readable width and centred.
- **Split wide pages** (on by default): in the paged modes, a wide page on a window that shows one page per screen is read as its two halves, in reading order. A page counts as seen when its second half shows.
- **Crop borders** (off by default): trims margins whose lines match the colour the corners share (2% specks allowed, at most 45% of an axis; blank or disagreeing corners stay whole). A strip in the vertical column loses only its sides, with the same margins for every slice. An animated page is never cropped.
- **Info**: a button of the top bar, or an entry of its menu on a compact window, opens the shared detail header and About ([UI](ui.md#detail-pages)) in a dialog, a sheet on compact. It states the chapter's own facts, links its work and creator, and shows the work's description under the work's name. It draws what the reader already knows and never asks for pages, so it also opens while a chapter loads or after it failed.
- **Chrome**: the [bars](#bars-and-panels) hold the work and its chapter, the bookmark, fullscreen, Info, the chapters, the page slider between the pages on screen ("7–8" in a spread) and their count, previous and next chapter and the reading settings. A tap in the middle shows or hides them; a "7 / 20" page chip stays while they are hidden (setting, on by default). Desktop keys: arrows, Page Up/Down, wheel, F11.
- **Reading surface**: background black (default), white, gray or the theme; grayscale and invert colours (one colour matrix on the page images); Dim (off, low, medium, high) is a black layer over the pages. The screen stays awake while a chapter is open (the playback keep-awake setting; [which systems](platforms.md#keep-awake)).
- **Zoom**: paged pages zoom with double-tap and wheel, pan, and hand the swipe to the pager at the image's edge; a spread zooms as one image. A page wider than the window once fitted opens at the reading side (automatic), left, centre or right. Vertical mode scales the column and pans horizontally; pages taller than about 2.5 times their width are cut into slices of at most 4096 px, each decoded at the column width. A page or slice still loading shows its indicator in the middle of the part of it on screen.
- **Page errors** show Retry and Open in browser. With the data saver blocking network images, nothing preloads beyond what is on screen. The next pages preload, and the next chapter's first pages near the end. While a page on screen or beside it loads, preloads run one at a time (`DrawnPagesFirst`), so it gets the larger share of a slow line; a page that never arrives still leaves the preloads that one place.
- **Chapter load recovery**: a failed `ReaderViewModel.loadPages` produces `ChapterLoad.Failed` with its message and typed cause. When `diagnoseSourceError` recognizes the cause, the chapter error area shows `SourceRecovery` with the localized diagnostic and its Material action: browser verification or sign-in opens the extension's allowlisted interactive WebView and retries the same chapter and start page once after a completed, non-cancelled session; allowlist, rate-limit, tunnel-down and proxy-auth causes show their diagnostic and Try again. When browser verification or sign-in cannot run because no installed extension has the capability or no WebView backend is available, `SourceRecovery` offers an ordinary Try again that calls the existing retry and never the browser; when the extension has the capability but the backend is missing, the disabled browser button stays beside Try again. Other failures keep the chapter error text and Retry. Retry clears the stale failure before loading again, and no recovery URL is persisted or logged.
- **Page actions**: right click (desktop) or long press (touch) opens Save, Share and Copy. The page is handed over as a PNG at its own size, never what is drawn. The desktop saves to ~/Pictures/tyba and copies to the clipboard, with no share sheet; Android saves to Pictures/tyba through MediaStore and shares and copies a content URI through the FileProvider.
- **Bookmarks**: a top-bar button adds or removes a bookmark on the current page (`positionMillis` holds the page index, shown "Page 7"); opening it opens the chapter at that page. Books have their own, below.

### Bars and panels

Both readers draw the same bars (`reader/ReaderBars.kt`), opaque on `surfaceContainer` with a small shadow, so they read the same over a white page, a black one and every reading theme.

- From a medium window they are pills over the page, 16 dp from its edges: the top one holds the title over the chapter, the actions and More options, and the desktop window's own buttons, and moves the window; the bottom one, at most 800 dp wide, holds the chapter buttons around the slider and the settings on a tonal button. On a compact window they are docked: the slider has a row of its own over the buttons, and the actions other than the bookmark, Find and, while there is a place to return to, Jump back are in More options. A desktop window puts them there too where the bar is narrower than expanded, a panel beside it included, as the window's buttons take their place. A tap or the wheel on a bar never reaches the page. A menu that would hold one action is that action's button, except Watch together.
- The slider and its numbers run from the right in a right-to-left chapter, and the number follows the thumb while it is dragged.
- **Panels** (`reader/ReaderPanel.kt`): the settings, a book's contents and a comic's chapters open beside the page where a medium window's width is left next to them (976 dp and up). One is open at a time, the bars stand next to it, and the page keeps its layout and stays in use: a tap on it gives it the keys back. Its button, Close, Back and Esc close it. On a smaller window each is a bottom sheet.
- **Chapters**: the button in the bottom bar of a compact window, or More options, lists the chapters of the open one's volume, with the open one marked and in view. A source gives a volume a page at a time from its start, so the list loads up to the open chapter and goes on as it is scrolled. After 20 pages at once, or a failed one, a row in place of the missing chapters says so with a button to go on; the list opened again waits for that button too, and the open chapter is listed even before its page is. Each is the one release that [next and previous](#moving-between-chapters) would open, and a hidden one only where its chapter has no other. A pick opens the chapter where it was left, or at its first page for everyone in a [Watch together](#watch-together) session. A chapter outside a volume has no list.

### Moving between chapters

- The page after the last one is a stop: it names the chapter finished and the next, and opens nothing by itself. One more forward turn (swipe, edge tap, key, wheel, or scrolling past the footer) or Read next opens the next chapter. When numbers skip, it warns "N chapters missing" and only Read next opens it. At the end of the work it says there is no next chapter. A re-pair of the spreads keeps the reader on the end page.
- Opening a chapter looks up both through [the walk](library.md#shelves-and-series): the volume as far as the open chapter, however far, and at most five pages beyond it or of the volume beside it. What is left of a longer one is read once the reader is on the page before the first or after the last, or presses the chapter's button, in the comic and the book reader, which then opens the chapter when it is found, unless the page was turned meanwhile or the lookup failed. A page that fails is never taken for the end: the page there says that the chapter did not load and has Retry, in the book reader too. Leaving the chapter stops the lookup within five seconds.
- A turn back past the first page, or the previous chapter button, opens the previous chapter on its last screen. Opening a chapter from a list or bookmark keeps where it was left.
- Next and previous visit entries, not items: releases of one entry (same section and number) are one stop. The release that opens is the first of: the language of the chapter being read, its group, the work's reading-language order, the source's order. Chapters the source cannot open are never a release. Hidden chapters (members-only switch, hidden words matched on the title, `Surface.READER`) are skipped; the series page still lists them and a chapter picked from a list always opens. "Skip read chapters" (off by default) passes over chapters already finished. Shorts, lives and hidden-channel rules do not apply to chapters.
- Always on; the comic and book readers both use it. Continue follows the same visit from the last chapter finished, so it never offers another release of it; for episodes it also visits entries, without the hidden rules. The player's next episode keeps the source's order.

### Watch together

In a [Watch together](watch-together.md) session, everyone opens the same comic chapter and follows its shared page. Each device loads its own pages through its extension or from its own files. Reading direction, spreads, cropping and zoom stay local.

A spread publishes its first page in reading order. If another reader turns to either page in the spread, the spread shows both. In vertical mode, the reader shares the page at the top of the viewport and how far into it the viewport begins, in thousandths of the page height. The position is sent about 300 ms after scrolling settles so it lines up across different screen widths.

Page turns and the page slider move the session when the participant can control it. If a turn is refused, the reader returns to the session's position. The chapter stops and missing-chapter warnings still apply. Choosing the next or previous chapter opens it at its first page for everyone.

The reader reports loading while it opens the chapter and loads the session page, and ready once it can show that page. Missing extensions, missing chapters or images, and other loading failures are reported to the session. Retry uses the existing reader controls.

### Tap zones

`TapZones` (`reader.tapZones`): `EDGES` (the outer 30% each side), `INVERTED`, `OFF`, `L_SHAPED`, `KINDLE`, `LEFT_RIGHT`. In left to right, `L_SHAPED` goes back on the left third and the top third of the middle column and on on the right third and the bottom third of the middle column; `KINDLE` shows the bars on the top 15%, goes back on the left 20% below it and on elsewhere; `LEFT_RIGHT` goes back on the left 40%, on on the right 40% and shows the bars between. Right to left mirrors all of them. A column (vertical mode, a book in scrolled flow) scrolls on its top and bottom thirds (about three quarters of the viewport) for every layout but `OFF` and `INVERTED`. The geometry is one list of rectangles (`tapRegions`) that both the tap handler and the overlay use.

The zones overlay draws each region over a scrim with its action in words (previous page, next page, show the bars), so colour is not the only cue. A tap or Back closes it; it does not animate under reduced motion. It shows the first time a comic or book reader opens on a device with zones on (`device.reader.tapZonesSeen`, set once it is on screen), and from "Show tap zones" in the settings' Reading tab.

### Android extras

- **Orientation** (`reader.orientation`: system, portrait, landscape) and **Volume keys** (`reader.volumeKeys`: off, down is next, up is next) apply to comics and books, per work; both are hidden on the desktop and iOS. Orientation is a `WindowMode.setReaderOrientation` hook held while a chapter is open; portrait and landscape request the sensor variants; the player's fullscreen landscape wins over it. Volume keys are read only while the reader has focus and are not taken while the player engine is playing. A turn is always in reading order.
- Fullscreen on Android hides the system bars and leaves the orientation alone.

## Image formats

- Format is read from the first 64 bytes, not the URL (`app/ui-core/src/commonMain/kotlin/core/ImageFormats.kt`). A format the platform cannot decode shows "This image format is not supported here" with no Retry.
- Coil 3 loads images through the proxy and DNS-over-HTTPS, with the chapter's headers and, for an extension source, missing allowlisted WebView session `Cookie` / `User-Agent` headers for each allowed URL and redirect hop. Paged modes use `HorizontalPager` with zoomimage; vertical mode is the app's own code.
- **Animated GIF and WebP** play on both platforms. Desktop decodes every frame through Skiko's `Codec` into an `AnimatedSkiaImage` (delays of 0 or 10 ms show for 100 ms; an off-screen animation stops; three frames held, about 40 MB for 1500x2200); Android uses `coil-gif`'s `AnimatedImageDecoder`. A half of a split wide page and a slice of a tall strip show their first frame.
- **A strip cut in slices** is decoded whole, and one decode serves several slices (`OneStripDecode` in `ui-core`): it also cuts those other requests wait for by then, and the next three (the three before when reading back) as far as the memory cache holds them. A slice that scrolls away stops the decode only if no other waits for it. A strip has one decode at a time, except after a failure, when each slice that waited tries by itself; the decoded strip is never cached. With a memory cache too small for one slice, each slice decodes by itself.
- **AVIF and JPEG XL** decode on the desktop in pure Java (javif `org.glavo:avif`, jxlatte pinned to a commit through a JitPack repository limited to it), one decode at a time (a JPEG XL page needs 160-256 MB of heap against the 768 MB cap), about 0.6-0.9 s a page, hidden by preloading. 10 and 12 bit AVIF keep the top 8 bits; animated AVIF shows its first frame; animated JPEG XL does not decode. On Android, AVIF decodes from Android 12 and JPEG XL is unsupported.

### Pages with reconstruction metadata

A page with [`PageImage.descramble`](extensions.md#comic-page-reconstruction-api-240) uses the same Coil request and network rules as any other page. Coil's disk cache holds the original response bytes. The memory cache keys the decoded bitmap by the reconstruction spec as well as the page, so different layouts of the same URL can coexist.

The reader validates the canvas and tile layout, reads up to 32 MiB of encoded data, and applies any repeating XOR mask before inspecting the format. It checks source bounds before decoding full-size pixels. The source and canvas are each limited to 16,384 pixels per side and 16,777,216 pixels total. At most 1,024 tiles and 64 decoded key bytes are allowed. A failed validation shows the page error. Android Canvas and desktop Skia Canvas copy the tiles at original pixel coordinates before any scaling, border crop, split or strip slicing. Reconstructed pages are still images and source-based subsampling is disabled. Save, Share and Copy use the same request to export the full reconstructed canvas as PNG.

The decoder takes the same path for downloaded pages and cached or fresh responses. Chapter size continues to count the raw page files.

```mermaid
flowchart LR
    R["pageRequest with descramble"] --> T["Coil fetch"]
    A["Raw response<br/>network or Coil disk cache"] --> T
    B["Downloaded raw page file"] --> T
    T --> C["Validate spec and apply XOR"]
    C --> D["Inspect format and check bounds"]
    D --> E["Decode and copy tiles at original size"]
    E --> F["Scale, crop, split or slice"]
    E --> G["Export PNG"]
```

## Settings: defaults and per work

- **Settings > Reading** holds the default of every reader setting; the reader's settings panel saves a change for that work only (`reader.work.<source>.<series>.<setting>`, synced) and "Use defaults" drops them. A chapter outside a series has no work, so its panel sets the defaults. Chapters per group is global (set on the series page).
- Comic tabs: **Reading** (mode, tap zones, skip read chapters, orientation, volume keys), **Layout** (page gap, pages per screen, fit, zoom start, first page alone, split wide pages, crop borders), **Display** (background, page number, grayscale, invert, dim, brightness, fullscreen).
- **Brightness** is not a setting: the Display tab's slider calls `Levels.setBrightness`, the session level shared with the player (app only or system, per `device.player.systemBrightness`). It is held while a chapter is open and restored on leaving. The desktop cannot set the screen brightness, so the slider dims the pages (`Levels.videoDim`) and its hint says so. There is no drag gesture.
- Book settings use the same pattern with `book.` keys and their own defaults in Settings > Reading > Books; comic settings are not shown for a book and the reverse.

## Books

### Model and API

- A work is a `Series` of type book; volumes are `Section`s; entries are `Item`s of type book with an `EntryRef`; an item with no entry is a whole book. An opened entry is a book document: title, authors, language, description, direction, chapters in reading order (blocks: heading, paragraph, list item, preformatted text, image, rule; text runs with bold, italic, underline, strike, code, superscript, subscript, small, and links) and a table of contents.
- Tracking (statuses named Reading, own score scale), groups, smart playlists, backup and sync use the series paths. Books are not pushed to AniList or MyAnimeList. A book is read, not played: no queue, like, dislike, watch later or audio-only download. Browse has a Books type.
- API 1.34.0: optional `book(itemId)` returns `BookContent` with exactly one of `epub` (http(s) URL of an EPUB holding the entry, split by its spine) or `html` (an HTML fragment, with `baseUrl` and image `headers`). Both or neither fails the call; without `book` the item shows "This source cannot open books". The host calls `book` only on extensions whose manifest names it. For a `webview` extension, missing allowlisted WebView session `Cookie` and `User-Agent` headers are merged into `BookContent.headers` at read time (explicit headers win, cookies must match the URLs used); EPUB and HTML image transfers re-resolve session headers per redirect hop, while cached HTML book files store only explicit headers.
- **Book load recovery**: a failed open produces `BookReaderLoad.Failed` with its message and typed cause. Recognized causes show `SourceRecovery` with the same localized diagnostic and action plus Close; Retry increments the open attempt and reruns the same book, start position and watch-together offset. A completed verification or sign-in retries once; cancellation does not retry. When the browser cannot run (no capable extension or no backend), it offers Try again via the same retry; the disabled browser button stays when the capability exists without a backend. Other failures keep the message with Retry and Close, and no recovery URL is persisted or logged.

### EPUB parsing

- Read with ksoup over Okio's zip file system (`openZip`), which reads an entry from the file when it is asked for; the central directory's record count is checked before that. EPUB 2 and 3: spine order; table of contents from the navigation document, else the NCX, else the spine; cover from `cover-image`, else the `cover` meta; `page-progression-direction="rtl"` turns paged mode right to left.
- Refused with a message: DRM (a rights.xml in META-INF, or `encryption.xml` listing anything but IDPF or Adobe font obfuscation), fixed layout (`rendition:layout` `pre-paginated`), a file that is not a zip, with no container, no package or an empty spine, an EPUB over 100 MB, a content document over 16 MB uncompressed, or more than 10,000 archive entries. The EPUB parser and the FB2 parser have fuzz targets.

### Renderer

- The app's own Compose renderer; no WebView, no CSS engine. Supported: headings, paragraphs, `div`, `br`, emphasis, `code`, `kbd`, `pre`, `sup`, `sub`, `small`, links, nested lists, block quotes (indentation), `hr`, images (and SVG `image` on covers), figures with captions, definition lists. A table becomes one paragraph per row with cells joined by " · "; MathML shows as text; scripts, styles and hidden elements are dropped. Publisher CSS, fonts and colours do not apply, except centred text.
- Internal links jump to the chapter and anchor; http(s) links open through the app's one way of opening web links; others are plain text. Images are decoded from the file (EPUB) or loaded through the image loader with proxy, DNS-over-HTTPS and the data saver (HTML chapters), scaled to the column and capped at the page height.
- **Paged**: one chapter laid out at a time into window-sized pages; a line never splits, an image or line taller than a page gets its own page, a heading is never last on a page. A page keeps the chosen margin at the sides and twice it above and below, plus the top and bottom system-bar and display-cutout insets; pagination and drawing use the same padding. Tap, swipe, arrows, Page Up/Down and the wheel (250 ms burst debounce) turn pages in the book's direction. **Scroll**: the entry is one continuous column. The text column is capped (narrow 560 dp, normal 680 dp, wide 820 dp), and scroll flow keeps the same top and bottom padding as a page.
- **Spreads**: `reader.book.pagesPerScreen` (auto, one, two). Auto lays out two columns with a centre divider in paged flow when the window is expanded (840 dp and up) or landscape; scroll flow stays one column. RTL books put the earlier page on the right. Pagination runs at the per-slot width and keeps the character offset when the layout changes.
- **Chrome**: the [bars](#bars-and-panels) hold the work and its chapter, Find in book, the bookmark, jump-back while there is a place to return to, fullscreen, Info, Read aloud, the slider over the entry with the percent read, previous and next chapter mirrored for RTL, the contents and the settings. From a medium window the minutes left in the chapter stand over the bottom bar, on a label of the bar's colour. A tap in the middle toggles them. A status footer (`reader.book.statusBar`, on by default) shows the chapter title and "3 / 18 · 42%" ("3–4 / 18" in a spread, "42%" in scroll flow) while the bars are hidden. It also shows estimated minutes left in the current chapter and open book, starting at 200 words per minute and adjusting to reading time between advances. For a standalone HTML entry both estimates cover that entry.
- **Info**: the comic reader's Info, also while a book loads, failed, or is not on this device. It asks the source for the work's header only when it opens and never opens or parses the book for itself; the description and authors inside the file show once the reader has it open. A book on this device names no work.
- **Footnotes**: EPUB and HTML links marked as note references, or pointing to a marked footnote or endnote, open a preview sheet. Closing the sheet keeps the reader in place. Going to the note records the previous position for jump-back.
- **Bookmarks**: a top-bar button (key `b`) adds or removes a bookmark on the page shown. It is a row of the synced `bookmarks` table whose `positionMillis` holds the text offset of the page's first character (never a page number, so it survives a font or window change) and whose `durationSeconds` keeps the book's length, for the percent. A bookmark within the next 1,000 characters counts as on the page. The contents panel has three tabs, Contents, Bookmarks and Notes (it opens on Bookmarks when the book has no contents); a bookmark row shows its chapter, how far into the book it is and its note, and a tap jumps there and pushes the jump-back stack. Library > Bookmarks lists a book's bookmarks as a percent and opens the book at that offset; notes are edited there.
- **Jump-back**: a jump through the table of contents, a search result, a bookmark, an internal link, the slider or the chapter buttons pushes the old offset on a stack of up to 20; Backspace or the top-bar action returns.
- **Find in book** searches all chapters of the open EPUB or the current HTML entry. It searches rendered text without downloading anything. Results appear in reading order with highlighted snippets grouped by chapter. Select a match to jump to it and use Jump back or Backspace to return. Refine the query if there are more than 500 matches.
- **Keys**: arrows, PageUp/PageDown, Space and Shift+Space, j/k turn pages; `[` and `]` or Ctrl+Left/Right change chapter; Ctrl+= / Ctrl++, Ctrl+-, Ctrl+0 and Ctrl+wheel change the font size; f or F11 fullscreen; Ctrl+F (Cmd+F on macOS) finds text in the open document; t contents; b toggles the bookmark; s settings; d cycles one, two, auto; m or Enter toggles bars; Esc closes search or the panel, exits fullscreen, then closes the reader.
- Fullscreen, orientation and volume keys are the comic reader's per-work settings.

### Read aloud on Android

Open **Read aloud** from the top bar, or its More options, to start at the current sentence, change the speed, or set a sleep timer. The reader highlights the sentence and follows it through the book. Pausing and resuming restarts the current sentence. Choose the end of the current chapter or 15, 30, or 60 minutes for the timer.

Read aloud uses an installed offline Android voice for the book’s language, or the device language when the book has none. It continues with the screen locked and offers play, pause and stop in the media notification, which does not name a book that [SFW mode](player.md#what-plays-under-the-content-gate) masks. Starting read aloud pauses Tyba’s media player. If another app or Tyba’s player takes over the audio, resume read aloud manually. Closing the book stops playback.

### Watch together

- The open reader follows a [Watch together](watch-together.md) session when the session names the same book source and item. Each device opens its own copy and uses paged view during the session. The saved reading flow returns when the session ends.
- The shared position is the chapter's zero-based index in the book's spine and a chapter-relative text offset, using the same character counting as reading progress. Each device opens the page or spread containing that offset with its own window and text settings. If the session has no position yet, the reader starts at the beginning. An offset already visible on either page of a spread leaves the spread in place.
- Page turns and jumps from the contents, slider and other reader controls request the first character of the destination page or spread after a 300 ms debounce. The host's state drives the reader on every device. If the host rejects a move, the reader stays at the session's position. A move to the next entry of the same work requests that entry from the session.
- The reader reports loading until it shows a page, then reports ready. A missing local copy reports that the book was not found. Other load errors report a general failure. Read aloud can play on the device without moving the session's page.

### Book settings

Defaults in Settings > Reading > Books, per work from the settings panel (tabs **Text**, **Layout**, **Reading**):

| Key | Values |
|---|---|
| `reader.book.flow` | paged, scroll |
| font | serif, sans, or bundled Literata, Source Serif 4, Inter, Atkinson Hyperlegible Next, Lexend |
| `reader.book.customFont` | an imported font, `custom:<sha-256>`, or empty; it wins over the font above |
| `reader.book.hyphenation` | on (default), off; acts only with justified text, Android only |
| `reader.book.size` | integer sp, 12 to 36, default 18 |
| line spacing | tight, normal, loose |
| `reader.book.alignment` | left (default), justified |
| `reader.book.paragraphSpacing` | tight, normal (default), loose |
| margins | narrow, normal, wide |
| `reader.book.columnWidth` | narrow, normal (default), wide |
| theme | app, light, cream, sepia, slate, dark, black |
| tap zones, pages per screen, status footer | as above |

- The legacy synced size names map to sp (XS 14, S 16, M 18, L 20, XL 24, XXL 28).
- The five fonts are SIL OFL 1.1 static TrueType files in `sharedUI`; Settings > About & diagnostics lists them under Assets with their upstream links. Other scripts fall back to system fonts.
- **Custom fonts**: "Import font" (Settings > Reading > Books, and the sheet's Text tab) takes a `.ttf` or `.otf` from the file picker. A file over 20 MB is refused before it is read. The bytes must start like a TrueType, OpenType or collection file and load as a font on the platform, else nothing is kept and the row says so. The file is copied to `custom-fonts/<sha-256>.font` beside the books folder, so importing the same file twice stores it once. The pref syncs, the file does not: a device without it shows Serif and says so in the sheet and Settings; importing the font there restores it. "Remove" (or the imported font's chip in the sheet, or picking a built-in font) clears the choice; importing the file again on a device that showed the missing-font note picks it up at once; the copy stays. One font covers regular, bold and italic (the platform synthesises bold and italic).
- **Hyphenation**: with justified text the body is laid out with `Hyphens.Auto` and the book's language (the EPUB's `dc:language`), in the same `TextStyle` the page measurer uses, so pages and drawing agree. Headings, captions and left-aligned text are never hyphenated. Android honours it; Compose for desktop (Skia paragraph) ignores `Hyphens`, so the switch is hidden there and justified text there is not hyphenated. There is no hand-written hyphenator.

### Progress

- History is per entry. The row's position and duration hold a text offset and the entry's text length (named accessors). The offset counts characters in reading order across the spine; an image, a rule and each break between blocks count as one. It does not depend on font, size or window, so a position carries between devices. An entry is finished when its end is on screen or the offset passes 95%. Rows read "Ch. 3 · 42%", or "42%" for a whole book. Progress syncs like any history.
- After the last page of an HTML-chapter entry comes the next entry through `SeriesRepository.nextEntry`; the transition is a stop as in the comic reader.

### Downloads

- A book entry is an ordinary `downloads` row (`type = BOOK`, `kind = MANUAL`), never archived or evicted, counted in the kept bytes. EPUB URL: the row's path is the `.epub`, fetched to a part file with Range resume. HTML chapter: a folder with `chapter.html`, its images and `book.json` (image URL to file), built in `<base>.book.part/` and renamed when complete.
- `DownloadStore` deletes or moves a book folder only if it holds `book.json`, and a file only if it ends in `.epub`, under a managed location. The reader reads a download first, then the cache, then the source; what it fetches without a download goes to the app's cache folder, not the synced source cache.
- Downloads are not synced. A backup carries the row; a restore marks it done only when its file is there.

### Books on this device

- Library's "Open a book file" reads an EPUB, FB2, Markdown or text file the user picks under the built-in source "On this device" (source id `@device`, which no extension id can take). It is not an extension.
- The format comes from the content, not the name: a zip is an EPUB, a FictionBook XML document is FB2, other text is Markdown when it has a heading line or a code fence and plain text otherwise (the picked file's name settles text against Markdown: `.md`, `.markdown`; `.txt`); data with a NUL byte, or more than 5% control characters other than tab, line breaks, form feed and escape, is refused. The copy keeps the format's extension (`.epub`, `.fb2`, `.md`, `.txt`) and reading and positions work as for an EPUB (text offsets, table of contents, links). A copy of a non-EPUB format is limited to 20 MB.
- FB2: each top-level section of the main body is a chapter, nested sections are headings of the next levels, the notes body is the last chapter and note links go to it, pictures come from the `binary` elements, the declared encoding decodes the text. Markdown (GitHub flavour, JetBrains' parser, then the same conversion as an HTML chapter): chapters start at the shallowest heading level used at least twice, else it is one chapter; only http(s) links and images are kept, and the images of a local Markdown file are fetched from their URL when the book opens, as in an HTML chapter. Plain text: blank lines split paragraphs, hard-wrapped lines are joined, and a line alone such as "Chapter 3", "Part II", "Prologue" or "第三章" starts a chapter. Text that is not UTF-8 is read as windows-1252 (UTF-16 with a byte order mark is also read). The title is the book's own (FB2 `book-title`, first Markdown heading), else the first line, else "Untitled". A zipped FB2 (`.fb2.zip`) is not supported.
- The file is checked (DRM, fixed layout, parse), then copied into the app's data folder under the SHA-256 of its bytes; the app keeps no reference to the original path. The hash is the work id and the entry id; the work joins the library as a tracked work (Planned) with the book's title and no cover row (the cover is read from the copy).
- The library row, history row and reader settings sync; the file and its backup do not. A device without the file shows "Not on this device" with Open a book file; opening the same file there joins the same row and progress.
- The page of a local book is of one book: no volumes, chapters or downloads. It lists the book's table of contents from the copy (`LocalBookRepository.work`) and a line opens the book there; the line being read is marked, and the progress is the share of the text read, with that line's name. A copy with no contents says so. Mark as read and Mark as unread are in the overflow.
- A local work cannot be followed: no refresh, feed, notifications or follow button. "Remove from this device" deletes the copy and keeps the library row; a copy whose work left the library is deleted at the next start.
- Drag across text with a mouse or long-press a word on a touch screen to start a selection. Tap another passage to extend it, including after turning the page or scrolling. Use the selection actions to copy the passage or save it in one of four colors. Tap a saved highlight to change its color or remove it. Highlights sync with their document offsets across devices, independently of layout and font size.
- Add or edit a note from a saved highlight. Clear its text and choose **Remove note** to keep the highlight and remove its note. The **Notes** tab in the contents panel lists this document’s highlights and notes. Select a row to jump to its passage, or use **Export annotations** to save all rows as Markdown or JSON, with book, chapter, quote, note, color and reading percentage.

- Not supported: fixed-layout EPUB, pictures from files in Markdown, publisher CSS, tables as grids, MathML layout, text to speech on desktop (Android has Read aloud), PDF, MOBI, AZW.
- Every device in a sync group needs a version that knows books.

## Decisions

The extension API that carries `pages` and `book` is in [ADR 0003](adr/0003-extensions-are-sandboxed-scripts.md); a book is a series of entries on a shelf ([ADR 0019](adr/0019-every-work-is-a-shelf.md)). Layout rules shared with the other screens are in [docs/ui.md](ui.md).
