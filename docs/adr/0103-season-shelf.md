# 0103: A video series' seasons are a shelf too

Status: accepted, 2026-11-26. Amends [0074](0074-series-page-layout.md) (episodes no longer follow the View button), [0080](0080-comic-volume-shelf.md) and [0088](0088-volumes-without-source-support-and-own-volumes.md) (they now apply to video series). Issue #258. Amended by [0114](0114-every-work-is-a-shelf-grouped-by-presets.md): one season is a shelf; episodes per group 12 by default, with presets.

## Context

ADR 0080 and 0088 gave a comic a shelf of volumes, only the chosen volume's chapters, and volumes of its own when the source has none. A video series (anime, TV) kept ADR 0066's layout: seasons as tabs, the episodes in the grid or list of the View button. Tabs name a season but do not show its art or how far it is watched, and a long-running anime that a source sends as one section of a thousand episodes is one endless grid with no way to split it.

## Decision

- **A video series' sections are a shelf**, the comic shelf of ADR 0080 and 0088 with the series' own terms (season and episode by default): the season's cover (`Section.thumbnail`, else the series poster), its name and how far it is watched; the page opens on the season holding the episode to continue; from a medium pane the shelf is a grid beside the episodes.
- **The same volumes logic**: own seasons, else the source's sections, else the episodes' season numbers (`EntryRef.section`), else blocks of *Episodes per group* episodes, a synced setting of its own (25 by default) beside the reader's *Chapters per group*. Own seasons share the `custom_volumes` table, backup and sync.
- **Episodes are list rows led by their 16:9 thumbnail** with the progress bar, then the episode number, title and date; a video series has no View button. A comic's chapters keep their number in front, as they have no art of their own.
- **Download season and the episode picker** queue episodes through the existing download queue, as Download volume and the chapter picker do.
- **Music and podcast series keep the tabs** of ADR 0066: their sections are discs and seasons of a feed rather than parts of a work that someone goes through in order.
- The shelf in core is renamed `SeriesShelf`, as it is no longer only a comic's.

## Consequences

- A video series with one section walks its whole episode list when opened, as a comic does; it is cached like any section page.
- `LayoutScreen.SERIES` (the View button of the series page) now only lays out music and podcast series.
- No extension API change: sections, `Section.thumbnail` and `EntryRef.section` already carry what is needed.
