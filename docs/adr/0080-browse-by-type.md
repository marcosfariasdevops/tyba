# 0080: Browse by type, sources and pinned shelves

Status: accepted, 2026-11-25; the type's home end and Manage shelves amended by [0088](0088-manage-shelves-by-type-and-source.md). Replaces Browse's Explore pane of [0048](0048-browse-search-and-player-supporting-pane.md) and the browse bar of plan 003.1 (`docs/features/browse-search-playlists`). Issue #167. Prototype: tag `prototype/browse-shelves`.

## Context
Browse's Explore merged the first section of every source, newest first. With video, live, music, podcast and comic sources installed, a trending video sat beside a manga chapter and a Kick stream. The list was long and aimless, and the rest of each source's sections hid in a "Sections" popup. Search always asked every source. The page was opened now and then, not used.

## Decision
- **Type first.** A bar of content types (Videos, Live, Music, Podcasts, Comics), showing only the types the installed sources offer. The last type picked is remembered per device (`device.browse.type`). Types never mix on one screen.
- **A type's home.** A strip of the type's sources (icon, name, section count), then a shelf for each pinned section of that type: title, source link, "See all". The page ends with "N more sections you can pin" and Manage shelves.
- **Pinned shelves.** One ordered list of (source, section) pairs (`browse.shelves`), synced and backed up. Until it is first edited, it holds each source's first section. Manage shelves lists every section by type, to pin, unpin and reorder. It is a dialog from medium width and a bottom sheet on compact.
- **A source's page.** Opened from its tile or from a shelf's source link. Its pinned sections open as shelves with a pin action. The rest are chips, overflowing into "+N", that open the section's page. The pins are the same list as the type's home, so a pin made here shows there too.
- **A section's page.** The section's paged grid, with a pin action.
- **Search follows the place.** On a type's home it asks only that type's sources ("Search comics"). On a source's page it asks only that source. Results are a list grouped by source, with the first rows of each and "See all N" for that source's full results. "Search everywhere" drops the type.
- **API 1.31.0.** `FeedSection.type`, `Manifest.types` and `SourceSpec.types` say what a section and a source offer. For older extensions, a section's type is the source's only type, or else the most common type of its first page's items. That is the same cached page its shelf shows ([0062](0062-cache-spares-the-sources.md)). A source's types then come from its sections. A search-only source that declares no type is searched under every type.
- **Distractions.** "Hide Explore feeds" ([0022](0022-distractions.md)) hides every shelf, section and section chip. The type bar, the tiles and search stay.

## Alternatives
- **One grid per type with section chips** (prototype B). It is still one long merged list, and the sources stay hidden behind chips.
- **Pinned shelves with no type split** (prototype C of round 1). A comic shelf sits under a live one again, and search cannot know what to ask.
- **Source chips under the type bar** (round 2 A). Picking a source replaces the type's home, and the shelves leave with it. A page per source keeps Back meaningful.
- **Inferring types only, with no API change.** A search-only source has no items to infer from until it is asked, so search by type would guess.

## Consequences
- Opening a type loads the first page of each pinned shelf, where it used to load one feed. Sections with no declared type also load their first page, to learn the type. Pages come from the cache when they are fresh.
- Older extensions work. Their sections get a type once their first page loads.
- `ExploreSession`, the Explore pane and its Sections popup are gone.
- Extensions declare their types in `tyba-extensions`, in a separate change.
