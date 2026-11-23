# Image sources: works with chapters of pages, and a reader

Issue: #144 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/144)
Branch: `feat/144-image-sources`

## Goal
Sources whose works are sets of images (manga, webtoon, comics) work like any other source: a work has a page with volumes and chapters, it can be followed, new chapters reach the Feed and notifications, and a chapter opens in a reader that remembers the page. One Compose Multiplatform reader for desktop and Android, Material 3 adaptive like every other screen.

## Approach
- **Generalize the series model** ([ADR 0066](../../docs/adr/0066-series-and-seasons.md), [0067](../../docs/adr/0067-series-continue-from-history.md)) before adding comics, so a manga is not described in episode terms. No extension uses 1.24.0 yet, so the rename is cheap now.
  - `Series` stays (fits TV, podcasts, manga and comics). `Season` -> `Section`, `Series.seasons` -> `sections`, `season(seriesId, seasonId, cursor)` -> `section(seriesId, sectionId, cursor)`. `EpisodeRef` -> `EntryRef` (`sectionId`, `section`, `number`), `Item.episode` -> `Item.entry`.
  - The series names its terms: `Series.sectionLabel` (`season`, `volume`, `arc`, `part`) and `Series.entryLabel` (`episode`, `chapter`, `issue`, `track`). Defaults come from the content type (video and podcast: season/episode; comic: volume/chapter). The UI writes "S2 · E5" or "Vol. 2 · Ch. 5" from them, translated.
  - Wire compatibility: the JSON reader also accepts the 1.24.0 keys (`seasons`, `seasonId`, `season`, `episode`) through `@JsonNames`, so a bundle written for 1.24.0 keeps working. `hasSeries` also accepts a bundle exporting `season`.
  - Core and UI follow the same names (`SeriesInfo`, `sectionEntries`, `nextEntry`, `entry` columns). The database keeps its column names where a rename would only cost a migration; Room maps them.
  - Work = `Series`, volume = `Section` (a source without volumes has one), chapter = `Item` with `EntryRef` (`number` is a `Double`, so 10.5 fits). Following, refresh, Feed, Updates, groups, backup and sync need no second path.
- **API 1.25.0** (generic series, [ADR 0068](../../docs/adr/0068-series-in-generic-terms.md)) and **1.26.0** (comics, [ADR 0069](../../docs/adr/0069-image-sources-and-the-reader.md)), both additive. 1.26.0: `ContentType.COMIC`, `pages(itemId)` -> `Pages` (`images`: `PageImage` with `url`, `width?`, `height?`; chapter `headers`), `Series.readingMode` (`vertical`, `paged-ltr`, `paged-rtl`).
- **Libraries, chosen on their merits, no app code copied.** Mihon is a technical reference only.
  - Coil 3 (already used, through `coil-network-ktor3`, so proxy, DoH and headers apply).
  - Compose Foundation `LazyColumn` (vertical/webtoon) and `HorizontalPager` (paged, `reverseLayout` for RTL).
  - Paged modes: `io.github.panpf.zoomimage:zoomimage-compose-coil3` 1.7.0 (Apache-2.0). The spike ([RESULT](../../spikes/comic-reader/RESULT.md)) passed zoom, pan, pager handoff, LTR/RTL, spreads (`Modifier.zoom` on a `Row`) and wheel zoom on desktop. It must run on the Swing EDT, so UI tests and verify-tyba journeys that touch the reader run there.
  - Vertical mode: our own zoom (a `graphicsLayer` scale on the `LazyColumn`; horizontal drag pans, vertical drag scrolls the list) and our own slicing of tall pages (taller than about 2.5x their width, into slices of at most 4096 px decoded at the column width). Coil alone squashes an 800x30000 strip to 109x4096, and `Modifier.zoom` captures the vertical scroll once zoomed.
- **Reader screen.** Full-screen content with M3 overlays: a top app bar (work, chapter) and a bottom bar (page slider, previous/next chapter, reading settings) that hide on tap. Preload the next pages, and the next chapter's first pages near the end. Keys and mouse wheel on desktop, edge taps on touch (left/right zones follow the reading direction). After the last page, the next chapter (`Library.nextEntry`).
- **Reading modes.** Per work, with a default in Settings and the source's `readingMode` hint as the first value:
  - **Vertical**: pages in one scrolling column, with a page gap setting (none for webtoon strips, small, large).
  - **Left to right** and **right to left**: paged, one swipe or key per screen.
