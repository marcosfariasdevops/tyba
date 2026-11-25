# Downloads: choose chapters to download, cancel, group by series

Issue: #150 (http://localhost:3000/marcosfariasdev/tyba/issues/150)
Branch: `feat/150-downloads-by-series`
Prototype: tag `prototype/downloads`. Picks: Downloads screen variant B (covers + detail pane), chapter picker variant B (bottom sheet).

## Goal
A comic series with many chapter downloads no longer floods the Downloads screen, chapters can be cancelled one by one or per series, and a series page can queue "the next N unread", "all unread", "all read" or "all" chapters.

## Approach
- **Core, pure and tested first.**
  - `pickChapters(chapters, which, limit)`: chapters in reading order (section order, then entry order), each with read (history `finished`) and downloaded (a row exists) flags. `which` = UNREAD / READ / ALL, `limit` = 5 / 10 / 20 / null (all). Downloaded chapters are skipped; the first `limit` of the rest are returned.
  - `seriesDownloads(rows)`: groups comic rows by `entry.seriesId` (rows without an entry fall back to their own item), with title, cover (first row's thumbnail), chapter count, done count, bytes, active (queued/running/paused) and failed counts, overall fraction; ordered active first, then by newest.
  - `DownloadManager`: `seriesChapters(source, seriesId)` walks every section of the series into reading order (reusing `SectionWalk`, cycle guard as in `downloadSection`); `downloadChapters(source, items)` queues; `pauseAll/resumeAll/cancelAll/deleteAll(keys)` bulk ops; "delete read" = deleteAll of the done rows whose history is finished.
- **Downloads screen (B).** Filter chips All / Comics / Videos / In progress. Comics as a shelf of portrait covers with a count badge and a progress ring while active. Picking one opens the series detail: beside the shelf on expanded widths (list-detail, ADR 0046 scaffolds), full screen on compact. Detail: cover, title, summary, Pause/Resume all, Cancel N, overflow (Delete read, Delete all, Open series), "In progress" rows then "Downloaded · Ch. 1–14" rows. Chapter rows are compact (number, title, state, one trailing action: cancel / retry / delete). Videos keep today's sections and cards.
- **Series page picker (B).** A "Download…" button on comic series opens an M3 modal bottom sheet: Unread / Read / All segmented, 5 / 10 / 20 / All segmented, a summary ("10 chapters · Ch. 19–28", "already downloaded chapters are skipped"), Cancel / Download N. It replaces the volume download icon and the "Download all" overflow item.
- ADR 0079 gets a short amendment for picking chapters and the series grouping.

## Steps

- [ ] test: pickChapters, seriesDownloads, chapter ranges ("Ch. 1–14, 16"), bulk ops (red)
- [ ] feat(core): the above (green)
- [ ] feat(ui): Downloads grouped by series with a detail pane
- [ ] feat(ui): chapter picker sheet on the series page
- [ ] docs: ADR 0079 amendment, STATE, shots
