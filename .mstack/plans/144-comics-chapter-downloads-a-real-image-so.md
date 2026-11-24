# Comics: chapter downloads, a real image source, reader on Android

Issue: #144 (http://localhost:3000/marcosfariasdev/tyba/issues/144)
Branch: `feat/144-chapter-downloads`

## Goal

Download a comic chapter, or a whole volume, for offline reading, the way video downloads work. The reader reads the downloaded pages with no network. Out of scope here: a real image source (lives in `tyba-extensions`, ADR 0003) and running the reader on an Android device; both stay open on #144.

## Approach

- A chapter is an ordinary `downloads` row (`type = COMIC`, `kind = MANUAL`) whose `path` is a **directory** of page files plus `pages.json` (count, file name per page, width/height; relative names). It runs in `<loc>/<fileBase>.chapter.part/` and is renamed to `<loc>/<fileBase>/` when every page is done. Pages are fetched one after another with `fetchTo` (Range resume, `Pages.headers`); file extension from the URL when it is an image extension, else `img`.
- Queue, claim, parallelism, retries, pause, resume, cancel, the removed list and the relay route are reused. `DownloadHost` and the platform hosts do not change.
- **Database 32** (AutoMigration 31->32): `downloads.pagesDone INTEGER NOT NULL DEFAULT 0` and `downloads.pageCount INTEGER` (null until known). Updated after each page. Schema JSON exported.
- `DownloadStore` deletes and moves directories, but only a directory under a managed location, not a location root, and containing `pages.json` (a restored backup can carry any path).
- `Library.chapterPages` reads the downloaded pages first (file URIs), unless `forDownload`; so the reader and its preload work offline with no UI change. `localMedia` is null for paged types.
- Comics are downloadable but never archived (`archivable = false`); chapter rows are MANUAL, count in `keptBytes` and are never evicted.
- Backup: `BDownload` carries the new fields (an older backup reads 0/null); restore marks DONE when the folder exists, else MISSING. Downloads are not synced.
- ADR 0079 "Comic chapter downloads" records the above; addenda in 0004 and 0069.

## Core interface

```kotlin
// library/ItemTraits.kt: COMIC downloadable = true, archivable = false
// library/Entities.kt: DownloadEntry gains
public val pagesDone: Int = 0
public val pageCount: Int? = null
// download/Offline.kt
/** Downloaded chapter pages in reading order as file URIs, stored sizes, no headers; null unless DONE and every file exists. */
public suspend fun Library.localPages(source: String, itemId: String): Pages?
// library/Reader.kt
public suspend fun Library.chapterPages(source: String, itemId: String, forDownload: Boolean = false): Pages
// download/Manager.kt
public class DownloadManager(..., internal val pages: suspend (PlayItem) -> Pages = { library.chapterPages(it.source, it.itemId, forDownload = true) })
public suspend fun download(item: PlayItem, audioOnly: Boolean = false) // accepts COMIC; audioOnly ignored for paged types
/** Queues every openable chapter of the section (walked to its end, unavailable skipped, existing rows untouched); returns how many were queued. */
public suspend fun downloadSection(source: String, ref: EntryRef): Int
```

## Behaviours (tests)

- Download: all pages written in order into one folder, row DONE, `sizeBytes` = sum, `pagesDone == pageCount == N`; every page request carries `Pages.headers`; `audioOnly` stored false for comics; failure on page k leaves the row queued with `pagesDone == k-1`; resume fetches only missing pages; a changed page count restarts from page 1; cancel removes the temp folder and the row; pause then resume refetches nothing finished.
- Unavailable: no `pages` capability or an empty list -> FAILED with `UNAVAILABLE_ERROR`, resume refuses.
- Delete/move: delete removes the folder and adds to the removed list; never deletes outside every location, a location root, or a folder without `pages.json`; move copies the folder, updates `path`, removes the old one; `start()` marks a DONE chapter with no folder MISSING.
- Archive/storage: comic `download` makes a MANUAL row, `archive` no-op, `archivePlan` null; a chapter counts in `keptBytes`, never in `evictionPlan`.
- Volume: `downloadSection` queues every openable chapter across all pages of the section, skips unavailable, leaves existing rows, returns the count.
- Offline: `localPages` gives file URIs in order with sizes and empty headers; null when not DONE or a file is missing; after a download `chapterPages` returns local pages without calling the source, and with `forDownload` asks the source; `localMedia` null for a chapter.
- Other: migration 31->32 keeps rows (0/null); backup round trip carries the fields and an older backup reads 0/null; a comic's menu offers one Download without audio-only; traits COMIC downloadable and not archivable.

## Steps

- [x] **Docs**: ADR 0079, addenda in 0004 and 0069, GLOSSARY (chapter download).
- [x] **Core, TDD** (`test-writer` then `implementer`): DB 32 and fields, traits, store directory delete/move with the guard, `localMedia` guard; chapter fetch in `Manager.process`; `localPages` and `chapterPages(forDownload)`; `downloadSection`; menu without audio-only for comics; backup fields.
- [x] **UI**: Downloads rows for chapters ("p. 3/20", "20 pages · 34 MB", progress by pages, work + chapter label, no Pin); "Download volume" on section headers and "Download all chapters" in the comic overflow; strings in every locale.
- [x] **Android**: the download notification averages per-row fractions instead of summing bytes.
- [x] **Verify** with verify-tyba: a seeded downloaded chapter shows in Downloads and opens offline in the reader.
- [x] STATE.md, gate (`sh scripts/check.sh`, `mstack check`).

## Acceptance

- `:core:jvmTest` green with the tests above; full gate green.
- A downloaded chapter reads with the network off (Flatpak, manual test list).
