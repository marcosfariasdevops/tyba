# 0019: Every work with entries is a shelf, grouped by presets or per work

Status: accepted

## Context
Sources differ: some send one section holding a thousand entries, some send volumes or seasons, some send nothing to group by. A page that is a plain list for one source and a shelf of covers for another looks arbitrary, and a long manga as one flat list takes dozens of screens. Users had to guess block sizes, while anime seasons run 12, 13, 24 or 26 episodes.

## Decision
- Every comic and video series with entries is grouped (volumes, seasons, arcs or parts), whatever the source sends. The page is entries first: the chosen group's entries under a shelf of covers, one layout for every work, also with a single group. Audio series keep section tabs.
- Groups come from the user's own volumes, else forced preset blocks, else the source's sections, else the numbers the entries carry, else blocks of N entries. A block is called "Season 1" or "Volume 1"; the heading gives its entries.
- N is a synced setting with presets that match how works are published. A work can take one size instead, also over the source's groups, or the user's own volumes. The shelf offers a new volume only where the source sets no groups.
- Entries are grouped per number, so translations of one chapter form one row.
- The page walks the whole entry list before drawing the shelf only when the groups come from it (own volumes, forced blocks, a source with one section or none), and caches the result. The source's own sections load on their own. Details are in [docs/library.md](../library.md).

## Alternatives
- **Tabs per section:** name a section but show neither art nor progress, and cannot split one huge section.
- **Named chips for seasons without art:** no repeated poster, but a second layout that depends on the source.
- **No shelf for a single group:** its cover repeats the header's, but the page changes shape with a second group and a new volume has no place.
- **A second model for comics:** a second follow, refresh, history and Continue path for the same shape.
- **The shelf beside the entries in panes of their own:** two nested panes, with a second layout on narrow windows.

## Consequences
- A work of one section always walks its whole entry list when opened.
- Seasons without art repeat the poster; names and progress tell them apart.
- Own volumes and per-work grouping belong to the work, so all its sources share them ([ADR 0030](0030-a-work-holds-several-sources.md)).
- Hand-placed translations can still split a row across volumes.
