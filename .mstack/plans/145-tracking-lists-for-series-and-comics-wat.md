# Tracking lists for series and comics: watching, plan to, completed

Issue: #145 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/145)
Branch: `feat/145-tracking`. Prototype: `proto/145-tracking-lists` (Library D, series page C).

## Goal
Series (and comics, #144) live in lists with a status, score, progress, rewatch count and start/finish dates, kept up to date by what the user watches, with statistics, backed up and synced, and shaped so MyAnimeList, AniList and Trakt can be synced later and fed retroactively.

## Approach
[ADR 0070](../../docs/adr/0070-tracking-lists.md): one `tracked` row per series keyed like its subscription; automatic transitions on finished episodes; Library's list carries the statuses; one library button and dialog on the series page; stats from the rows.

## Steps
- [ ] **ADR 0070**, PRD Library bullet, GLOSSARY (tracked work, status, score).
- [ ] **Core: table.** `TrackedWork` (`tracked`, key source + seriesId), `TrackStatus`, `TrackedDao`; database 29 (auto migration); `Tables` entry (backup mapped, sync with HISTORY); backup `BTracked` and restore; `TableRegistryTest` and backup round trip green.
- [ ] **Core: API.** observe all, observe one, `track` (from a `Series`), `updateTracked`, `untrack`; `ScoreScale` pref and conversions; `TrackSeriesPref` (on).
- [ ] **Core: automatic rules.** After `recordProgress`, `recordPartProgress`, `markWatched`, `markUnwatched` for an item with an episode: recount progress, add or move to In progress, Completed at the end of a finished series (Again: rewatch count up). Pure transition function with unit tests.
- [ ] **Core: first run.** Seed from history and followed series once per device (pref flag). Test.
- [ ] **Core: stats.** `trackingStats(rows, period)`: counts per status, completed in period, mean score, distribution, by type. Tests.
- [ ] **UI: Library.** Tracking heading with the statuses and counts above the sections; status grid with type chips, sort, Statistics action; empty states; card menu to change status.
- [ ] **UI: series page.** Add to library / state button; library dialog (status, score in the chosen scale, dates with M3 date pickers, rewatch count, notes, Follow switch, Remove).
- [ ] **UI: statistics page and Settings** (score scale, track series you watch).
- [ ] **Strings** in every locale.
- [ ] **Verify** with a verify-tyba journey: add from the series page, watch an episode (progress), lists and counts in Library, change status, stats; desktop and phone. Flatpak for the user.

## Acceptance
- `./gradlew :core:jvmTest` green with tests for the transition rules, seeding, stats, backup and registry.
- The journey passes on desktop and phone; screenshots checked.
