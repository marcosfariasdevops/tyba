# 0090: A backup table owns its backup behaviour

Status: accepted, 2026-11-25. Issue #196. Amends [0085](0085-backup-sections-and-merge.md) (format 5; older files are not read) and [0088](0088-volumes-without-source-support-and-own-volumes.md) (own volumes merge by the newer update).

## Context
What a backup does with one table was spread over four places: a nullable field on the `Backup` class, the section filter, the export, and a restore block per table. The settings keys had three more: the section functions, the export helper and the restore loop, with the lock and proxy-login keys checked on the side. Adding a table meant touching all of them, and a table could be forgotten in one without a test noticing.

## Decision
- **One Backup table per carried table.** `BackupTable` owns its name in the file, its section, its wire shape, the Room tables it holds, its export and its restore (in the restore transaction, and after it for the reinstalls and the extension store). `BackupTables.all` lists them in restore order: a table that refers to another comes after it (groups after subscriptions and media links, playlists after folders).
- **The file is `version`, `createdAtMillis`, `sections` and `tables`**, with each table under its name. Export writes only the tables of the picked sections. A table is present when its name is a key of `tables`.
- **A table absent from the file keeps the local rows. A present table is merged or replaced by its own rule.** The merge rules, as in ADR 0085:
  - newer: the row with the newer update time wins, by key (history, part progress, tracked works, tracker records, and now own volumes);
  - union: the union by key, a key on both keeps the local row (external ids, pending progress, watch sessions, Updates with a read mark on either side kept, downloads);
  - match: rows matched by name, category or built-in get the union of their children (subscriptions, media links, groups, folders, playlists, repos);
  - append: the backup's rows go after the local ones (the queue);
  - the backup's values win for the keys it holds (settings, personalization, network, secrets).
- **A table the reader does not know is ignored** (a newer app's). A known table that does not decode rejects the whole file before anything is written.
- **One function routes every setting key to a section**: `backupSectionOf` says Secrets for the proxy login and the app lock (ADR 0086), App settings for a synced key, Personalization or Network for the listed device keys, and none for the rest. Export, restore and the test fixtures ask it. A restore writes only the keys of the table's own section.
- **Format 5.** A file of format 1 to 4 is rejected with `Unsupported backup version N`. The app is alpha.
- **Own volumes merge by id with the newer `updatedAtMillis` winning** (before: the backup's row always won). Replace still swaps them.

## Alternatives
- Keep one field per table on the file. Four places change per table, and the forgotten one shows up as lost data.
- A generic table copy driven by the Room schema. Merge rules differ per table, and some tables travel inside others (members inside groups, items inside playlists).

## Consequences
- Adding a table is one module in `BackupTables.all` plus its `Tables.kt` row. `BackupTablesTest.everyTableHasACase` asks for its round trip in merge and replace, with the table absent and with its section not picked.
- Backups made before this version must be remade.
