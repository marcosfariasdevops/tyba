# 0122: Books and the EPUB reader

Status: accepted, 2026-11-29. Issue #324. Builds on [0069](0069-image-sources-and-the-reader.md), [0104](0104-reader-settings-per-work.md), [0004](0004-downloads-archive.md) and [0079](0079-comic-chapter-downloads.md). Adds API 1.34.0 to [0002](0002-extension-format.md).

## Context
Some sources publish text: public-domain libraries, web novels and the user's own book server. People also keep EPUB files they bought DRM-free or downloaded. The series model already covers works, volumes and chapters ([0066](0066-series-and-seasons.md), [0068](0068-series-in-generic-terms.md)), and comics already show how a work that is read rather than played fits the library, history, downloads and sync ([0069](0069-image-sources-and-the-reader.md), [0079](0079-comic-chapter-downloads.md)). Four things are missing:
- a content type for text;
- a way for an extension to hand over a book;
- a reader that lays out text on desktop and Android;
- a way to read a file the user already has without an extension.

There is no WebView in the app, and the reader has to be one Compose Multiplatform screen like the comic reader.

## Decision

### The book model
- `ContentType.BOOK` (`"book"`) is a work of reflowable text. A work is a `Series` of type book, its volumes or parts are `Section`s and its entries are `Item`s of type book with an `EntryRef`. The labels default to volume and chapter. An item of type book with no entry is a whole book on its own.
- Inside the app an opened entry is a book document: its title, authors, language, description and reading direction, its chapters in reading order (each a list of blocks), and its table of contents. A block is a heading, a paragraph, a list item, preformatted text, an image or a rule. Its text is a list of runs with marks (bold, italic, underline, strike, code, superscript, subscript, small) and an optional link.
- Opening, following, the Feed, new-chapter notifications, Updates, tracking (statuses named Reading as for comics, a score scale of its own per [0098](0098-score-scale-per-media-type.md)), groups, smart playlists, backup and sync use the series paths unchanged. Books are not pushed to AniList or MyAnimeList ([0097](0097-anilist-and-myanimelist-write-only-sync.md)).
- A book entry is read, not played. It never joins the queue, it has no like, dislike or watch later, and it has no audio-only download. Like a comic, it has no bookmarks.
- Browse has a Books type in its type bar ([0100](0100-browse-by-type.md)), and a book's series page has the same volume shelf as a comic's ([0080](0080-a-comics-volumes-are-a-shelf-of-covers.md), [0114](0114-every-work-is-a-shelf-grouped-by-presets.md)).

### API 1.34.0 (additive)
- `ContentType.BOOK`. `Manifest.types`, `SourceSpec.types` and `FeedSection.type` may name it.
- Optional `book(itemId)` returns `BookContent`, which has exactly one of two shapes:
  - **EPUB URL**: `epub` is an http(s) URL of an EPUB file that holds the whole entry. The host fetches it with `headers` and splits it into chapters by its spine. A source that serves EPUB files usually lists one entry per book.
  - **HTML chapter**: `html` is the entry's text as an HTML or XHTML fragment. A source that serves chapters lists one entry per chapter. `baseUrl` resolves its relative links and images, and `headers` are sent with every image request of that entry, as `Pages.headers` are for comics.
- A result with both shapes or with neither fails the call. Without `book`, a book item shows "This source cannot open books".
- **Compat rule.** A manifest that names `book` in `types` or in a source's `types` needs `minApi` 1.34.0, or it is refused like a 1.31.0 `types` list below its version. The host calls `book` only on an extension whose `minApi` is 1.34.0 or later, so an older bundle that happens to export a function of that name is never asked. A host on 1.33.0 or older refuses a 1.34.0 extension with "update the app", as for every minor.
- The extension harness records and replays `book` like any other call.

### Reading an EPUB
- The file is read with `java.util.zip` (random access, so a large book is not loaded whole) and parsed with ksoup: its XML parser for `container.xml`, the OPF package, the NCX and the navigation document, and its HTML parser for content documents. Both are already dependencies, and both run in the shared code on the JVM and on Android.
- EPUB 2 and EPUB 3 are both read:
  - the spine gives the reading order, linear or not;
  - the table of contents comes from the EPUB 3 navigation document, else from the EPUB 2 NCX, else from the spine;
  - the cover is the `cover-image` item, else the EPUB 2 `cover` meta;
  - `page-progression-direction="rtl"` makes paged mode turn right to left.
