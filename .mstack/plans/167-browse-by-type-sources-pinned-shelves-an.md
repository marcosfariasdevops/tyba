# #167 Browse by type: sources, pinned shelves and type-scoped search

## Goal
Browse stops merging every source's first section into one list. It opens on a content type (Videos, Live, Music, Podcasts, Comics: only those the installed sources offer). Each type shows its sources as tiles and the user's pinned sections as shelves. A source page opens its pinned sections as shelves and lists the rest as chips. Search goes only where the user is: the type's sources, or the open source. Results are grouped by source. Picked in the prototype (tag `prototype/browse-shelves`, round 2 variant C plus pinned sections inside a source).

## Approach
- **API 1.30.0** (extension-api, beta): `FeedSection.type: ContentType?`, `Manifest.types`, `SourceSpec.types` (null: the manifest's). Unknown or missing means "not declared".
- **Types without the API** (older extensions): a section's type is its declared one, else the source's only declared type, else the most common type of its first page's items. A source's types are its declared ones, else its sections' types. A search-only source with no declared types is searched under every type.
- **Pins**: one synced pref, an ordered list of (source key, section id). Unset: each source's first section. Pinning from a source page or a section page edits the same list, so a pin shows on the type's home and in the source.
- **Core**: a `BrowseCatalog` session replaces `ExploreSession`: loads each feedable source's sections (cached, ADR 0062), infers missing types from first pages (the same cached page a shelf shows), exposes the types, sources, sections and shelves, and a paged feed per section. Pure helpers for types, default pins, search scope and grouping results by source.
- **UI**: the Explore pane and the Sections popup go. BrowseScreen: type bar, source tiles, shelves, Manage shelves (dialog from medium width, sheet on compact, reorder by drag handle and accessibility actions). Routes under `browse/` for a source page and a section page, so Browse stays selected and Back works. Search hint and scope follow the place; results are a list grouped by source with "See all N" (that source's results); "Search everywhere" drops the type.
- **Distractions**: "Hide Explore feeds" hides the tiles' sections and the shelves; search stays.
- **Docs**: ADR 0080 (supersedes the Explore parts of 0048 and the browse-bar plan 003.1), navigation.md Browse, PRD line, STATE.md, extension API KDoc. Extensions are updated in `tyba-extensions` in a separate change.

## Steps
1. Core: API 1.30.0, `BrowseSource.types`, pins pref and pure helpers, with tests (ApiV30Test, BrowseTypesTest).
2. Core: `BrowseCatalog` session replacing `ExploreSession`, with tests.
3. UI: type bar, tiles, shelves, source and section pages, Manage shelves, scoped search and grouped results; strings in en, pt, zh; remove ExplorePane; UI tests; shots.
4. Docs: ADR 0080, navigation.md, PRD, STATE.md.
5. Gate (`sh scripts/check.sh`, `mstack check`), screenshots at phone and desktop, PR.
