# Image sources: works with chapters of pages, and a reader

Issue: #144 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/144)
Branch: `feat/144-image-sources`

## Goal
Sources whose works are sets of images (manga, webtoon, comics) work like any other source: a work has a page with volumes and chapters, it can be followed, new chapters reach the Feed and notifications, and a chapter opens in a reader that remembers the page. One Compose Multiplatform reader for desktop and Android, Material 3 adaptive like every other screen.

## Approach
- **Reuse the series model** ([ADR 0066](../../docs/adr/0066-series-and-seasons.md), [0067](../../docs/adr/0067-series-continue-from-history.md)). Work = `Series`, volume = `Season` (a source without volumes has one), chapter = `Item` with `EpisodeRef` (`number` is a `Double`, so 10.5 fits). Following, refresh, Feed, Updates, groups, backup and sync need no second path.
- **API 1.25.0 (additive).** `ContentType.COMIC`. The bundle implements `pages(itemId)` -> `List<PageImage>` (`url`, `headers`, `width`, `height`), the chapter's images in order. The host checks that `pages` exists, as it does for `series`. Optional `Series.readingMode` hint (`paged_ltr`, `paged_rtl`, `vertical`).
- **Libraries, chosen on their merits, no app code copied.** Mihon is a technical reference only.
  - Coil 3 (already used, through `coil-network-ktor3`, so proxy, DoH and headers apply).
  - Compose Foundation `LazyColumn` (vertical/webtoon) and `HorizontalPager` (paged, `reverseLayout` for RTL).
  - Zoom: candidate `io.github.panpf.zoomimage:zoomimage-compose-coil3` (Apache-2.0; zoom and Skia subsampling on JVM desktop and Android). Fallback: `net.engawapg.lib:zoomable` (documented pager handoff, no subsampling). The spike decides.
- **Reader screen.** Full-screen content with M3 overlays: a top app bar (work, chapter) and a bottom bar (page slider, previous/next chapter, reading mode) that hide on tap. Reading mode per work, a default in Settings. Preload the next pages, and the next chapter's first pages near the end. Keys and mouse wheel on desktop, edge taps on touch. After the last page, the next chapter (`Library.nextEpisode`).
- **Progress.** History stays per chapter. A comic's `positionMillis`/`durationMillis` hold page index and page count (no migration; named accessors `pageIndex`/`pageCount` so no caller reads them as time). Finished = last page seen. The series page and history rows read "Ch. 12 · p. 8/20" for a comic.
- **Not in the first slice:** chapter downloads (N images in a folder, a new download kind), animated GIF/WebP on desktop (Coil supports animation on Android only; desktop shows the first frame), AVIF/JXL on desktop (Skia support unknown; show a "format not supported" page).

## Steps
- [ ] **Spike** (`spikes/comic-reader`): zoomimage + Coil 3 on desktop and Android in `LazyColumn` and `HorizontalPager`. Check: pinch/double-tap/wheel zoom; scroll and page handoff while zoomed and not zoomed; a 800x30000 webtoon strip renders with subsampling and bounded memory; WebP decodes on desktop. Record the result and choose the zoom library.
- [ ] **ADR 0068** "Image sources and the reader": the API, the libraries and why (spike numbers), progress as page index, what is left out. Add § 1.25.0 to [ADR 0002](../../docs/adr/0002-extension-format.md). Update `docs/PRD.md` media types.
- [ ] **API 1.25.0** (`extension-api`, beta: merge request, `jvm-check`): `ContentType.COMIC`, `PageImage`, `pages`, `Series.readingMode`; runtime `hasPages/pages`; harness call; fake-channel comic work (2 volumes, chapters with generated page images of mixed sizes, one tall strip).
- [ ] **Core**: `Library.chapterPages(source, itemId)` (cached like `seasonEpisodes`, ADR 0062), `recordPageProgress`, page accessors on `HistoryEntry`, reading-mode preference per work (`Pref`), every `ContentType` `when` handles `COMIC` (Browse filters, type icons, Feed and history rows). Tests in `:core:jvmTest`.
- [ ] **UI: open a comic.** Every place that plays an item opens the reader for `COMIC` (cards, series page Continue/Play, history, queue, links). Comic type in filters and the content-type icon.
- [ ] **UI: reader.** Vertical and paged modes, zoom, overlays, page slider, preload, next chapter, keys and wheel on desktop, progress saved on page change and on leave.
- [ ] **Verify** with verify-tyba against the fake-channel comic work: open from the series page, read, leave, Continue lands on the same page, next chapter after the last page, RTL paged mode.
- [ ] **Later, own issue:** chapter downloads; port a real source in `tyba-extensions`.

## Acceptance
- `./gradlew :core:jvmTest` and the extension-api checks green; new tests for `chapterPages`, page progress and next chapter.
- The reader reads the fake comic work on desktop (Flatpak) and Android with zoom, both modes and resumed page.