- **Refused, with a message that says why:**
  - **DRM.** The file is refused when it has a `META-INF/rights.xml`, or when its `META-INF/encryption.xml` lists a resource encrypted any other way than the IDPF or Adobe font obfuscation. Font obfuscation alone is not DRM, and those fonts are never used anyway.
  - **Fixed layout.** The file is refused when the package's `rendition:layout` is `pre-paginated`. A spine item that sets its own fixed layout is read as reflowable text.
  - **Broken files:**
    - a file that is not a zip;
    - a file with no container, no package or an empty spine;
    - an EPUB larger than 100 MB;
    - a content document larger than 16 MB uncompressed;
    - an archive with more than 10,000 entries.
- An EPUB is untrusted input. Its parser has a fuzz target like the other readers ([testing](../testing.md)).

### The renderer
- **The app has its own Compose renderer.** It turns XHTML into Compose text, with no WebView and no CSS engine.
- **Supported subset:**
  - headings `h1` to `h6`;
  - paragraphs and `div`s;
  - `br`;
  - emphasis (`em`, `i`, `strong`, `b`, `u`, `s`, `del`);
  - `code`, `kbd` and `pre`;
  - `sup`, `sub` and `small`;
  - links;
  - ordered and unordered lists, nested;
  - block quotes, as indentation;
  - `hr`;
  - images (`img`, and an SVG `image` as on cover pages);
  - figures, with the caption as a small paragraph;
  - definition lists (the term in bold, the description indented).
- **Simplified:** a table becomes one paragraph per row with its cells separated by " · ", and MathML shows as its text. Scripts, styles and hidden elements are dropped.
- **No publisher CSS, fonts or colours apply.** The reader's own font, size, line spacing, margins and theme do. The one exception is centred text (`<center>`, or `text-align: center` in a `style` attribute).
- **Links.** An internal link jumps to its chapter and anchor. An http(s) link opens through the app's one way of opening web links ([0003](0003-extension-trust.md)). Any other link is plain text.
- **Images:**
  - an EPUB's images are decoded from the file;
  - an HTML chapter's images load through the app's image loader, which applies the proxy, DNS-over-HTTPS and the data saver ([0024](0024-proxy-and-dns-over-https.md));
  - an image is scaled to the text column and capped at the page height.

### Paged and scroll
- **Paged.** One chapter is laid out at a time into pages of the window, less the margins. A tap at the edge, a swipe, the arrow keys or Page Up and Page Down turn a page, following the book's direction. The edge zones follow the comic reader's tap zones setting ([0069](0069-image-sources-and-the-reader.md)). The page break is a pure function of the measured lines: a line never splits, an image or line taller than a page gets a page of its own, and a heading is never the last thing on a page.
- **Scroll.** The whole entry is one continuous column, and the keys and the wheel scroll it.
- On a wide window the text column is capped at a readable width and centred. There are no two-page spreads.
- **Chrome.** The chrome uses Material 3 overlays as in the comic reader ([0050](0050-material-overlays.md)):
  - a top bar with the work and the chapter;
  - a bottom bar with a slider over the whole entry, the table of contents and the settings;
  - a tap in the middle shows and hides both bars.
- After the last page of an HTML-chapter entry comes the next entry, through `nextEntry`, and the transition is a stop ([0096](0096-chapter-transition-is-a-stop.md)).

### Reader settings per work
- The book settings are:
  - flow: paged or scroll;
  - font: serif or sans-serif;
  - text size, in six steps;
  - line spacing: tight, normal or loose;
  - margins: narrow, normal or wide;
  - theme: follow the app, light, sepia or dark;
  - tap zones, shared with the comic reader.
- They follow [0104](0104-reader-settings-per-work.md). Their defaults are in Settings > Reader > Books. A change in the reader's sheet is saved for that work only (`reader.work.<source>.<series>.book.<setting>`, synced), and "Use defaults" drops every value the work holds. A book with no series has no work, so its sheet sets the defaults.
- The comic settings are not shown for a book, and the book settings are not shown for a comic.

### Progress and position
- History stays per entry, as video and comic progress do. For a book, the row's position and duration hold a text offset and the entry's text length, read through named accessors so no code treats them as time.
- **The offset** counts the characters of the entry's text in reading order, across every spine item of an EPUB. An image or a rule counts as one, and so does each break between blocks. It does not depend on the font, the size or the window, so a position read on a phone opens at the same place on a desktop.
- **Finished.** An entry is finished when its end is on screen (the last page, or the bottom of the column), or when the offset passes 95% of the length. Continue reopens at the offset, or moves on to the next entry ([0067](0067-series-continue-from-history.md)). Rows read "Ch. 3 · 42%", or "42%" for a whole book.
- Progress syncs like any history ([0028](0028-device-sync.md)).

