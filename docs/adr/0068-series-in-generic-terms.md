# 0068: Series in generic terms

Status: accepted, 2026-11-23. Issue #144. Amends [0066](0066-series-and-seasons.md) and [0067](0067-series-continue-from-history.md). Adds API 1.25.0 to [0002](0002-extension-format.md).

## Context
ADR 0066 described a series in TV terms: a `Series` has `Season`s of episodes, and an item says it is one through `EpisodeRef`. Image sources (manga, webtoon, comics, #144) have the same shape, but a manga has volumes of chapters. Kept as they are, the names would make a chapter an "episode" in the API, the database and the UI, and the UI would write "S2 · E5" for a manga. No extension uses API 1.24.0 yet, so renaming now costs nothing outside this repo.

## Decision
- **Names.** `Series` stays: TV, podcasts, manga and comics all call themselves series. `Season` becomes `Section`, `Series.seasons` becomes `sections`, and `season(seriesId, seasonId, cursor)` becomes `section(seriesId, sectionId, cursor)`. `Section.episodeCount` becomes `entryCount`. `EpisodeRef` becomes `EntryRef` (`seriesId`, `seriesTitle`, `sectionId`, `section`, `number`), and `Item.episode` becomes `Item.entry`. In core and the UI, the series page's episodes are entries, `nextEpisode` is `nextEntry`, and "Continue" and the Episodes panel read entries.
- **The series names its terms.** `Series.sectionLabel` is one of `season`, `volume`, `arc` or `part`. `Series.entryLabel` is one of `episode`, `chapter`, `issue` or `track`. When a label is missing, the content type decides it: season and episode for video, live and podcasts, volume and chapter for comics, part and track for music. The UI builds every label from these terms, translated, so it shows "S2 · E5", "Vol. 2 · Ch. 5" or "Part 1 · Track 3". This covers history rows, the series page tabs, the Episodes panel (titled by the entry label: Episodes or Chapters) and notifications. An unknown label reads as the default.
- **1.24.0 bundles keep working.** The host reads the old JSON keys too (`seasons`, `seasonId`, `season`, `episode`, `episodeCount`, through `@JsonNames`), and `hasSeries` accepts a bundle that exports `season` instead of `section`. A bundle never has to move to the new names, but the SDK types and docs show only the new ones.
- **The database keeps its columns.** The `episode` columns from databases 27 and 28 keep their names. The entity fields are `entry`, mapped with `@ColumnInfo(name = "episode")`. The JSON in them is read with the same `@JsonNames`, so no migration is needed. Backup and sync write the new names and read both.

## Alternatives
- **Keep the names, add only the labels.** This is the smallest change, but the code, the API and the SDK would keep calling a chapter an episode for good.
- **Work, Volume, Unit.** These are more neutral for comics, but "volume" is wrong for TV and podcasts. "Work" also collides with `androidx.work` on Android.
- **A second model for comics.** It would mean a second follow, refresh, history and Continue path for the same shape.

## Consequences
- Extensions see an additive change: new names and two optional labels. `minApi` stays.
- Every user-visible "episode" string that stands for an entry of a series moves to a label-driven string in every locale.
- Video series behave exactly as before. The rename is its own branch, with no behaviour change, before any comic work.
