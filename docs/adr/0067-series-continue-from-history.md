# 0067: Series Continue from history, episodes on every row

Status: accepted, 2026-11-23. Issue #142. Amends [0066](0066-series-and-seasons.md); amended by [0068](0068-series-in-generic-terms.md) (generic names).

## Context
ADR 0066 left three gaps. Continue picked the first unfinished episode among the pages the series page had loaded, so a season of several pages hid it. The player's Episodes panel stopped at the page holding the playing episode. Queue, Updates, playlist and download rows had no episode, so they named the channel instead of "Series · S2 E5". A followed series kept the name and poster it had when followed.

## Decision
- **Continue comes from history.** The series page asks for the last watched episode of the series (history rows carry the `EpisodeRef`, matched on its `seriesId`). Unfinished: Continue resumes it. Finished: Continue plays the one after it, found like the player's next episode (across pages and seasons). Nothing watched, the very end, or a failing source: Play starts the first episode of the first season. This replaces 0066's "first unfinished episode": a skipped episode no longer pulls Continue back.
- **The Episodes panel pages.** Reaching the end of the list loads the season's next page.
- **Every list row keeps the episode.** Database 28 adds an `episode` column to queue, updates, playlist and download rows, filled from the item wherever a row is made, carried by backup (playlists, downloads) and sync. The migration fills existing rows from the feed or history row of the same item.
- **A refresh keeps the series' details.** The refresh already reads `series(id)`; it now writes the title, poster, link, description and genres to the subscription and the series to the cache. No extra call.

## Alternatives
- **A `seriesId` column on history.** Indexable, but needs a backfill and one more column to sync; `json_extract` on the episode column is enough for one row per series page.
- **Look the episode up in feed or history when drawing a row.** No schema change, but an item queued from Browse is in neither.

## Consequences
- Database 28; peers sync only at the same version (0028).
- Continue's label can name an episode the page has not loaded.
- History rows keep the series title they were written with; a renamed series shows its new name on new rows only.