### Downloads
- **A book entry is an ordinary `downloads` row** (`type = BOOK`, `kind = MANUAL`). Like a comic chapter it is never archived or evicted, and it counts in the kept bytes ([0079](0079-comic-chapter-downloads.md)).
  - **EPUB URL:** the row's path is the `.epub` file. It is fetched to a part file with Range resume and renamed when complete.
  - **HTML chapter:** the row's path is a folder with `chapter.html`, its images and a `book.json` that maps each image URL to its file. The fetch runs in `<base>.book.part/` and is renamed when every file is there.
- **Guard.** `DownloadStore` deletes or moves a book folder only when it holds `book.json`, and a book file only when it ends in `.epub`, under a managed location, as for chapter folders.
- **The reader reads a download first**, then the cache, then the source. What the reader fetches without a download (the EPUB file or the chapter's HTML) is kept in the app's cache folder ([0062](0062-cache-spares-the-sources.md)). It is not kept in the synced source cache.
- Download volume and the series' chapter picker queue book entries as they do comic chapters. Downloads are not synced. A backup carries the row, and a restore marks it done only when its file is there.

### Books on this device
- **The local source.** An EPUB the user picks with Library's "Open a book file" lives under a built-in source, "On this device" (source id `@device`, which no extension id can take). It is not an extension and does no scraping: it only reads the file.
- **The copy.** The file is checked first (DRM, fixed layout, a parse). It is then copied into app storage under the SHA-256 of its bytes. This is the app's own data folder, not a downloads location. The app keeps no reference to the original path.
- **The work.** The hash is both the work id and the entry id. The work joins the library as a tracked work (Planned) with the book's title. The library row carries no cover; the cover is read from the copy on the device that has it.
- **Sync.** The library row, the history row and the reader settings sync. The file does not, and it is not in backups (no media, [0085](0085-backup-sections-and-merge.md)).
  - On a device without the file, the work shows as "Not on this device" with Open a book file.
  - Opening the same file there gives the same hash, so it joins the same row and progress.
- **Not followable.** A local work has no refresh, no feed, no new-entry notifications and no follow button.
- **Removing.** "Remove from this device" deletes the copy and keeps the library row. A copy whose work is no longer in the library, removed here or on another device, is deleted the next time the app starts.

### Out of scope
- Audiobooks, which come in a later issue.
- Fixed-layout EPUB.
- Publisher CSS and fonts, tables as grids, and MathML layout.
- Footnote pop-ups, text selection, highlights, notes, bookmarks, search inside a book, text to speech.
- PDF, MOBI and AZW.

## Alternatives
- **A WebView renderer** (Android WebView, JCEF on desktop). It renders full CSS, but it means two engines with two behaviours, a large JCEF download on desktop, and pagination done in JavaScript inside a page the app does not control.
- **Readium's Kotlin toolkit.** It is Android-only and built on a WebView, so desktop would need a second reader.
- **epublib and similar Java EPUB libraries.** They are unmaintained, and the parsing they add over `java.util.zip` and ksoup is small.
- **Converting a book to comic-like pages server-side or in the extension.** Text would no longer reflow, and font and size would be lost.
- **Progress as a page number.** Pages change with the font, the size and the window, so a page from one device is a different place on another.
- **Keeping a reference to the picked file instead of a copy.** Android revokes picker grants, and desktop files move. A copy named by its hash also lets two devices find the same book.
- **Local books as downloads of the local source.** Downloads can be moved or evicted by rules made for media. The local copy is the work itself.

## Consequences
- Extensions see an additive change: a type and one optional call. Real book sources belong in `tyba-extensions` ([0003](0003-extension-trust.md)).
- No new dependency.
- Every `when` over `ContentType` handles `BOOK`. The type traits gain "opens in a reader" and "portrait art", which comics and books share.
- A book's text offsets come from the app's parser. A later change to how the parser counts text can move a saved position a little, though never outside its chapter's neighbourhood.
- Every device in a sync group needs a version that knows books, because an older one has no book type for the rows it receives.
- A large EPUB fetched from a source costs the whole file once before the first page shows. It is cached afterwards.
- Text is laid out per chapter in paged mode. Opening a very long chapter measures all of it before its first page shows.
