# 0019: Every work with entries is a shelf, grouped by presets or per work

Status: accepted

## Context

A series page lists chapters or episodes. Sources differ: some send one section holding a thousand entries, some send volumes or seasons, some send chapters that carry a volume number, some send nothing to group by. A page that is a plain list for one source and a shelf of covers for another looks arbitrary, and a long manga or anime as one flat list takes dozens of screens. Free block sizes made users guess a number, while anime seasons run 12, 13, 24 or 26 episodes. Translations of one chapter from several groups appear as separate rows.

## Decision

- Every comic and every video series with entries is drawn as a shelf of groups (volumes, seasons, arcs or parts), also with a single group and while the source walk still runs. Only the chosen group's entries are listed. A work with no entries keeps the empty state. Music and podcast series keep section tabs.
- The groups come from, in this order: the user's own volumes; else the preset blocks, when forced for the work; else the source's sections, when it sends more than one; else the volume or season numbers the entries carry; else blocks of N entries in number order.
- N is a synced setting: chapters per group 10, 15 or 20 (default 10); episodes per group 12, 13, 24 or 26 (default 12); both also accept a custom number from 5 to 100. A work can override N, force the preset blocks over the source's groups, and keep its own volumes (a `series_grouping` table and `custom_volumes`, per source, synced and carried in the Titles section of a backup).
- A group shows its cover (the section thumbnail, else the series poster), its name and how far it is read. The page opens on the group holding the entry to continue. From a medium pane the shelf is a grid beside the entries.
- Entries are grouped per number: translations of one chapter or episode form one row that shows every language's flag. A tap opens the first translation in the work's language order. Blocks and counts count entries, not items.
- Grouping by entry numbers, own volumes and blocks needs every entry, so the page walks the whole entry list before it draws the shelf, showing what is loaded meanwhile. The result is cached like any section page.

## Alternatives

- Tabs per section: name a section but show neither art nor progress, and cannot split one huge section.
- A shelf only when the source sends more than one section: the page then differs by source.
- Free block sizes only: users must guess; presets match how works are published.
- A second model for comics: a second follow, refresh, history and Continue path for the same shape.

## Consequences

- A work of one section always walks its whole entry list when opened; the price of a shelf.
- A chapter the source renumbers can move between range volumes; one moved by hand stays where it was put.
- Own volumes and per-work grouping are per source: the same work on another source starts without them.
- A translation placed by hand in an own volume, or with another volume number, can still split a row across volumes.
