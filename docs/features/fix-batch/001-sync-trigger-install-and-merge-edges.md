---
id: 001.1
title: "Sync: install triggers at open, reconcile the log, parent wins keep children, local retention, stale types re-pull"
wave: 001
depends_on: []
---

## Goal
Issue #361. Five sync edges, with the user's decisions from `docs/features/fix-batch/grill.md` (1 and 2):

1. Triggers are installed only by `SyncStore.start`, so after a migration that rebuilds a table (drops its triggers) or adds a column (keeps triggers whose row JSON lacks it), writes are not logged, or logged without the new column, until sync starts. Rows logged before a column existed keep the stale JSON for good. Fix: install the triggers when the database opens (if `sync_state` has its row), and reconcile the log with the table whenever a table's triggers had to be (re)created.
2. A parent that wins over a peer's tombstone comes back with no children, because the cascaded children's tombstones beat the older child rows. Fix: log a parent's tombstone before its cascaded children's, and when a local parent wins over a peer's tombstone, re-log its children so they win too.
3. Rows from before sync are all seeded at timestamp 1, so on the first pairing the winner is picked by device id. Fix: seed history-like rows at their own time column.
4. History retention deletes travel as sync deletes. Decision 1: retention is local to each device; its deletes are not logged (no tombstone) and never delete history on another device.
5. Tombstones expire after 90 days, also for a type that was off longer than that; turning it back on re-sends rows deleted meanwhile. Decision 2: such a type, turned back on, drops trust in its local copy and re-pulls it in full from a peer, so rows deleted meanwhile stay deleted. Record it in an ADR.

