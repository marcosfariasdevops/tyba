# 0061: Long lists in Settings are pages of their own

Status: accepted, 2026-11-23; the place of the per-source history page (now Library & feed) is superseded by [0134](0134-settings-grouped-by-intent.md). Applies [0055](0055-extensions-sub-pages.md) to Downloads and Playback. Issue #132.

## Context
Two Settings sections grew with use. Downloads › Archive listed the items removed from the archive under its settings (five, then "Show all"), and that list grows with every item the user removes. Playback › History wrote three rows (record, keep for, clear) for every installed source, so the page grew with the number of extensions.

## Decision
- Each is **one tile** on its section, with a chevron and a summary, that opens **a page in place** with a back arrow (`SubPage`, `NavRow`, now shared in `SettingsPages.kt`), as the pages under Extensions do.
  - **Removed from archive** ("60 removed"): the page has the hint, Restore all (asks first), a filter by title, channel or source, and the items newest first, 50 at a time with "Show N more", each with Restore.
  - **Per source** ("All follow the defaults" or "2 of 9 changed"): the page lists the installed sources with what each records and keeps ("Recording · Default"), filtered by name once there are more than eight; a source opens its page with Record history, Keep for and Clear.
- A settings search hit on a per-source row opens the Per source page.

## Alternatives
- **A dialog for each list.** Material keeps dialogs for short decisions; a list to search and act on is a page.
- **A `LazyColumn` on the page.** The settings page scrolls itself, so a lazy list inside has no height; paging the list keeps the laid-out rows bounded instead.

## Consequences
- Both sections stay the same height whatever the archive or the extensions hold.
- Restoring or changing one source is a tap further away.
