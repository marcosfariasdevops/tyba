# 0088: Volumes when the source has none, and volumes of your own

Status: accepted, 2026-11-25. Amends [0080](0080-comic-volume-shelf.md). Issue #190. Amended by [0114](0114-every-work-is-a-shelf-grouped-by-presets.md): presets, a per-work size and forced blocks.

## Context

ADR 0080 shows a comic's sections as a shelf of volumes, and a source that puts every chapter in one section shows no shelf: a long manga is a plain list again. Many sources do that, some fill each chapter's volume number (`EntryRef.section`) and some do not. Readers also arrange series their own way (by arc, by the printed volumes when the source has none, or to fix a source that splits them wrongly).

## Decision

- **The shelf is built from volumes, not only from sections.** `volumesOf(sections, chapters, custom, blockSize)` in core decides them, in this order:
  1. **Own volumes**, when the series has any: they replace the source's. A chapter goes to the volume it was moved to by hand, else to the first whose chapter range holds its number, else to *Other chapters* at the end.
  2. **The source's sections**, when it sends more than one (ADR 0080 as before, fetched per volume).
  3. **The chapters' volume numbers**, when the source sends one section and any chapter carries `EntryRef.section`; chapters without one go to *Other chapters*.
  4. **Blocks of N chapters** (1–10, 11–20…), in chapter-number order; N is the reader setting *Chapters per group*, 10 by default.
- Cases 1, 3 and 4 need every chapter, so the page walks the whole chapter list (every section, every page) before it draws the shelf; the chapters already loaded show meanwhile.
- **Own volumes are made two ways:** *New volume* on the shelf (name and a chapter range, both optional), and *Move to volume* on chapters selected in the list (a long press or right click starts selection). A volume's menu renames it, changes its range, sets its cover (an image, stored like a custom cover, ADR 0081) or deletes it. *Restore source volumes* deletes them all.
- Every kind of volume downloads (its chapters through the chapter download queue), counts what is read from history and opens on the volume holding the chapter to continue.
- **Own volumes are library data:** a `custom_volumes` table (database 36) that backups carry in the Titles section and merge by id. Their covers stay on the device like other custom covers.

## Consequences

- A series with a source of one section costs a walk of its whole chapter list when opened, the price of a shelf; it is cached like any section page.
- A chapter the source renumbers can move between range volumes; one moved by hand stays where it was put.
- Own volumes are per source: the same work on another source starts without them.
