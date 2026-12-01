# 0142: Download chapters ahead and delete them once read

Status: accepted, 2026-11-30. Issue #472. Supersedes the "comics are manual only" point of [0079](0079-comic-chapter-downloads.md) and the "never archived" of the comic chapters addendum of [0004](0004-downloads-archive.md); extends [0004](0004-downloads-archive.md) and [0036](0036-archive-rules.md).

## Context
[0079](0079-comic-chapter-downloads.md) made a chapter a manual download that is never evicted, picked by hand on the series page. Reading on the go wants the next few chapters on the device without picking them, and the chapters already read off it without deleting them one by one. Both need a trigger (which chapter is open), a walk (which chapters come next) and a rule for which downloads may go.

## Decision
- **Two settings, global, synced,** in Settings › Downloads › Comic chapters: **Download ahead** (off, 1, 2, 3, 5 or 10 chapters; off by default) and **Delete chapters once read** (off by default). They are storage and network choices, not reading ones, so they sit with the other download settings and are not per work ([0104](0104-reader-settings-per-work.md)); the series page's chapter pick (#150) stays the way to download a work by hand.
- **Trigger.** `DownloadManager` follows the history row this device wrote last (`HistoryDao.observeLatestOf` on the device id). Each time it names another comic chapter that is an entry of a work, both run once. The reader is not changed. A row sync brought from another device never starts anything, so reading on the phone does not fill the desktop. A source with history turned off records no row, so neither runs for it.
- **Which chapters are next.** The same walk as the reader's Next: `nextEntry`, or `nextUnreadEntry` when the work's "skip read chapters" is on, step by step from the open chapter (`chaptersAhead`), stopping at the end or when a source cycles back. When the reader's Next changes (for one release per entry, #476), the walk here changes with it.
- **Chapters ahead are archive rows** (`kind = ARCHIVE`). They wait for Wi-Fi under the archive's Wi-Fi rule, count toward the archive space and are evicted oldest-watched first like any archived item ([0004](0004-downloads-archive.md)); the space and Wi-Fi rows stay enabled while Download ahead is on, even with archiving off. They share the queue, its two parallel slots and the download location with every other row. The archive rules ([0036](0036-archive-rules.md)) match video, music and podcasts, so they never pick a chapter. Rows that exist (a manual download stays manual) and items on the removed list are skipped. Downloading an ahead chapter by hand makes it manual, as for any archived row.
- **Delete after read** deletes the work's chapter downloads that are done, not pinned and finished in history, whatever their kind, other than the open chapter and the chapters ahead. So a read chapter goes when the next one opens, not while its last page is on screen, and re-reading an old chapter does not delete one it is about to download again. A chapter deleted this way is not put on the removed list: it was read, not refused, and may be downloaded again. Pinning a chapter keeps it.
- **Order.** The walk runs before anything is deleted; a source error stops both, and the next chapter opened tries again.
- **Comics only.** Book entries stay manual and are never archived ([0124](0124-books-and-the-epub-reader.md)): a book entry is often the whole book, read over days, and the book reader's Next is not the comic reader's.

## Consequences
- Chapters ahead on a metered network wait for Wi-Fi by default; turning the archive's Wi-Fi rule off lets them download on mobile data.
- Delete after read removes manual chapter downloads too, which no archive rule does; the setting is off by default and pinning is the way to keep one.
- A chapter finished on another device is deleted here the next time this device opens a chapter of the same work.
- A chapter ahead that the archive space evicts goes on the removed list, as any eviction does, so it is not downloaded ahead again until it is restored or downloaded by hand.

## Alternatives
- **Per-work settings next to the reader's.** A switch per work in the reader sheet, which other changes are reworking, for a choice most users make once.
- **Manual rows for chapters ahead.** They would never be evicted and would ignore the Wi-Fi rule, so a long series could fill the disk on mobile data.
- **Delete when the chapter is finished.** The last page would lose its files while still open, and a page back would load from the network.
