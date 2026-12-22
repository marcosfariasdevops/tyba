# 0019: Every work with entries is a shelf, grouped by presets or per work

Status: accepted

## Context
Sources differ: some send one section holding a thousand entries, some send volumes or seasons, some send nothing to group by. A page that is a plain list for one source and a shelf of covers for another looks arbitrary, and a long manga or anime as one flat list takes dozens of screens. Free block sizes made users guess a number, while anime seasons run 12, 13, 24 or 26 episodes.

## Decision
- Every comic and video series with entries is grouped (volumes, seasons, arcs or parts), whatever the source sends. The page is entries first: the chosen group's entries in one column, under a shelf of the groups when there is more than one. Seasons without pictures to tell them apart are named chips, not covers. Music, podcast and audiobook series keep their sections as tabs, in one row with About.
- Groups come from the user's own volumes, else forced preset blocks, else the source's sections, else the numbers the entries carry, else blocks of N entries.
- N is a synced setting with presets that match how works are published; a work can override it, force the blocks and keep its own volumes.
- Entries are grouped per number, so translations of one chapter form one row.
- The page walks the whole entry list before drawing the shelf only when the groups come from it (own volumes, forced blocks, a source with one section or none), and caches the result. The source's own sections load on their own. Details are in [docs/library.md](../library.md).

## Alternatives
- **Tabs per section:** name a section but show neither art nor progress, and cannot split one huge section.
- **Covers for every season:** without season art the row repeats one poster.
- **A shelf only when the source sends more than one section:** the page then differs by source.
- **Free block sizes only:** users must guess; presets match how works are published.
- **A second model for comics:** a second follow, refresh, history and Continue path for the same shape.
- **A shelf for a single group too:** one cover that repeats the header's, above a list it cannot narrow.
- **The shelf beside the entries in panes of their own:** two nested panes in the page's main pane, with a second layout on narrow windows.

## Consequences
- A work of one section always walks its whole entry list when opened; the price of a shelf.
- Own volumes and per-work grouping are per source: the same work on another source starts without them.
- Hand-placed translations can still split a row across volumes.
