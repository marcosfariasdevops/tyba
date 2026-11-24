# 0069: Image sources and the reader

Status: accepted, 2026-11-23. Issue #144. Builds on [0068](0068-series-in-generic-terms.md). Adds API 1.26.0 to [0002](0002-extension-format.md). Spike: [spikes/comic-reader](../../spikes/comic-reader/RESULT.md).

## Context
Some sources publish works made of images: manga, manhwa and webtoons, comics. A work has chapters, sometimes grouped in volumes, and a chapter is an ordered list of page images. The series model already covers works, volumes and chapters ([0066](0066-series-and-seasons.md), [0068](0068-series-in-generic-terms.md)). What is missing is a content type, a way to list a chapter's pages, and a reader. The reader has to be one Compose Multiplatform screen for desktop and Android, Material 3 adaptive like the rest of the app ([0046](0046-material3-adaptive-feed-first.md), [0051](0051-pane-size-classes.md)). Mihon is a technical reference only. Its reader is built on Android Views and cannot run on desktop, and no code is copied from it.

## Decision

### API 1.26.0 (additive)
- `ContentType.COMIC` (`"comic"`). A work is a `Series` of type comic. Volumes are `Section`s; a source without volumes has one section. Chapters are `Item`s with an `EntryRef`. Labels default to volume and chapter.
- Optional `pages(itemId)` -> `Pages`. `images` holds the chapter's page images in reading order, each `PageImage` with `url`, `width?` and `height?`. `headers` are sent with every image request of that chapter (`Referer`, cookies), as `Streams.playerHeaders` are for playback. The host checks that `pages` exists. Without it, a comic item shows "This source cannot open chapters".
- Optional `Series.readingMode` hint: `vertical`, `paged-ltr` or `paged-rtl`. The reader uses it until the user picks a mode for that work.

### Following, Feed, history
- Following a work, refresh, the Feed, new-chapter notifications, Updates, groups, smart playlists, backup and sync are the series paths, unchanged.
- History stays per chapter. For a comic, the row's position and duration hold the page index and the page count, read through named accessors (`pageIndex`, `pageCount`) so no code treats them as time. A chapter is finished when its last page has been seen. Continue reopens the last chapter at its page, or moves on to the next chapter, as in [0067](0067-series-continue-from-history.md). History and series rows read "Ch. 12 · p. 8/20".

### Reader
- **Opening.** Every place that plays an item (cards, the series page, history, queue, links) opens the reader instead when the item is a comic.
- **Modes**, saved per work, with a default in Settings:
  - **Vertical**: one continuous column, with a page gap of none (for webtoon strips), small or large.
  - **Left to right** and **right to left**: paged, one swipe, key or edge tap per screen. Edge taps follow the reading direction.
- **Adaptive layout.**
  - Compact and medium widths show one page per screen.
  - Expanded and wider, or any window wider than it is tall, show two pages side by side in the paged modes, in reading order. A wide page (width greater than height, a double-page scan) stands alone. "First page alone" shifts the pairing so the spreads match the printed book.
  - "Pages per screen" (auto, one, two) overrides auto. Fit can be screen, width or height.
  - In vertical mode the column is capped at a readable width and centred instead of stretching.
  - The pairing is a pure function, with unit tests.
- **Chrome.** M3 overlays: a top app bar (work, chapter) and a bottom bar (page slider, previous and next chapter, reading settings). Tapping the middle of the page shows and hides them ([0050](0050-material-overlays.md)). On desktop, the arrow keys, Page Up/Down and the wheel work as well.
- **Flow.** The next pages preload, and the next chapter's first pages preload near the end. After the last page comes the next chapter, through `nextEntry`.

### Libraries
- **Coil 3** loads the images. It is already in the app, and through `coil-network-ktor3` it goes through the proxy and DNS-over-HTTPS ([0024](0024-proxy-and-dns-over-https.md)) and sends the chapter's headers.
- **Paged modes** use Compose Foundation's `HorizontalPager` (`reverseLayout` for right to left) with **zoomimage** (`io.github.panpf.zoomimage:zoomimage-compose-coil3`, Apache-2.0).
  - It passed every paged case in the spike on desktop: double-tap and wheel zoom, pan, handing the swipe to the pager at the image's edge, both directions, and a spread zooming as one image (`Modifier.zoom` on a `Row`).
  - It must be called on the Swing event thread on desktop. The App already is, and UI tests and verify-tyba journeys that open the reader run their steps on that thread too.
- **Vertical mode is our own code.**
  - Zoom: the column is scaled with `graphicsLayer`; a horizontal drag pans and a vertical drag scrolls the list. zoomimage's modifier on a `LazyColumn` keeps the vertical drag for its own pan once zoomed.
  - Tall pages (taller than about 2.5 times their width) are cut into slices of at most 4096 px, each decoded at the column width. Coil alone squashes an 800x30000 strip to 109x4096, which cannot be read.

### Left for later
- Chapter downloads (N images per chapter) got their own issue and are done: see [0079](0079-comic-chapter-downloads.md).
- Animated GIF and WebP show their first frame on desktop, where Coil only animates on Android.
- AVIF and JPEG XL do not decode on desktop (Skiko 0.150.2). Such a page shows "This image format is not supported here".

## Alternatives
- **Mihon's reader.** It is built on Android Views (SubsamplingScaleImageView, ViewPager, RecyclerView, PhotoView), so desktop would need a second reader.
- **Telephoto.** It has good Android subsampling, but desktop subsampling is not confirmed and releases are months apart.
- **Zoomable (usuiat).** It handles the pager well but has no subsampling at all. zoomimage covers the same pager cases and also fills the width on tall pages.
- **Comics as items with parts, one part per page.** Pages are not things to queue, sync or show in lists, and progress per part would be one history row per page.

## Consequences
- Extensions see an additive change: a type, one optional call and a hint. Ports of real sources belong in `tyba-extensions` ([0003](0003-extension-trust.md)).
- A new dependency: zoomimage and its core modules. The reader is the only screen that uses it.
- Every `when` over `ContentType` handles `COMIC`: type filters, icons, rows, and opening an item.
- Android is checked on a device during the reader work. The spike ran on desktop only.

## Addendum 2026-11-24: chapter downloads
- Chapters now download for offline reading, and `chapterPages` reads the downloaded pages first. See [0079](0079-comic-chapter-downloads.md).
