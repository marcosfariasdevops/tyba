# 0079: Comic chapter downloads

Status: accepted, 2026-11-24. Extends [0004](0004-downloads-archive.md) and [0069](0069-image-sources-and-the-reader.md). The "comics are manual only" point is superseded by [0142](0142-download-ahead-and-delete-after-read.md): chapters downloaded ahead are archive rows, and read chapters can be deleted.

## Context
[0069](0069-image-sources-and-the-reader.md) left chapter downloads for later: a chapter is N images, not one file. The download queue already handles claim, parallelism, retries, pause, resume, cancel, the removed list and the relay route. The goal is to reuse all of it, so a chapter reads offline the way a downloaded video plays.

## Decision
- **A chapter is an ordinary `downloads` row** (`type = COMIC`, `kind = MANUAL`). Its `path` is a directory with the page files and a `pages.json` (page count, file name per page, width and height). Names in `pages.json` are relative, so moving the folder breaks nothing.
- **Temp folder.** The fetch runs in `<loc>/<fileBase>.chapter.part/`. When every page is done, it is renamed to `<loc>/<fileBase>/`. A half chapter is never visible as a finished one.
- **Pages come one after another** with `fetchTo`: Range resume and the source's `Pages.headers`. The file extension comes from the URL when it is an image extension, else `img`. A changed page count restarts from page 1.
- **Database 32** (AutoMigration 31 to 32): `downloads.pagesDone INTEGER NOT NULL DEFAULT 0` and `downloads.pageCount INTEGER` (null until known). `pagesDone` is updated after each page.
- **Delete and move guard.** `DownloadStore` deletes or moves a directory only when it is under a managed location, is not a location root, and contains `pages.json`. A restored backup can carry any path, so the guard is not optional.
- **`chapterPages` reads local pages first.** `Library.chapterPages` returns the downloaded pages (file URIs) unless `forDownload` is set. The reader and its preload work offline with no UI change. The download itself passes `forDownload`, so it asks the source. `localMedia` is null for paged types.
- **Comics are manual only.** `COMIC` is downloadable and not archivable. Chapter rows count in `keptBytes` and are never evicted.
- **A whole volume.** `downloadSection` walks the section to its end and queues every openable chapter. Unavailable chapters are skipped and existing rows are left alone.
- **Unavailable.** A source with no `pages` capability, or an empty page list, fails the row with `UNAVAILABLE_ERROR`. Resume refuses it.
- **Backup** carries `pagesDone` and `pageCount`. An older backup reads 0 and null. On restore, a row is DONE when its folder exists, else MISSING.
- **Downloads are not synced**, as for video: the files are on one device.
- `audioOnly` is ignored for paged types, and a comic's menu offers one Download.

## Amendment (#150)
- **Picking chapters.** A series page queues a pick instead of a whole volume: Unread, Read or All, then the first 5, 10, 20 or all of them in reading order (section order, then entry order) across every section. Read means the history row is finished; downloaded chapters are skipped. `DownloadManager.seriesChapters` walks every section with the same cycle guard as `downloadSection`; `pickChapters` is pure.
- **Grouped by series.** The Downloads screen groups comic rows by source and `entry.seriesId` (`seriesDownloads`); a chapter row without an entry is its own group. Bulk pause, resume, cancel and delete loop over the single-row operations, so each keeps its guards.

## Alternatives
- **One row per page.** Pages are not things to queue or list, and the Downloads page would show hundreds of rows per chapter.
- **A zip or CBZ per chapter.** It needs an archive reader on both platforms, and Coil reads files as they are.

## Consequences
- Signed page URLs can expire. A retry or resume after a long pause may fail on the old URLs; the row stays queued and a changed list restarts the chapter.
- AVIF and JPEG XL still do not decode on desktop ([0069](0069-image-sources-and-the-reader.md)). They download, but show "This image format is not supported here".
- No free-space cap, like video: a chapter can fill the disk.
- `DownloadHost` and the platform hosts do not change. The Android notification averages per-row fractions, because a chapter has no byte total up front.

## Left out
- A real image source belongs in `tyba-extensions` ([0003](0003-extension-trust.md)); it stays open on #144.
- Running the reader on an Android device is not checked here; it stays open on #144.

## Addendum 2026-11-30: AVIF and JPEG XL
- Downloaded AVIF and JPEG XL pages decode on the desktop like any other; see [0141](0141-animated-pages-avif-and-jpeg-xl.md).
