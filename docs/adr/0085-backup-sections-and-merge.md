# 0085: Backup sections, and restore merges by default

Status: accepted, 2026-11-25. Issue #170. Amends [0083](0083-backup-carries-channel-metadata.md) (the restore of a subscription) and [0084](0084-tracked-work-tags.md) (tags go with Titles).

## Context
A backup held everything synced, and restore replaced it. So a backup could not move only the playlists to another device, and restoring an old file wiped what was done since. The play queue and the Updates read marks were not backed up at all.

## Decision
- **Format 4.** A backup has a list of the sections it holds. A file of format 1 to 3 holds Titles, History and progress, Extensions and App settings, plus Playlists and bookmarks when it has playlists.
- **Sections.** Export ticks every section by default. Restore offers the sections the file holds, all ticked.

  | Section | Tables and settings |
  |---|---|
  | Titles | subscriptions, groups (members, bans, exclusions, media links), media links, external ids, tracked works with their tags |
  | History and progress | history, part progress, watch sessions, Updates (with their read marks), downloads (rows only; one without its file is MISSING) |
  | Playlists and bookmarks | playlists, folders, smart exclusions, bookmarks, the queue |
  | Extensions | repos, installed extensions (id, repo, version and approved domains, never code), domain grants, the extension store |
  | App settings | synced settings |
  | Personalization | device settings for theme, palette, layout, language, list density, gestures, player panel and the Library start section |
  | Network | the proxy (its user and password are secrets, #171), stream relay picks |

- **Never backed up**: the sync group, peers and identity (pairing rebuilds them), the feed and channel caches, item categories and feed matches (the next refresh rebuilds them), app lock, download folders, the auto-backup folder, search history and per-device counters.
- **A section the user unticks, or the file does not hold, is never touched.** A table that an older file does not have (watch sessions, bookmarks, the queue, Updates) is left as it is too.
- **Restore mode: merge (default) or replace.** Replace keeps the behaviour from before this ADR, section by section: the section's local rows go and the backup's come in. Merge joins the two:
  - Rows with an update time keep the newer one: history (`lastWatchedAtMillis`), part progress and tracked works (`updatedAtMillis`).
  - Subscriptions: a channel on both keeps the local row, with the backup's values for the fields the local row lacks.
  - Groups match by their auto category, else by name ignoring case; playlists by built-in, then by source playlist, then by name; folders and media links by name. A match keeps the local fields and gets the union of members, bans, left-out groups, items, folders and exclusions. Items the backup adds go after the local ones.
  - Watch sessions, bookmarks (same item and position), external ids, Updates and the extension store: the union, local values kept on a match. An Updates row read on either side stays read.
  - The queue: the backup's items the queue lacks go at its end; the local current item stays current.
  - Settings, personalization and network: the backup's values win for the keys it holds; other keys stay.
  - Downloads were already merged and still are.
- **Extensions are installed again, never copied.** After the restore, every extension in the backup that is not installed is fetched from its repo, if the user trusted that repo in the restore preview. Its signature is checked as for any install, and the domains the backup says were approved count as approved. One that needs more domains, or fails, is reported. Store values wait for their extension to be installed. A restore never removes repos or extensions.

## Alternatives
- **Merge by newest time everywhere.** Groups, playlists, folders, media links and bookmarks have no update time; a name is what the user sees as "the same".
- **Backup wins on a name match.** Simpler, but a restore would undo edits made on this device to a matched group or playlist.
- **Copy the extension code into the backup.** The code's trust comes from the repo's signature (ADR 0003); a backup is untrusted input.
- **Leave extensions to the user.** Restoring a library whose sources are missing shows an empty feed until each one is installed by hand.

## Consequences
- Restoring the same file twice with merge changes nothing the second time.
- Two groups or playlists with the same name in a backup both match the same local one.
- A replace of Extensions still only adds repos; it replaces all grants, and the store of the extensions the backup lists.
