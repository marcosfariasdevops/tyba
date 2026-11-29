# Grill: books and an EPUB reader (#324)

## Questions and answers

- How does the reader render text? An own Compose renderer that parses EPUB XHTML into Compose text: headings, paragraphs, emphasis, lists, block quotes, images and links. It does not use a WebView. Complex CSS layouts and tables are simplified.
- How do you move through a book? You can turn pages (tap or swipe) or scroll continuously. The mode is set per work, as in the comics reader (ADR 0104).
- Can you open an EPUB from the device without an extension? Yes, in this wave. An .epub picked from a file is kept in the library.
- Scope: the whole issue except audio. That covers:
  - the book content type;
  - an extension returning an EPUB URL or HTML chapters;
  - the reader, with font, size, line height and theme per work;
  - progress per entry in history;
  - downloads for offline reading.
  Audiobooks are a later issue.

## Assumptions (the planner applies these; the ADR records them)

- An extension serves a book in one of two shapes:
  - a single entry with an EPUB URL, which the app splits into chapters by its spine;
  - entries that are chapters, each returned as an HTML fragment.
  Supporting this needs a new extension API minor (the next after 1.33.0) and a compat rule.
- Progress is saved per entry as a position inside it (chapter plus character offset, or a fraction), the way video and comics progress live in history. It syncs like other history.
- A local EPUB:
  - is copied into app storage; the app does not keep a reference to the path;
  - its work lives under a built-in local source ("On this device"). That source is not an extension and does no scraping; it only reads the file.
  - its library row and progress sync, but the file does not, like downloads;
  - on another device, the work shows as not on that device.
- Downloads reuse the downloads archive (ADR 0004 and ADR 0079): either the EPUB file, or each chapter's HTML plus its images.
- Reader settings per work reuse the ADR 0104 mechanism: font family, size, line height, margins and theme (light, sepia, dark), plus paged versus scroll.
- DRM-protected EPUBs are refused with a clear message.
- EPUB 2 and EPUB 3 are both read. Fixed-layout EPUB is out of scope; it is refused, or opened as images if that is cheap.
- No source or scraping code goes into this repo (ADR 0003). The test fixtures are small EPUBs made for the tests.
