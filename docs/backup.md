# Backup and restore

What a backup file holds, how restore merges it, and how a Mihon backup is imported.

## Format
- A backup lists the sections it holds and carries each table under its name. Only the current format version is read; any other is rejected with "Unsupported backup version". A table the reader does not know is ignored, and a known table that does not decode rejects the whole file before anything is written.
- Export ticks every section by default; restore offers the sections the file holds, all ticked.

| Section | Holds |
|---|---|
| Titles | subscriptions, groups (members, bans, exclusions, media links), media links, external ids, tracked works with their tags, pending progress and tracker records |
| History and progress | history, part progress, watch sessions, Updates with their read marks, downloads (rows only; one without its file is MISSING) |
| Playlists and bookmarks | playlists, folders, smart exclusions, bookmarks, book highlights and their notes, the queue |
| Extensions | repos, installed extensions (id, repo, version, approved domains; never code), domain grants |
| App settings | synced settings |
| Personalization | theme, palette, layout, language, list density, gestures, player panel, Library start section |
| Network | the proxy address, stream relay picks |
| Secrets | the proxy login, the app lock, the extension store (encrypted backups only) |

- Never backed up: the sync group, peers and identity, the feed and channel caches, item categories and feed matches, download folders, the auto-backup folder, search history and per-device counters.
- A subscription carries `uploadGapMillis`, `description` and `tags`. Restore keeps the local value of a field the backup lacks; the last refresh and its error never travel.
- A tracked work's personal tags are a column on the work. They travel with it in the Titles section and in sync.

## In code
- `BackupTable` owns one table's name in the file, section, wire shape, export and restore. `BackupTables.all` lists them in restore order, parents first, and `backupSectionOf` routes every settings key to a section.
- Adding a table is one entry plus its `Tables.kt` row; `BackupTablesTest.everyTableHasACase` asks for its round trip in merge and replace.

## Restore
- A section the user unticks, or the file does not hold, is never touched.
- Mode is merge (default) or replace. Replace swaps a section's local rows for the backup's. Merge joins them:
  - rows with an update time keep the newer one (history, part progress, tracked works, tracker records, own volumes);
  - subscriptions, external ids, pending progress, watch sessions, bookmarks, book highlights (matched by highlight ID), Updates (read on either side stays read) and downloads take the union, with the local row kept on a match;
  - groups, playlists, folders, media links and repos match by name, category or built-in and get the union of their children;
  - the queue gets the backup's missing items at its end and the local current item stays current;
  - settings, personalization, network and secrets: the backup's values win for the keys it holds.
- Restoring the same file twice with merge changes nothing the second time.
- Extensions are installed again, never copied. After the restore, each extension in the backup that is not installed is fetched from its repo if the user trusted that repo in the restore preview. The signature is checked as for any install, and the domains the backup says were approved count as approved. One that needs more domains, or fails, is reported. A restore never removes repos or extensions.
- A restore on one synced device replaces the restored data on every device of the group.

## Encryption and Secrets
- A backup may have a password (at least 8 characters, typed twice, never stored). The file is then `TYBA-ENC` with a header and AES-256-GCM over the gzip payload; the header is the associated data. The key comes from Argon2id (3 passes, 64 MiB, 4 lanes), and the cost is stored in the file. Restore refuses a header asking for more than 10 passes, 256 MiB or 16 lanes.
- The Secrets section is unticked by default and enabled only with a password. A file that is not encrypted never restores Secrets.
- Restoring Secrets never turns the lock off or drops a login. The proxy login is written only when this device's proxy is the address it was made for. A restored lock starts with no failed tries.
- Auto-backups never carry Secrets and are never encrypted.
- A forgotten password loses the file.

## Importing a Mihon backup
- The app reads a Mihon `.tachibk` file (gzip protobuf) with its own reader; unknown fields are skipped and a file over 64 MiB unpacked (less where memory is small: an eighth of the heap) is refused.
- A mapping step comes before anything is written:
  - each Mihon category goes to a personal tag, a tracking status or nowhere. A work's status is its first mapped category, else its tracker record's status, else In progress when it has read chapters, else Planned;
  - sources map by address. With the user's consent at each import ("Fetch source lists"), each Mihon repo's index maps source ids to base URLs. The index is data only. A source's host goes to the installed extension whose manifest domains hold it, then by name, then the user picks or skips. Works of a skipped source are listed as not imported;
  - a work's series id comes from the extension's `resolveUrl` on the work's link; a work the extension does not claim is not imported;
  - "Follow new chapters" (on by default) subscribes every imported work without loading it;
  - the backup's extension repos are offered unticked and added through the normal repo check, only if they are Tyba repos.
- Import merges: a work already tracked keeps its row, gains the mapped tags, and takes a score and dates only where it has none.
- No chapter list loads at import. Read chapters, and unread ones with a page, go to `pending_progress` keyed by work and chapter link, and are matched to history whenever the work's chapters load (by link, or by number when exactly one entry has it). Library shows Mihon's read count from the start, and applying pending rows never moves a work's status.
- Tracker links become `external_ids` rows (`mal`, `anilist`, `mangaupdates`) and the record is kept in `tracker_records`. Nothing is sent to a tracker. Mihon's reading history dates are not imported.
- An extension without `resolveUrl` cannot take imported works.

## Decisions
- [Backup](adr/0008-backup.md) explains the file design, merge default and encryption.