## Scope
In: `sync/` core (schema, store, install at open, selection), the retention prune, the table registry's seed time, the Room open callback, tests, one new ADR plus Status-line pointers in ADR 0028, 0031 and 0043.
Not in: `sync/Handoff.kt`, `sync/PeerRecords.kt`, `sync/Reach.kt` (wave-001 siblings #360 and #421 own them; this plan does not need them), `library/Startup.kt` (unchanged: installing at open makes its sync gate irrelevant for logging), the receiver side of a stale row (a row JSON missing a column; plan 002.1, #395), UI.

Verification of the issue text against the code (line numbers moved since the issue was written):
- Bullet 1 holds. `SyncStore.start` (SyncStore.kt:71-84) is the only caller of `install` (86-101); `SyncService.start` (SyncService.kt:296-300) is its only caller, gated by `Startup.kt:71` and `runDeviceSync`. Triggers are database objects and survive restarts, so the real gaps are: a migration that rebuilds a table (Room auto migration with a changed column: create `_new`, copy, drop, rename; the drop takes the triggers) and a migration that adds a column (`ALTER TABLE ADD COLUMN`; triggers stay with the old `rowJson`). And `seedSql` only logs rows that have no entry, so a row logged before a column existed keeps its stale JSON forever. Concrete case: database 37 added `thumbnails TEXT NOT NULL DEFAULT '[]'` to `feed_items`, `history`, `queue`, `playlist_items`, `bookmarks`, `updates` (and `downloads`, not synced); every entry of those tables logged before 37 has no `thumbnails` key, and a fresh peer's `upsertSql` writes `json_extract(row, '$.thumbnails')` = NULL into a NOT NULL column, which fails and is counted `rejected` (this is the main cause of #395, see plan 002.1).
- Bullet 2 holds and is worse than stated: SQLite runs `ON DELETE CASCADE` actions before the parent's AFTER DELETE trigger (verified: AFTER gives child, child, parent; BEFORE gives parent, child, child), so the children's tombstones get lower `seq` numbers than the parent's and can arrive in an earlier page, applied before the parent's tombstone is even seen. The trigger is `${tag}_d` at SyncSchema.kt:53 (the issue's :46 is the `changed` condition at :47).
- Bullet 3 holds: `seedSql` (SyncSchema.kt:57-60) stamps every seeded row `ts = 1`; `newer` (SyncStore.kt:50) then breaks the tie by device id.
- Bullet 4 holds: `Library.pruneHistory` is at HistoryRetention.kt:36-52 (the file has 59 lines; the issue's 75-91 is stale). It deletes through the DAO, so the triggers log tombstones. ADR 0043 chose this on purpose ("Sync. Pruning is an ordinary row delete…"; Alternatives: "A device-only retention…"), so decision 1 reverses an ADR point and needs a new ADR (AGENTS.md: a change that contradicts an ADR needs a new ADR).
- Bullet 5 holds: `SyncStore.prune` (SyncStore.kt:388-391; the issue's 322-324 is now `accepts`) drops tombstones older than `TOMBSTONE_MAX_AGE_MILLIS` (90 days); `SyncSelection.setSyncs(type, true)` (SyncSelection.kt:76-89) re-pulls in full and `renumber`s this device's entries of the type, so a row a peer deleted more than 90 days ago (its tombstone gone there) is sent back and re-created there.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncSchema.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncInstall.kt` (new)
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncTables.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncSelection.kt`
- `sharedLogic/src/commonMain/kotlin/library/Tables.kt`
- `sharedLogic/src/commonMain/kotlin/library/Database.kt`
- `sharedLogic/src/commonMain/kotlin/library/HistoryRetention.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncStoreTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncInstallTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/sync/SyncSelectionTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncServiceTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/MigrationTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `docs/adr/0113-sync-log-follows-the-tables.md` (new)
- `docs/adr/0028-device-sync.md` (Status line only)
- `docs/adr/0031-selective-sync.md` (Status line only)
- `docs/adr/0043-history-retention.md` (Status line only)
- `docs/adr/README.md` (regenerated)

Outside `sync/`: `library/Tables.kt`, `library/Database.kt`, `library/HistoryRetention.kt`, the two `library` tests and the ADRs. Not touched: `sync/Handoff.kt`, `sync/PeerRecords.kt`, `sync/Reach.kt`, `library/Startup.kt`, any UI. Also not touched, because the wave-001 sibling for #360 edits them: `sync/SyncSession.kt`, `sync/AdmittedPeers.kt` and their tests (`SyncSessionTest.kt`, `AdmittedPeersTest.kt`). The one `SyncSession` change decision 2 needs (a full pull also sends the receiver's own rows) is in plan 002.1; until then step 5 keeps this device's own distrusted rows instead of removing them, which is safe (they are not sent).

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #361`, except the last commit of this plan, which ends with `Closes #361`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). (This plan adds none.)
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (it takes the lock), with targeted tasks; never `./gradlew`, never the full `check`, never a whole module's tests.
- No mocks: tests use real Room databases (`testLibrary()`, `testDatabase()` from the `testing` module, or a file database built with `Room.databaseBuilder<TybaDatabase>(path).tyba()` as `MigrationTest` does).

### Where things are today (verified)
Package of everything below: `io.gitlab.marcosfariasdev.tyba.sharedlogic.sync` (library files: `...sharedlogic.library`).

`sync/SyncSchema.kt`:
- `internal class SyncedTable(val name: String, val keep: String? = null) { fun keepFor(alias: String): String }` (keep is SQL over alias `R`, `keepFor` returns `" AND (...)"` or `""`).
- `Columns(all, pk)`, `quoted`, `rowJson(alias, c)` = `json_object('col', alias."col", ...)`, `pkJson(alias, c)` = `json_array(alias."pk1", ...)`, `pkMatch(c, prefix = "R.")` matches the key bound to `?1`.
- `triggerPrefix(table) = "sync_${table}_"`; `private const val TRIGGER_FORMAT = 2`; `triggerTag(table, c)` = prefix + hash of columns, pk and format.
- `private const val ACTIVE = "(SELECT applying FROM sync_state WHERE id = 0) = 0"`; `private const val TICK = "UPDATE sync_state SET clock = MAX(clock + 1, CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)) WHERE id = 0;"`; `internal const val NEXT_SEQ` (bumps `sync_state.lastSeq`); `internal const val SEQ_BASE` (a SELECT of the highest seq given; NULL row-less when `sync_state` is empty).
- `logRow(table, alias, c, deleted)`: `INSERT INTO sync_log ... ON CONFLICT (tbl, pk) DO UPDATE ...` with `ts = sync_state.clock`, `device = sync_state.device`, `seq = sync_state.lastSeq`.
- `triggerSql(t, c)` returns four `CREATE TRIGGER IF NOT EXISTS`: `${tag}_i` AFTER INSERT (when ACTIVE and content changed and keep), `${tag}_m` AFTER UPDATE when the key changed (logs OLD as tombstone), `${tag}_u` AFTER UPDATE (content changed), `${tag}_d` **AFTER DELETE** `WHEN $started${t.keepFor("OLD")}` where `started = "(SELECT applying FROM sync_state WHERE id = 0) IS NOT NULL"` (deletes log even while a peer's rows are applied).
- `seedSql(t, c)`: `INSERT INTO sync_log (...) SELECT '${t.name}', pkJson(R), 1, (device), 0, ?1 + ROW_NUMBER() OVER (), rowJson(R) FROM t R WHERE NOT EXISTS (entry)${keep}`.
- `upsertSql(table, c)` (002.1 changes it; leave it alone here).

`sync/SyncStore.kt` (`public class SyncStore(private val db: TybaDatabase, private val clock: () -> Long = { System.currentTimeMillis() })`):
- `start(deviceId)` (71-84): in `db.useWriterConnection { tx -> tx.immediateTransaction { ... } }` creates or checks `sync_state`, then `for (t in Tables.synced) install(this, t)` and `mergeSameNamed(this)`.
- `private suspend fun install(c: PooledConnection, t: SyncedTable)` (86-101): reads `columns(c, t.name)`, finds trigger names `LIKE triggerPrefix(t.name) + "%"`, drops every one that is not `tag + "_" + one letter`, runs `triggerSql`, then `seedSql` bound with `seqBase(c)`, then `syncCounter(c)`.
- `seqBase`, `syncCounter` (`UPDATE sync_state SET lastSeq = MAX(lastSeq, (SELECT COALESCE(MAX(seq), 0) FROM sync_log)) WHERE id = 0`), `columns(c, table)` with a `ConcurrentHashMap` cache.
- `after(seq, peer, limit, tables)`, `count(seq, peer, tables)`: delegate to `SyncDao.after` / `afterIn` / `countAfter` (`sync/SyncTables.kt:148-155`), which skip entries whose `device` is the peer.
- `renumber(tables)` (157-170): `UPDATE sync_log SET seq = seq + base WHERE tbl IN (json_each(?2))`, then `syncCounter`.
- `apply(changes, last)` (179-274): sets `applying = 1`, orders changes by `Tables.applyRank` then `seq`, and per change: clock check, `normalizedPk`, `val local = dao.entry(ch.table, pk)`, then
  ```kotlin
  if (local != null && !newer(ch, local)) {
      skipped++
      continue
  }
  ```
  then `accepts`, key check, delete or upsert, then logs the change with the peer's ts/device and a new seq; after the loop `removeOrphans`, `applying = 0`, `clock = MAX(clock, newest)`, and `mergeSameNamed` on the last page.
- `removeOrphans` deletes orphan rows by rowid and then their `sync_log` entry (the pattern for "delete without leaving a tombstone").
- `prune(maxAgeMillis = TOMBSTONE_MAX_AGE_MILLIS)` drops tombstones older than 90 days; `public const val TOMBSTONE_MAX_AGE_MILLIS: Long = 90L * 24 * 60 * 60 * 1000`.
- `internal suspend fun logged(table, pk): SyncLogEntry?` (for tests).

`sync/SyncSelection.kt`: `RefetchPref` / `RefetchFromPref` (device prefs, map by peer id); `SyncSelection(library, store, members)`; `setSyncs(type, on)`:
```kotlin
if (on && !library.prefValue(type.onPref)) {
    val peers = members()
    lock.withLock { /* clear RefetchFromPref for the type's tables, add type to RefetchPref for every peer */ }
    if (store.enabled()) store.renumber(type.tables.toSet())
}
library.set(type.onPref, on)
```
`Exchange.caughtUp(peerTables)` (135-147) clears the re-pulled types the peer took in full (`done`).

`sync/SyncSession.kt` `push` (248-289; read only, not changed here): the first round sends full tables with `store.after(from, peerId, pageSize, setOf(table))`, so a full pull leaves out the entries the receiver wrote itself.

`sync/SyncTypes.kt`: `SyncType.tables`, `SyncType.onPref` (`device.sync.type.<name>`, default true).

`library/Tables.kt`: `SyncRole.Synced(val type: SyncType?, val keep: String? = null)` (line 20); `Tables.synced = all.mapNotNull { t -> (t.sync as? SyncRole.Synced)?.let { SyncedTable(t.name, it.keep) } }` (line 288). History-type tables and their time columns (from the database 41 schema): `history.lastWatchedAtMillis` NOT NULL, `part_progress.updatedAtMillis` NOT NULL, `tracker_records.updatedAtMillis` NOT NULL, `tracked.updatedAtMillis` NOT NULL, `watch_sessions.endedAtMillis` NOT NULL, `pending_progress.addedAtMillis` NOT NULL, `updates.readAtMillis` (nullable) / `updates.roundAtMillis` NOT NULL.

Synced foreign keys (database 41): `group_members`, `group_bans` -> `user_groups(id)` and `subscriptions(source, creatorId)`; `group_exclusions` -> `user_groups` twice; `feed_items` -> `subscriptions(source, creatorId)`; `extensions` -> `repos(url)`; `playlist_items`, `smart_exclusions` -> `playlists(id)`; `playlist_folder_members` -> `playlist_folders(id)` and `playlists(id)`; `media_link_members` -> `media_links(id)`; `group_media_links` -> `user_groups`, `media_links`. All `ON DELETE CASCADE`. No synced table is a child of a synced child (grandchildren are local: `extension_store`, `feed_matches`), so re-logging one level is enough.

`library/Database.kt:138`: `internal fun RoomDatabase.Builder<TybaDatabase>.tyba(queryDispatcher) = setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(queryDispatcher).addMigrations(MediaLinksMigration).build()` (used by both platforms' `OpenLibrary.kt` and `MigrationTest`; `testDatabase()` in `testing` does not use it). Room is 2.8.5: `RoomDatabase.Callback` has `open fun onOpen(connection: SQLiteConnection)`.

`library/HistoryRetention.kt:36-52`:
```kotlin
public suspend fun Library.pruneHistory(nowMillis: Long = clock()): Int {
    ...
    return db.useWriterConnection { tx ->
        tx.immediateTransaction {
            var removed = 0
            for ((source, cutoff) in cutoffs) {
                db.partProgress().deleteOfHistoryOlderThan(source, cutoff)
                removed += db.history().deleteOlderThan(source, cutoff)
            }
            removed
        }
    }
}
```
Its KDoc says "The deletes are ordinary row deletes, so sync carries them like a manual clear." `clearHistory` and manual removal must keep travelling.

Existing tests that change meaning:
- `SyncServiceTest.prunedHistoryRowsAreDeletedOnThePeerToo` (SyncServiceTest.kt:146-159) asserts the opposite of decision 1: rewrite it (step 1).
- `MigrationTest.v38To39KeepsSyncState` (MigrationTest.kt:358-373) seeds `sync_state` and seven `subscriptions` log entries whose rows do not exist, then asserts `lastSeq == 0` right after open and `8` after one write. With install at open the reconcile turns those seven into tombstones with new seqs (step 4): rewrite it.

Test helpers already in `SyncStoreTest.kt`: `Device(id)` (library + `SyncStore(library.db)` + cursors), `device(id)` (started), `pull(to, from)` (gathers every page, limit 3, and applies them in one `apply`), `both(a, b)`, `sub`, `item`, `userPlaylists(name)`, `entries(playlistId)`. `SyncSessionTest.kt`: `Side`, `pair()`, `connect(a, b, pipe)`, `SMALL_PAGE = 3`, `pipe.fromA.pages()`. `SyncSelectionTest.kt`: `Switches(members)` with `testLibrary()`.

### 1. Retention deletes stay on the device (decision 1)
Tests first (red):
- `SyncStoreTest.prunedHistoryIsNotLoggedAsADelete`: `a`, `b` started; `a` upserts `HistoryEntry("yt", "old", VIDEO, "old", "u", lastWatchedAtMillis = 1_000)` and a `PartProgress("yt", "old", "p1", 5, 10, false, 1)`; `pull(b, a)`; `a.library.set(HistoryKeepPref, Retention.DAYS_30)`; `assertEquals(1, a.library.pruneHistory(nowMillis = 400 * day))`; then `assertNull(a.store.logged("history", """["yt","old"]"""))`, same for `part_progress` `["yt","old","p1"]`; `pull(b, a)`; `b` still has the history row and the part progress. Then `b` re-watches it (upsert with a later `lastWatchedAtMillis`), `pull(a, b)`: `a` has it again (a peer's later edit still arrives).
- `SyncStoreTest.aManualHistoryRemovalStillTravels`: `a.library.removeFromHistory("yt", "x")` (or `db.history().delete...`, whatever `removeFromHistory` calls) after both had it; `pull(b, a)`: gone on `b`.
- Rewrite `SyncServiceTest.prunedHistoryRowsAreDeletedOnThePeerToo` as `prunedHistoryRowsStayOnThePeer`: same setup; after the prune, upsert a new `marker` history row on `a`, `eventually { b...get("yt", "marker") }`, then `assertNotNull(b.library.db.history().get("yt", "old"))`.

Green:
- In `SyncSchema.kt` add:
  ```kotlin
  /**
   * Runs [block], local deletes in the caller's write transaction, and drops the tombstones it logged, so the deletes stay on this
   * device and never delete rows on a peer (ADR 0113). Does only [block] when sync was never started.
   */
  internal suspend fun <T> PooledConnection.withoutSyncDeletes(block: suspend () -> T): T
  ```
  Read the watermark with `usePrepared("SELECT $SEQ_BASE") { st -> if (st.step() && !st.isNull(0)) st.getLong(0) else null }`, run `block()`, then, when the watermark is not null, `DELETE FROM sync_log WHERE deleted = 1 AND seq > ?1`. A row that had a live entry had it replaced by the new tombstone (`ON CONFLICT` in `logRow`), so after this the row has no entry at all, as after `removeOrphans`. The seq counter in `sync_state.lastSeq` keeps its value, so no number is given twice.
- In `HistoryRetention.kt` wrap the loop: `tx.immediateTransaction { withoutSyncDeletes { ... } }`. Update the KDoc: retention is local to each device (ADR 0113); a peer keeps its rows; a later edit from a peer brings a row back and the next prune takes it again.

Commit: `fix(sync): keep history retention deletes on their device`.

### 2. Seed history-like rows at their own time (bullet 3)
Tests first (red), in `SyncStoreTest`:
- `historyFromBeforeSyncIsSeededAtItsOwnTime`: `a = Device("a")`, `b = Device("b")` (not started). `a` upserts history `"v"` with `lastWatchedAtMillis = 9_000`, `b` the same key with `5_000` (so a tie at ts 1 would pick `b`'s older row, since `"b" > "a"`). Start both, `both(a, b)` twice: both have `9_000`. Also `assertEquals(9_000, a.store.logged("history", """["yt","v"]""")?.ts)`.
- `aSeedTimeInTheFutureIsCappedAtNow`: a history row with `lastWatchedAtMillis = System.currentTimeMillis() + 10 * day`, then start: its logged `ts <= System.currentTimeMillis()` and `ts > 1`.
- `rowsWithoutASeedTimeStillSeedAtOne`: a subscription from before sync logs `ts == 1` (unchanged behaviour).

Green:
- `SyncRole.Synced(val type: SyncType?, val keep: String? = null, val seedTime: String? = null)` in `Tables.kt`, KDoc: "[seedTime] is SQL over `R` giving the row's own time in ms, the timestamp it is seeded with when it predates the log; null seeds at 1, so any real edit wins." Set it on the HISTORY tables: `history` `R.lastWatchedAtMillis`, `part_progress` `R.updatedAtMillis`, `tracker_records` `R.updatedAtMillis`, `tracked` `R.updatedAtMillis`, `watch_sessions` `R.endedAtMillis`, `pending_progress` `R.addedAtMillis`, `updates` `COALESCE(R.readAtMillis, R.roundAtMillis)`. `Tables.synced` passes it: `SyncedTable(t.name, it.keep, it.seedTime)`.
- `SyncedTable(val name: String, val keep: String? = null, val seedTime: String? = null)`.
- In `SyncSchema.kt` pull the wall-clock expression out of `TICK` into `private const val NOW_MILLIS = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"` (TICK uses it). `seedSql` stamps `ts` with `MAX(1, MIN(COALESCE(${seedTime}, 1), $NOW_MILLIS))` when `seedTime` is set, else `1`.
- After seeding (where `syncCounter` runs today), raise the clock past what was seeded: `UPDATE sync_state SET clock = MAX(clock, (SELECT COALESCE(MAX(ts), 0) FROM sync_log)) WHERE id = 0`, so the next local edit is stamped after every seeded row.

Commit: `fix(sync): seed history-like rows at their own time`.

### 3. A parent that wins keeps its children (bullet 2)
Tests first (red), in `SyncStoreTest`. Add a helper next to `pull`:
```kotlin
/** Like [pull], but applies each page of [limit] on its own as a session does, carrying held children to the next page. */
private suspend fun pullPaged(to: Device, from: Device, limit: Int = 2)
```
(loop: `page = from.store.after(cursor, to.id, limit)`, `next = from.store.after(page.last().seq, to.id, 1)`, `r = to.store.apply(carried + page, last = next.isEmpty())`, `carried = r.held`, store the cursor.)
- `aParentsTombstoneIsLoggedBeforeItsChildren`: `a` creates playlist `Mix` with items v1..v4, `deletePlaylist`; among `a.store.after(0, "b", limit = 1_000)` the `playlists` tombstone's `seq` is lower than every `playlist_items` tombstone's.
- `aParentEditedAfterItsDeletionElsewhereKeepsItsChildren`: `a` creates `Mix` with v1..v4; `pull(b, a)`; `a.library.deletePlaylist(id)`; `delay(20)` (the triggers stamp with the wall clock; this keeps `b`'s edit later than every tombstone of the cascade); `b.library.renamePlaylist(id, "Kept")`; `pullPaged(b, a)`; `pull(a, b)`; `both(a, b)`. On both devices: the playlist is `Kept` and `entries(id) == listOf("v1", "v2", "v3", "v4")`.
- `aChildDeletedAloneStaysDeletedWhenItsParentIsEdited`: after a shared `Mix` with v1, v2: `a.library.removeFromPlaylist(id, "yt", "v1")`, then `b` renames the playlist; `both(a, b)` twice: both have only v2 (only a lost parent tombstone re-logs children).

Green:
- `SyncSchema.kt`: `${tag}_d` becomes `BEFORE DELETE` (same WHEN and body), so the parent's tombstone takes its seq before the cascade logs the children's. Bump `TRIGGER_FORMAT` to 3 (the tag hashes it, so every device replaces its triggers at the next install; step 4 makes that install also reconcile the log). Update the `triggerSql` KDoc ("Delete logs before the row goes, so a parent's tombstone comes before its cascaded children's…"). Make `TICK` `internal` (step 4 and this step use it).
- `SyncStore.apply`, in the skip branch:
  ```kotlin
  if (local != null && !newer(ch, local)) {
      skipped++
      // why: the peer deleted a row this device edited later; the cascade's child tombstones that follow would empty it, so its children are logged anew to win over them
      if (ch.deleted && !local.deleted) relogChildren(this, ch.table, pk)
      continue
  }
  ```
- `private suspend fun relogChildren(c: PooledConnection, table: String, pk: String)` in `SyncStore`: for every `t` in `Tables.synced`, read its foreign keys to `table` with `SELECT id, "from", "to" FROM pragma_foreign_key_list(?1) WHERE "table" = ?2` (group the rows by `id`; a key can have two columns, like `(source, creatorId)`). For each key: `execSQL(TICK)`, then one statement
  `INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) SELECT '<t>', pkJson(C), (SELECT clock FROM sync_state WHERE id = 0), (SELECT device FROM sync_state WHERE id = 0), 0, <base> + ROW_NUMBER() OVER (), rowJson(C) FROM "<t>" C WHERE EXISTS (SELECT 1 FROM "<table>" R WHERE <pkMatch over ?1> AND R."to1" = C."from1" AND ...)<t.keepFor("C")> ON CONFLICT (tbl, pk) DO UPDATE SET ts = excluded.ts, device = excluded.device, deleted = 0, seq = excluded.seq, row = excluded.row`
  with `<base>` from `seqBase(c)` (bind it as `?2`, the parent key as `?1`), then `syncCounter(c)`. One level is enough (see the foreign key list above).

Commit: `fix(sync): log a parent's tombstone first and keep the children of a parent that wins`.

### 4. Install at open and reconcile the log (bullet 1)
Tests first (red), new `sharedLogic/src/commonTest/kotlin/sync/SyncInstallTest.kt` (file databases: `File.createTempFile("tyba-sync", ".db")`, `Room.databaseBuilder<TybaDatabase>(file.path).tyba()`, close and delete at the end; raw SQL through `db.useWriterConnection { it.execSQL(...) }`):
- `triggersComeBackWhenTheDatabaseOpens`: open, `SyncStore(db).start("a")`, drop every `sync_playlists_*` trigger (names from `SELECT name FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'sync\_playlists\_%' ESCAPE '\'`), close; reopen with `tyba()` and, without calling `start`, insert a `Playlist(name = "New")` through the DAO: `SyncStore(db).logged("playlists", "[<id>]")` is not null and its row has `"name":"New"`.
- `aDatabaseThatNeverSyncedGetsNoTriggers`: open a new file database, write a subscription, reopen: no trigger whose name starts with `sync_`, no `sync_log` row.
- `aStaleLogIsReconciledWhenTheTriggersAreReinstalled` (in-memory is enough: `device("a")` from `SyncStoreTest` style, or a local `Device`): create `Mix` with v1, v2, v3. Read the v1 entry (`ts`, `seq`). Make the log stale the way an old database is: `UPDATE sync_log SET row = json_remove(row, '$.thumbnails') WHERE tbl = 'playlist_items'`; drop the `sync_playlists_*` and `sync_playlist_items_*` triggers; then write without triggers: `UPDATE playlists SET name = 'Renamed'`, delete v2 (`DELETE FROM playlist_items WHERE itemId = 'v2'`), insert v4 with the DAO. Call `a.store.start("a")`. Then:
  - v1: same `ts` and `device`, higher `seq`, row now has `thumbnails` (only a missing key: content kept, numbered anew so a peer that rejected it gets it);
  - the playlist: higher `ts`, row has `"name":"Renamed"` (an edit nobody logged: a new timestamp, so it wins);
  - v2: `deleted == true`, higher `ts`;
  - v4: logged;
  - a fresh `device("b")` after `pull(b, a)` has `Renamed` with v1, v3, v4.
- `aLoggedTombstoneOfARowThatCameBackIsLive`: delete a subscription with triggers dropped... (simpler: drop the triggers, re-insert a row whose entry is a tombstone; after `start` the entry is live with a new ts).
- `reconcilingTwiceChangesNothing`: call `start` twice more after the reconcile: `lastSeq()` stays the same (the current triggers make install a no-op apart from the seed).

Rewrite `MigrationTest.v38To39KeepsSyncState`: insert the seven `subscriptions` rows too (`INSERT INTO subscriptions (...) VALUES ('yt', 'c$i', ...)` with the v38 NOT NULL columns; read them from `sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/38.json`); assert `device == "dev"`, `clock == 42` (a log entry that only lacks keys is renumbered, never re-stamped, so the clock stays), `lastSeq >= 7`; after `store.start("dev")` and one upsert, `store.lastSeq() == <lastSeq before the upsert> + 1`.

Green:
- New `sharedLogic/src/commonMain/kotlin/sync/SyncInstall.kt`:
  ```kotlin
  /** One prepared statement at a time, on the open callback's connection or on the store's writer connection. */
  internal interface SyncSql {
      suspend fun <R> prepared(sql: String, block: (SQLiteStatement) -> R): R
  }

  internal fun PooledConnection.syncSql(): SyncSql   // usePrepared(sql, block)
  internal fun SQLiteConnection.syncSql(): SyncSql   // prepare(sql).use(block)

  /**
   * Gives every synced table current triggers (ADR 0028, 0113). A table whose triggers were missing or stale (a migration rebuilt it
   * or changed its columns, or the trigger format changed) has its log reconciled with its rows first; then rows with no entry are seeded.
   * Needs the row of `sync_state`; the caller holds a write transaction.
   */
  internal suspend fun installSync(sql: SyncSql)

  /** For the database's open callback: [installSync] in a savepoint when `sync_state` has its row, nothing otherwise. */
  internal fun installSyncOnOpen(connection: SQLiteConnection)

  /** Installs the sync triggers when the database opens, before any write, so a migration's rebuilt tables log from the first write (#361). */
  internal object SyncOpenCallback : RoomDatabase.Callback() {
      override fun onOpen(connection: SQLiteConnection) = installSyncOnOpen(connection)
  }
  ```
  `installSyncOnOpen`: `SELECT 1 FROM sync_state WHERE id = 0`; if absent return. Else `SAVEPOINT sync_install`, `runBlocking { installSync(connection.syncSql()) }` (it never suspends: every statement is blocking on this connection; `runBlocking` is already used in commonMain, e.g. `library/Startup.kt`), `RELEASE sync_install`; on `androidx.sqlite.SQLiteException` `ROLLBACK TO sync_install`, `RELEASE sync_install`, report with `CrashReports.error("sync-install", e)` and return (the open must not fail; `SyncStore.start` installs again). Do not touch Room DAOs here; raw SQL only. A savepoint works inside or outside a transaction.
- Move the body of `SyncStore.install` into `SyncInstall.kt` over `SyncSql` (read `PRAGMA table_info` there without the store's cache; `seqBase`/`syncCounter` equivalents as private functions there; `SyncStore` keeps its own for `renumber`/`apply`). Per table `t`:
  1. trigger names with the prefix; `current` = the four `tag_i/_m/_u/_d` names are all present; `stale` = every other name with the prefix. If not `current`: drop the stale ones, run `triggerSql`, then **reconcile** (below).
  2. seed (`seedSql`, bound with the seq base) as today, then `syncCounter` and the clock raise from step 2.
- **Reconcile** for table `t` with columns `c` (each case gives the entry a new seq: `NEXT_SEQ` then `seq = (SELECT lastSeq FROM sync_state WHERE id = 0)`; "new ts" means `TICK` first and `ts = sync_state.clock, device = sync_state.device`):
  - A. Live entries whose row exists (within keep) with other content: `SELECT L.pk, L.row, ${rowJson("R", c)} FROM ${quoted(t)} R JOIN sync_log L ON L.tbl = '<t>' AND L.pk = ${pkJson("R", c)} WHERE L.deleted = 0 AND L.row IS NOT ${rowJson("R", c)}${keepFor("R")}`. Parse both with kotlinx JSON. **Edited** when some key present in both objects has a different value (an unparsable logged row counts as edited). Edited: new ts, new seq, `row` = current. Not edited (the logged row only lacks keys, or has keys the table no longer has, as after a column was added or renamed): `row` = current, new seq, **ts and device kept**, so a peer that has the row skips it as not newer and a peer that rejected it takes it now.
  - B. Tombstones whose row exists (within keep): `deleted = 0`, `row` = current, new ts, new seq.
  - C. Live entries whose row is gone (`NOT EXISTS (SELECT 1 FROM t R WHERE R."k1" = json_extract(L.pk, '$[0]') AND ...)`, ignoring keep): `deleted = 1`, `row = NULL`, new ts, new seq.
  Do A-C in Kotlin loops over the selected keys (they run once per schema or format change; `TRIGGER_FORMAT = 3` from step 3 makes every device reconcile once on update, which rewrites the pre-database-37 rows that lack `thumbnails`).
- `SyncStore.start`: replace the `install` loop with `installSync(syncSql())` inside the same transaction (receiver is the `PooledConnection` of `immediateTransaction`), then `mergeSameNamed(this)` as before. Delete the old private `install`.
- `library/Database.kt` `tyba()`: add `.addCallback(SyncOpenCallback)` before `.build()`.

Commit: `fix(sync): install triggers when the database opens and reconcile the log with the tables`.

### 5. A type off longer than the tombstone lifetime re-pulls without trusting its copy (decision 2)
Design: a log entry with `ts = 0` is "distrusted": it loses to any peer row (real timestamps are at least 1) and is never sent. Turning a type back on after more than `TOMBSTONE_MAX_AGE_MILLIS` off (or with no recorded off time) distrusts this device's live entries of its tables instead of renumbering them; its own tombstones are renumbered so they still go out. The full re-pull from a peer (already scheduled by `RefetchPref`) replaces each row the peer has; when that pull is caught up, rows still distrusted whose entry another device wrote were deleted elsewhere and are removed here without tombstones. Rows this device wrote itself (`device` = its own id) stay distrusted and unsent for now, because today's full pull leaves the receiver's own rows out (`SyncSession.push`); plan 002.1 changes that and widens the removal. A local edit meanwhile logs a real timestamp, so it is trusted again and travels.

Tests first (red):
- `SyncSelectionTest` (give `Switches` a clock: `testLibrary(clock = { now.get() })` with an `AtomicLong`, and start its store: `store.start("me")`; keep the store in a field):
  - `aTypeOffLongerThanTheTombstoneLifetimeDistrustsItsCopy`: create a playlist (logged, `ts > 0`); `setSyncs(PLAYLISTS, false)`; advance the clock by `TOMBSTONE_MAX_AGE_MILLIS + DAY`; `setSyncs(PLAYLISTS, true)`: the playlist's entry has `ts == 0`; `store.after(0, "peer", limit = 1_000)` has no `playlists` entry; `of().refetchTypes == setOf(PLAYLISTS)`.
  - `aTypeOffForAShortWhileKeepsItsCopy`: off for one day: the entry keeps its `ts` and gets a higher `seq` (today's renumber).
  - `aTypeOffWithNoRecordedTimeCountsAsLongOff`: `library.set(SyncType.PLAYLISTS.onPref, false)` directly (a device that turned it off before this change), then `setSyncs(PLAYLISTS, true)`: `ts == 0`.
  - `aLocalTombstoneStillGoesOutAfterALongOff`: delete a playlist while off; after the long re-enable its tombstone has a higher `seq` and `after` returns it.
  - `theFullPullDropsWhatThePeerDidNotSend`: while PLAYLISTS is on, bring two playlists P1 and P2 in as a peer's changes (`store.apply(listOf(Change("playlists", "[<id>]", ts = <real ms>, device = "peer", deleted = false, row = <row JSON with id and name>)))`, so their entries carry `device == "peer"`), and create P3 locally (`device == "me"`). Long off, then on. Apply P1 again as the peer's change with a later ts (what the full pull brings), then `exchange("peer").caughtUp(everything)`: P1 stays (trusted), P2 is gone from the table and from the log and `store.after(0, "x", limit = 1_000)` holds no tombstone for it, P3 stays with `ts == 0` (this device's own row; plan 002.1 removes such rows once the full pull carries them).

Green:
- `SyncSelection.kt`:
  ```kotlin
  /** When each type was turned off on this device, by [SyncType.name]; read when it is turned back on (ADR 0113). */
  internal val SyncOffSincePref: Pref<Map<String, Long>> = Pref("device.sync.offSince", PrefScope.DEVICE, emptyMap(), ..., ...)
  ```
  (encode/decode a `Map<String, Long>` the way `LastSeenPref` in `SyncTypes.kt` does.) In `setSyncs`: turning off a type that is on records `library.clock()` for it (keep an existing record). Turning on a type that is off: `val long = since == null || library.clock() - since > TOMBSTONE_MAX_AGE_MILLIS`; the `RefetchPref`/`RefetchFromPref` update stays as it is; then, when `store.enabled()`, `if (long) store.distrust(tables) else store.renumber(tables)`; drop the record. Update the KDoc of `setSyncs`.
  In `Exchange.caughtUp`, after the prefs are updated and `done` is not empty: `store.dropDistrusted(done.flatMap { it.tables }.toSet())` (outside the lock).
- Add `SyncOffSincePref` to `AllPrefs` in `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt` (next to `RefetchPref`).
- `SyncStore.kt`:
  ```kotlin
  /**
   * For a type turned back on after the tombstone lifetime (ADR 0113): this device's live entries of [tables] lose to any peer's row and are
   * not sent (timestamp 0), and its tombstones of them get new numbers so they still go out.
   */
  public suspend fun distrust(tables: Set<String>)

  /**
   * Removes the rows of [tables] whose entry is still distrusted and was written by another device, once a peer's full pull of them is in:
   * the peer did not have them, so they were deleted elsewhere. Deleted without tombstones, children first. Returns how many rows went.
   */
  internal suspend fun dropDistrusted(tables: Set<String>): Int
  ```
  `distrust`: one immediate transaction: `UPDATE sync_log SET ts = 0 WHERE deleted = 0 AND tbl IN (json_each)`, then renumber only `deleted = 1` entries of those tables (as `renumber` does), `syncCounter`. `dropDistrusted`: one immediate transaction, `withoutSyncDeletes { ... }` (step 1), over `Tables.synced` filtered to `tables` in reverse order: `DELETE FROM t WHERE rowid IN (SELECT R.rowid FROM t R JOIN sync_log L ON L.tbl = '<t>' AND L.pk = pkJson(R) WHERE L.deleted = 0 AND L.ts = 0 AND L.device != (SELECT device FROM sync_state WHERE id = 0))`, count `changes()`; then `DELETE FROM sync_log WHERE ts = 0 AND deleted = 0 AND device != (SELECT device FROM sync_state WHERE id = 0) AND tbl IN (...)` (entries whose row a cascade already took). Keep the own-device condition in one place (a private constant or parameter) so plan 002.1 can drop it with a one-line change.
- `SyncTables.kt`: add `AND ts > 0` to `SyncDao.after`, `afterIn` and `countAfter`, and say so in their KDoc ("distrusted entries, ADR 0113, are never sent").

Commit: `fix(sync): re-pull a type left off past the tombstone lifetime without trusting its copy`.

### 6. ADR
- New `docs/adr/0113-sync-log-follows-the-tables.md` (check `ls docs/adr` first; if 0113 is taken, stop and report, since the plan files name this path). Format like `docs/adr/0112-android-10-minimum-for-tls-1-3-sync.md`:
  - Title `# 0113: The sync log follows the tables`.
  - Status line (`ADR-LINK(n)` as explained in the next bullet): `Status: accepted, <today>. Issue #361. Amends ADR-LINK(0028) and ADR-LINK(0031); supersedes the Sync point of ADR-LINK(0043).`
  - Context: the five edges above, in two or three sentences each at most.
  - Decision bullets: triggers installed at open, with the reconcile rules (missing keys keep the timestamp, edits get a new one, rows gone become tombstones); tombstone of a parent before its children, a parent that wins re-logs its children; seeding at the row's own time for history-like tables, capped at now; retention is local to each device, its deletes leave no tombstone, a peer's later edit brings a row back until the next prune, a manual removal or clear still travels; a type off longer than the tombstone lifetime (or with no recorded off time) is re-pulled without trusting the local copy (timestamp 0, not sent; rows the peer's full pull did not bring are removed without tombstones; local edits after turning it on count; local deletes made while off still go out), and rows this device wrote itself stay distrusted and unsent (a full pull does not carry a receiver's own rows yet).
  - Alternatives: a device-wide re-pull from scratch (drop the local tables first): the data is gone until a peer answers; keeping 0043's synced retention: a device with a short retention empties the history of every other device; bumping the database version so stale peers cannot connect: forces every device to update together.
  - Consequences: a device that turns a type back on after a long time loses what it alone had of that type; if every peer also had the type off, the full pull brings nothing and the local copy of that type is removed (say so plainly); each device re-sends its whole log once after the update (renumbered entries the peers skip).
- Status lines only (a record is not edited to say something new, `docs/adr/README.md` header). Below, `ADR-LINK(n)` stands for a relative Markdown link to that ADR file, written `[n]` followed by `(n-<slug>.md)` as in the existing Status lines (spelled out here only because the docs check would follow a real link in this plan): append to 0028's Status `Amended by ADR-LINK(0113): triggers at open, parent wins keep children, local retention, a type off past the tombstone lifetime re-pulls without trusting its copy.`; to 0031's Status `Amended by ADR-LINK(0113): a type off longer than the tombstone lifetime is re-pulled without trusting the local copy.`; to 0043's Status `The Sync point is superseded by ADR-LINK(0113): retention is local to each device.` (the index script then shows 0043 as "Accepted, partly superseded"). This is how the repo records the grill's "update ADR 0028/0031 text on expiry".
- `sh scripts/check/adr-index.sh > docs/adr/README.md`.

Commit: `docs(adr): 0113 the sync log follows the tables` (last commit: ends with `Closes #361`).

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*SyncStoreTest*' --tests '*SyncInstallTest*' --tests '*SyncSelectionTest*' --tests '*SyncSessionTest*' --tests '*SyncServiceTest*' --tests '*HistoryRetentionTest*' --tests '*MigrationTest*' --tests '*PrefTest*' --tests '*TableRegistryTest*'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest*'
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
```

## Risks
- Room's `onOpen` runs on Room's own thread while it opens the pool; `runBlocking` there is fine because `installSync` never suspends on that connection. If Room 2.8.5 turns out to call `onOpen` inside a transaction, the savepoint still works. If a test shows `onOpen` is not called for `Room.databaseBuilder(...).tyba()`, report it instead of moving the install elsewhere.
- The reconcile's "edited" test compares JSON values key by key; SQLite's `json_object` writes the same value the same way, so equal content compares equal. A renamed column's old key is ignored, which can hide an edit to that one column made while the triggers were missing.
- Parent-wins: the re-logged children get this device's next tick. A cascade of many children stamps its tombstones up to one ms apart past the delete; an edit on the other device within that window (well under a second) can still lose some children. The test uses `delay(20)` for that reason.
- Distrust and the same-named merge (ADR 0095): merging a distrusted playlist into a peer's same-named one moves its children with real timestamps, so they are trusted and sent. Accepted edge.
- Distrusted rows stay visible and unsent until a peer finishes the full pull. If every other member also had the type off, that pull brings nothing and the local copy is removed: written into the ADR's Consequences.
- `SyncServiceTest` is not in the #360 or #421 plans' file lists; `SyncSessionTest` and `SyncSession.kt` are (#360), so this plan leaves them alone. Its acceptance still runs `SyncSessionTest`, whose existing tests must keep passing against the new triggers.
- Updating installs a new trigger format on every device and renumbers the stale entries: the first sync after the update sends more than usual. Peers skip what they have.
- Manual check after merge (the user tests in the Flatpak build): with two devices paired, turn Playlists off on one for a while is not testable in real time; check instead that history pruned on one device (retention 7 days) stays on the other, and that a playlist renamed on one device after it was deleted on the other comes back with its items on both.
