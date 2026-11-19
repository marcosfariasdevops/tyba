---
id: 001.2
title: Backup mapping per table with explicit exclusions
wave: 001
depends_on: []
---

## Goal
`Backup.kt` gets one mapping per table (entity to wire form and back) and one explicit, commented list of the columns and tables a backup leaves out. A test reads the Room schema and fails when a column is neither mapped nor excluded; a round-trip test fills every mapped column of every backed-up table, exports, restores into an empty library and compares.

## Scope
In scope: restructure `core/src/commonMain/kotlin/library/Backup.kt` (export, restore), new mapping test, adapt `BackupTest.kt` where it needs to.

Invariants:
- The wire format is byte-compatible: the `@Serializable` classes (`Backup`, `BSub`, `BGroup`, `BKey`, `BRepo`, `BGrant`, `BHistory`, `BPartProgress`, `BDownload`, `BPlaylist`, `BPlaylistItem`) keep their names, field names, field order, defaults and `BACKUP_VERSION = 1`. An old backup restores as before; a new export decodes in the old code.
- Restore semantics unchanged (see the KDoc on `restoreBackup`): subscriptions, groups, grants, history, part progress, synced settings replaced; repos and downloads merged; a download without its file is MISSING; a backup without `playlists` keeps the local ones; `ensureBuiltins()` after.

Not in scope:
- The `device.` filter (lines with `startsWith("device.")`) and `autoBackupIfDue`'s raw settings calls: keep them exactly as they are (same expressions). 002.1 replaces them with the pref's device-only property in wave 2. Keep each `device.` check a single expression so 002.1 can swap it.
- No schema change, no new column.

## Files
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`
- `core/src/commonTest/kotlin/library/BackupMappingTest.kt` (new)

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. In `Backup.kt`, add the exclusion registry, internal:
   ```kotlin
   /** One backed-up table: [mapped] columns travel; [excluded] maps every other column to why it does not. Together they are every column of [table]. */
   internal class TableMapping(val table: String, val mapped: Set<String>, val excluded: Map<String, String>)

   internal val BACKED_UP: List<TableMapping> = listOf(...)
   /** Tables a backup leaves out entirely, with why. */
   internal val NOT_BACKED_UP: Map<String, String> = mapOf(...)
   ```
   Fill them from the current export (Room table names as in `core/schemas/.../10.json`):
   - `subscriptions`: mapped source, creatorId, name, url, avatar, addedAtMillis, alwaysArchiveSinceMillis, category; excluded `lastRefreshMillis`, `lastError` (refresh state; the next refresh rebuilds it).
   - `user_groups`: mapped name, position, types, sources, allChannels, autoCategory; excluded `id` (the restore inserts new ids).
   - `group_members`: mapped source, creatorId (travel inside `BGroup.members`); excluded `groupId` (re-linked to the restored group's id; members whose subscription is not in the backup are dropped).
   - `repos`: mapped url, publicKey; excluded `addedAtMillis` (set to the backup's `createdAtMillis` on restore). Rows: local repos (`isLocal`) are not exported.
   - `grants`: mapped extensionId, domain.
   - `settings`: mapped key, value. Rows: device-only keys stay on the device (both directions).
   - `history`: all 16 columns mapped.
   - `part_progress`: all 7 columns mapped.
   - `downloads`: mapped source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, kind, audioOnly, height, pinned, path, sizeBytes, detailJson, subtitlesJson, createdAtMillis, completedAtMillis; excluded `status` (derived on restore: DONE when the file exists, else MISSING), `downloadedBytes`, `totalBytes` (transfer progress), `attempts`, `retryAtMillis`, `error` (retry state of this device).
   - `playlists`: mapped name, builtin, createdAtMillis, remoteSource, remoteId, syncedAtMillis, remoteCreatorId, remoteCreatorName, remoteCreatorAvatar; excluded `id`.
   - `playlist_items`: mapped source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, position, addedAtMillis; excluded `playlistId` (re-linked to the restored playlist).
   - `NOT_BACKED_UP`: `feed_items` (cache; the next refresh refetches), `channel_cache` (cache), `item_categories` (cache; refetched by categorizing), `extensions` (code is reinstalled from the trusted repos), `extension_store` (an extension's private state on this device), `queue` (the play queue belongs to this device's session).
   Each reason is a short comment-like string; keep them one line.
3. One mapping per table as internal extension functions next to the wire classes, used by export and restore (no field list repeated elsewhere): `Subscription.toWire(): BSub` / `BSub.toEntity(): Subscription`; `Group.toWire(members: List<GroupMember>): BGroup` / `BGroup.toEntity(): Group` (members restored by the caller with the new id, filtered by `present` as today); `Repo.toWire()` / `BRepo.toEntity(addedAtMillis: Long)`; `Grant`; `HistoryEntry`; `PartProgress`; `DownloadEntry.toWire()` / `BDownload.toEntity(status: DownloadStatus)`; `Playlist.toWire(entries)` / `BPlaylist.toEntity()`; `PlaylistEntry.toWire()` / `BPlaylistItem.toEntity(playlistId: Long)`. Use named arguments in every constructor call so a reader sees each column. Rewrite `exportBackup` and `restoreBackup` over them; behaviour unchanged.
4. New `core/src/commonTest/kotlin/library/BackupMappingTest.kt`:
   - `everyColumnIsMappedOrExcluded`: read the newest schema, `File("schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase").listFiles()!!.maxBy { it.nameWithoutExtension.toInt() }` (the jvm test task runs in the `core/` directory), parse with `Json.parseToJsonElement`, take `database.entities[*].tableName` and `fields[*].columnName`. For each table: it is in exactly one of `BACKED_UP` (by `table`) or `NOT_BACKED_UP`; for a backed-up one `mapped + excluded.keys == columns` and `mapped intersect excluded.keys` is empty. Also: every name in `BACKED_UP` / `NOT_BACKED_UP` exists in the schema. Failure messages name the table and column.
   - `roundTripEveryColumn`: in a `testLibrary()`, insert one row per backed-up table with every mapped column set to a non-default, distinct value (nullable columns non-null, booleans true, enums not the first value, sets non-empty, a group with `sources` and `types` and two members, a synced playlist with all `remote*` set, a builtin playlist entry, a download whose `path` is a real temp file so it restores as DONE, a `device.` setting and a plain setting). Export, restore into a fresh `testLibrary()`, compare per table with the excluded columns normalised (ids and foreign ids compared by name/position, `lastRefreshMillis`/`lastError` nulled, repo `addedAtMillis` equal to the backup time, download `status` DONE and progress/retry columns at their defaults, the `device.` setting absent).
5. `BackupTest.kt`: keep its tests; drop only what `roundTripEveryColumn` now covers verbatim, if anything. It must stay green with no behaviour change.
6. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*BackupMappingTest*' --tests '*BackupTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
grep -q 'NOT_BACKED_UP' core/src/commonMain/kotlin/library/Backup.kt
grep -q 'BACKUP_VERSION: Int = 1' core/src/commonMain/kotlin/library/Backup.kt
```

## Risks
- The schema-reading test depends on the test working directory being `core/`; if a run shows otherwise, resolve the folder from `System.getProperty("user.dir")` and fail with a clear message rather than passing silently.
- Field order in the `@Serializable` classes is the wire order; reordering is harmless for decoding but keep it to make diffs of exported files comparable.
- `group_members` has no `BGroup`-level row of its own: the test treats its mapping through the group; make the comparison by (group name, source, creatorId).
- 002.1 edits the two `device.` expressions and `autoBackupIfDue` next wave: do not inline them into helpers with other logic.
