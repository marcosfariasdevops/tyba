# 0087: Importing a Mihon backup: a mapping step, and progress kept until the chapters load

Status: accepted, 2026-11-25. Issue #173. Builds on [0070](0070-tracking-lists.md), [0072](0072-media-graph-service.md), [0084](0084-tracked-work-tags.md) and [0085](0085-backup-sections-and-merge.md); keeps [0003](0003-extension-trust.md) and [0013](0013-restore-asks-which-repos-to-trust.md).

## Context
People move to Tyba from Mihon with years of library: works in categories, read chapters, a page in an unfinished one, tracker links. A Mihon backup (`.tachibk`) is a gzip'd protobuf. It names a work's source only by a numeric id and a name, and a chapter by its link and number. Tyba keys a work by an installed extension and that extension's series id, and an entry by an item id that only the source's chapter list gives. Loading every work's chapter list at import would call each source hundreds of times at once.

## Decision
- **Own reader.** The app reads the fields it needs by the format's field numbers, with kotlinx-serialization-protobuf (the serialization stack it already uses). No Mihon code. Unknown fields are skipped; a file over 64 MiB unpacked is refused.
- **A mapping step before anything is written.**
  - Categories: each goes to a personal tag (new, named as the category by default, or an existing one; ADR 0084), a tracking status, or nowhere. A work's status is the first of its categories, in Mihon's order, that maps to a status; else its tracker record's status (MyAnimeList, AniList); else In progress when it has read chapters, Planned when not.
  - Sources, by address. The backup lists the user's Mihon extension repos, and each repo's `index.min.json` maps every source id to its base URL. Fetching them needs the user's consent on the mapping screen at each import ("Fetch source list", with the repos listed; not remembered). The index is data only: nothing in it is run or installed. A source's host, without `www.`, goes to the installed extension whose manifest domains hold it or a parent of it; then by name; then the user picks or skips. The screen says how each source was matched. Works of a skipped or unmatched source are listed as not imported.
  - A work's series id comes from its extension's `resolveUrl` on the work's link (the source's base URL, or else the extension's first domain, plus the backup's path), as a tapped link does (ADR 0016). A work the extension does not claim as a series is not imported.
  - One "Follow new chapters" switch, on by default, adds a series subscription for every imported work without loading it; the next refresh loads it.
  - The backup's extension repos are offered unticked (ADR 0013). A ticked one is added through the normal repo check, showing its key fingerprint, and only if it is a Tyba repo.
- **Merge, never replace.** A work already tracked keeps its row: the mapped tags are added, and a score and dates are taken only where it has none.
- **Read chapters and pages wait offline.** No chapter list loads during the import. Each read chapter, and each unread one with a page, goes to `pending_progress`, keyed by work and chapter link (path and query, no scheme or host), with its number. Whenever the work's chapter list loads anyway (its page, or the refresh of a followed work), pending rows are matched by link, then by number when exactly one entry of the loaded page has it. Matched rows become history (finished, or the page to resume on) and are deleted; the others wait for later loads. Removing the tracked work deletes them. A tracked work's progress counts finished history plus pending read rows, so Library shows Mihon's count from the start. Applying never moves a work's status: ADR 0070's automatic moves are for reading done here.
- **Trackers, stored for later.** Each tracker link becomes an `external_ids` row on the tracked work (`mal`, `anilist`, `mangaupdates`; origin USER, confirmed; ADR 0072). The tracker's record (service, remote id, status, score, chapters read, dates) is kept as it is in `tracker_records` for tracker sync (#182). No login, no request to a tracker, nothing pushed. A new work takes its score and dates from the record. Mihon's reading history (dates) is not imported.
- **Backup and sync.** Both tables go with the tracked works: in the Titles section of a backup (merge: pending rows join, local kept on the same chapter; tracker records keep the newer), and in device sync with *History and progress*.

## Alternatives
- **Load every chapter list at import.** Exact item ids at once, but hundreds of calls to each source within a minute, and an import that fails half way when one source is down.
- **Match sources by name only.** Names differ between apps and languages; the base URL is what both apps agree on.
- **Fetch the repo indexes without asking.** It tells each repo host that this device imports a library; the user decides.
- **Trust the backup's repos.** They are another app's, and a backup is untrusted input (ADR 0013).

## Consequences
- Database 35 adds `pending_progress` and `tracker_records`; peers sync only at the same version.
- An extension without `resolveUrl` cannot take imported works.
- Progress waits until a work is opened or refreshed. A work never opened and not followed keeps its pending rows, and its count, until it is.
- A chapter whose link changed on the source and that has no number stays pending.