- **Adaptive layout** (M3 window size classes, `paneSizeClass` as on the other screens):
  - Compact and medium: one page per screen in the paged modes; vertical fills the width.
  - Expanded and larger, or any landscape window wider than tall: two pages side by side (a spread) in the paged modes, ordered by the reading direction. A wide page (width > height, a double-page scan) shows alone. A "first page alone" toggle shifts the pairing so spreads line up with the print. Vertical caps the column at a readable width, centred, instead of stretching.
  - A "pages per screen" setting (auto, one, two) overrides auto.
  - Fit setting: fit screen, fit width, fit height. Zoom works on the whole spread.
- **Progress.** History stays per chapter. A comic's `positionMillis`/`durationMillis` hold page index and page count (no migration; named accessors `pageIndex`/`pageCount` so no caller reads them as time). Finished = last page seen. The series page and history rows read "Ch. 12 · p. 8/20" for a comic.
- **Not in the first slice:** chapter downloads (N images in a folder, a new download kind), animated GIF/WebP on desktop (Coil supports animation on Android only; desktop shows the first frame), AVIF/JXL on desktop (they fail to decode with Skiko 0.150.2; the page shows "format not supported").

## Steps
- [x] **Spike** (`spikes/comic-reader`, desktop only; Android checked on a device in the reader step): zoomimage + Coil 3 on desktop and Android in `LazyColumn` and `HorizontalPager`. Check: pinch/double-tap/wheel zoom; scroll and page handoff while zoomed and not zoomed; zoom on a two-page spread (one zoomable holding a `Row` of two images); a 800x30000 webtoon strip renders with subsampling and bounded memory; WebP decodes on desktop. Record the result and choose the zoom library.
- [x] **ADR 0068** "Series in generic terms": `Section`, `EntryRef`, the labels, the 1.24.0 keys still read. Amends 0066/0067.
- [x] **ADR 0069** "Image sources and the reader": the API, reading modes, the adaptive layout (spreads), the libraries and why (spike numbers), progress as page index, what is left out. Add § 1.25.0 and § 1.26.0 to [ADR 0002](../../docs/adr/0002-extension-format.md). Update `docs/PRD.md` media types.
- [x] **Generalize series, API 1.25.0** (own branch, before comics): rename across `extension-api`, runtime, harness, fake-channel, core, UI and tests; labels with defaults per content type; `@JsonNames` for the 1.24.0 keys with a test that a 1.24.0-shaped bundle still loads; strings for each label in every locale. No behaviour change for video series.
- [x] **API 1.26.0** (`extension-api`, beta: merge request, `jvm-check`): `ContentType.COMIC`, `Pages`, `PageImage`, `pages`, `Series.readingMode`; runtime `hasPages/pages`; harness call; fake-channel comic work (2 volumes, chapters with generated page images of mixed sizes, one wide double-page scan, one tall strip).
- [x] **Core**: `Library.chapterPages(source, itemId)` (cached like `seasonEpisodes`, ADR 0062), `recordPageProgress`, page accessors on `HistoryEntry`, reading-mode preference per work (`Pref`), every `ContentType` `when` handles `COMIC` (Browse filters, type icons, Feed and history rows). Tests in `:core:jvmTest`.
- [x] **UI: open a comic.** Every place that plays an item opens the reader for `COMIC` (cards, series page Continue/Play, history, queue, links). Comic type in filters and the content-type icon.
- [x] **UI: reader.** Vertical (with page gap, own zoom, tall pages sliced), left-to-right and right-to-left modes; one page or a spread by window size class, wide pages alone, first-page-alone toggle, pages-per-screen and fit settings; zoom; overlays, page slider, preload, next chapter; keys and wheel on desktop; progress saved on page change and on leave. Pairing and page-to-screen mapping as a pure function with unit tests (spreads, wide pages, RTL order, offset).
- [x] **verify-tyba on the EDT:** the journey driver runs its steps on the Swing event thread (as the spike does), so zoomimage's main-thread check holds.
- [x] **Verify** with verify-tyba against the fake-channel comic work: open from the series page, read, leave, Continue lands on the same page, next chapter after the last page, RTL paged mode, a spread on a wide window and one page on a narrow one, vertical with and without gap. Done on desktop (`reader-paged-desktop`, `reader-paged-phone`, `reader-vertical` journeys); Android still needs a device.
- [ ] **Later, own issue:** chapter downloads; port a real source in `tyba-extensions`.

## Acceptance
- `./gradlew :core:jvmTest` and the extension-api checks green; new tests for `chapterPages`, page progress and next chapter.
- The reader reads the fake comic work on desktop (Flatpak) and Android with zoom, both modes and resumed page.
