# 0114: Every work with entries is a shelf, grouped by presets or per work

Status: accepted, 2026-11-29. Amends [0080](0080-comic-volume-shelf.md), [0088](0088-volumes-without-source-support-and-own-volumes.md) and [0103](0103-season-shelf.md). Issue #387. Amended by [0119](0119-one-row-per-entry.md): one row per entry.

## Context
- A source of one section, or a work of one volume, showed a plain list (the consequence of ADR 0080, shelf only from `size > 1`), so the page looked different by source.
- Free block sizes from 5 to 100 made users guess a number; anime seasons run 12, 13, 24 or 26 episodes.

## Decision
- Every comic and video series with chapters or episodes shows the shelf, also with one volume or block and while the source walk still runs. A work with no chapters keeps the empty state, with no shelf.
- From a medium pane the list-detail panes show one volume as they show several.
- *Chapters per group* offers the presets 10, 15 and 20 (default 10); *Episodes per group* offers 12, 13, 24 and 26 (default 12, was 25). Both also take Custom, a number from 5 to 100. They stay synced settings; the episodes row is in Settings > Appearance > Layout.
- Per work, *Organize in...* on the series page overrides the size for that work only, can force the preset blocks over the source's volumes or seasons, and links to the own-volume actions. It is library data like own volumes: a `series_grouping` table, synced with History and carried in the backups' Titles section, per source like own volumes.
- The order of the volumes: own volumes, else forced blocks, else the source's sections, else the chapters' volume numbers, else blocks of the work's size or the global one.

## Consequences
- A work of one section always walks its list, as before, and is now always drawn as a shelf.
- A stored 25 episodes is kept and shows as Custom.
- One more synced table (database 42).
