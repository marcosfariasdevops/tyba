---
id: 002.1
title: "Sync: every playlist, item and folder membership reaches a freshly paired device"
wave: 002
depends_on: [001.1]
---

## Goal
Issue #395: at least some manual playlists did not reach a newly paired device. A freshly paired device must end up with every manual playlist, its items and its folder membership, including rows that predate the sync log or a schema change, and a regression test in the sharedLogic sync tests must hold it.

## Scope
In: the receiving side of `SyncStore.apply` (a row JSON that lacks a column), sharedLogic sync tests for a fresh peer and for an already paired peer that skipped rows; and the last piece of #361's decision 2 that 001.1 could not do because the #360 plan owned `sync/SyncSession.kt` in wave 001: a full pull also sends the receiver's own rows, so a type turned back on after the tombstone lifetime also drops this device's own rows the peer no longer has.
Not in: what 001.1 (#361) already did (see "State after 001.1"), UI, a database version bump, the cursor rules for other kinds of rejection, handoff (#360's changes to `SyncSession.kt` are merged by then; do not touch its `Now`/playback code).

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncSchema.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncSession.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncStoreTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncSessionTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncSelectionTest.kt`
- `docs/adr/0113-sync-log-follows-the-tables.md` (one bullet, written by 001.1 in this batch)

Outside `sync/`: only the ADR 0113 file. No wave-002 sibling lists any of these (checked: #396, #397, #398, #399, #391 plans).

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #395`, except the last commit of this plan, which ends with `Closes #395`.
- Before each commit run `tyba-gradle spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it). (This plan adds none.)
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`ArchitectureTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `tyba-gradle <args>` (it takes the lock), with targeted tasks; never `./gradlew`, never the full `check`, never a whole module's tests.
- No mocks: real Room databases through `testLibrary()` (the `testing` module), as the existing sync tests do.

### Reproduction by reading the code (device A with playlists, fresh device B pairs)
How PLAYLISTS travels. The type covers, in apply order (parents first, `library/Tables.kt:163-207`): `playlists` (id from `IdPolicy.Derived` for built-in and source playlists, random for manual ones), `playlist_folders` (random id), `playlist_folder_members` (FK to both), `playlist_items` (FK to `playlists`, key `(playlistId, source, itemId)`), `smart_exclusions` (FK to `playlists`), `bookmarks` (random id, no FK). No table has a keep rule. There is no separate snapshot: the log is the snapshot. B's first `Message.Pull` asks with cursor 0 (`SyncSession.run`, `peers.peer(peerId)?.cursor ?: 0`), and A's `push` sends `store.after(0, "B", PAGE, tables)` in `seq` order, 200 per page. Each change carries the **logged** `row` JSON from `sync_log`, not the table's current row. B applies each page in its own transaction (`SyncStore.apply(taken, last = !m.more)`), holds children whose parent has not arrived (`Applied.held`, carried to the next page, cursor stopped before them) and merges same-named rows (ADR 0095) on the last page only.

What goes missing, and why:
1. **Items and bookmarks logged before database 37.** Database 37 added `thumbnails TEXT NOT NULL DEFAULT '[]'` to `playlist_items` and `bookmarks` (also `history`, `queue`, `updates`, `feed_items`; verified in `sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/37.json`). Entries logged before that (or between that migration and the next `start()`, while the old triggers still wrote the old `rowJson`) have no `thumbnails` key, and `seedSql` never rewrites an entry that exists. On B, `upsertSql` (`SyncSchema.kt:62-68`) inserts `json_extract(?1, '$."thumbnails"')`, which is NULL for a missing key, into a NOT NULL column: SQLite refuses an explicit NULL even with a default (checked), `runCatching` catches it, the change counts as `rejected` (`SyncStore.kt:229-240`). So B gets the playlist rows but not their older items: old playlists arrive empty or short, and old bookmarks are missing. Smart playlists look empty too until B's own refresh, since the feed rows they collect fail the same way. This is a #361 cause (the log was never reconciled after the schema change) made permanent by the next point. `episode` (database 28) is nullable, so a row without it lands with NULL there: it lands, but loses its episode reference.
2. **The cursor passes rejected changes (#357).** Since 10b508be the cursor stops only before a change rejected for a clock over a day ahead and before held children (`SyncSession.kt:215-217`); any other rejection is passed, so B never asks for those rows again, even after A is fixed, unless A gives them new `seq` numbers. Holding the cursor for every rejection would block a peer for good on one bad row, so that stays.
3. **Large backlogs (#358)**: fixed in the current code by b75ac1c1 and 301d45ad (each page applied and its cursor stored on its own, full pulls in table order, held children). Not a cause any more.
4. **Rows that predate the sync log** (created before sync was first turned on): `SyncStore.start` seeds every row without an entry (`seedSql`, ts 1), so they are logged and sent. Not a cause, unless their table was later changed (point 1).
5. **Playlists, folders, folder members, exclusions**: none of these tables got a NOT NULL column after sync existed (database 20); their rows land. Folder members whose playlist entry comes later in `seq` (a playlist renamed after being put in a folder) are held and applied with the next page; on the last page an orphan is removed only if its parent never came.
6. **Same-named merge (ADR 0095)**: on a fresh B there is nothing to merge, unless B made a playlist of the same name before pairing; then the smaller id survives with the union of items and folder memberships, on both devices. Not a cause.
7. **Writes A made without triggers** (between a table rebuild and `start()`): new rows were seeded at the next `start()`; edits and deletes were never logged, so B gets the old content or a row A deleted. Wrong content, not missing rows; 001.1 fixes it.

Conclusion: the missing data is point 1 together with point 2. 001.1 fixes the sender. This plan fixes the receiver, so a stale row from any sender lands, and adds the regression tests.

### State after 001.1 (merged before this plan starts)
Check these before writing code; if one is not there, stop and report.
- `sync/SyncInstall.kt` exists with `installSync(sql: SyncSql)`, `installSyncOnOpen(connection)` and `SyncOpenCallback` (added in `library/Database.kt` `tyba()`). Triggers are installed when the database opens if `sync_state` has its row, and by `SyncStore.start`.
- A table whose triggers were missing or stale has its log **reconciled**: a live entry whose row has the same values for every key both share (it only lacks keys, as before database 37) gets the current row JSON and a **new `seq`, its `ts` and `device` kept**; an entry whose shared values differ gets a new `ts` as well; a live entry whose row is gone becomes a tombstone; a tombstone whose row exists becomes live. `TRIGGER_FORMAT` is 3, so every device reinstalls and reconciles once after the update: A's pre-37 entries then carry `thumbnails`, and B, whose cursor already passed them, gets them again (new seq) and takes them (B has no entry for them, so they are newer).
- The delete trigger is `BEFORE DELETE` (a parent's tombstone comes before its children's); a local parent that wins over a peer's tombstone re-logs its children; history-like tables seed at their own time; retention deletes leave no tombstone; a type off longer than 90 days is re-pulled without trusting the local copy (log entries with `ts = 0` are not sent: `SyncDao.after`, `afterIn` and `countAfter` have `AND ts > 0`); a full pull also sends the receiver's own rows.
- `upsertSql(table, c)` is unchanged by 001.1, and `SyncStore.apply` still upserts every column of the table.
- `SyncStore.distrust(tables)` and `internal suspend fun dropDistrusted(tables): Int` exist; `dropDistrusted` removes only distrusted entries (`ts = 0`) written by another device (an own-device condition kept in one place), and `SyncSelection.Exchange.caughtUp` calls it for the types a peer finished pulling in full. `SyncSelectionTest.theFullPullDropsWhatThePeerDidNotSend` asserts that this device's own distrusted row (P3) stays with `ts == 0`.
- `SyncSession.push` (after #360's changes) still sends full tables with `store.after(from, peerId, pageSize, setOf(table))`, which leaves out entries whose `device` is the receiver.

What remains for this plan: a sender whose log is still stale reaches B as before. That is a peer at the same database version (41) running the previous release, since 001.1 does not bump the database version: a desktop not yet updated still sends pre-37 items, and B (updated) still rejects them. The receiver must land a row that lacks a column.

### Where things are today (verified)
`sync/SyncSchema.kt:62-68`:
```kotlin
internal fun upsertSql(table: String, c: Columns): String {
    val cols = c.all.joinToString { quoted(it) }
    val values = c.all.joinToString { "json_extract(?1, '$.${quoted(it)}')" }
    val rest = c.all - c.pk.toSet()
    val onConflict = if (rest.isEmpty()) "DO NOTHING" else "DO UPDATE SET " + rest.joinToString { "${quoted(it)} = excluded.${quoted(it)}" }
    return "INSERT INTO ${quoted(table)} ($cols) VALUES ($values) ON CONFLICT (${c.pk.joinToString { quoted(it) }}) $onConflict"
}
```
`sync/SyncStore.kt` `apply` (lines around 217-242 before 001.1; find the block by its text): after `accepts`, `if (!ch.deleted && rowKey(this, cols, ch.row ?: "{}") != pk) { rejected++; continue }`, then for a live change:
```kotlin
val wrote = runCatching {
    usePrepared(upsertSql(ch.table, cols)) { st ->
        st.bindText(1, ch.row ?: "{}")
        st.step()
    }
}.isSuccess
val stored = if (wrote) currentRow(this, ch.table, cols, pk) else null
if (stored == null) { rejected++; continue }
```
The stored row (`currentRow`, the full row as the table holds it) is what B logs, so B relays complete rows. `private val rowParser = Json { ignoreUnknownKeys = true }` is at the top of the file. `Columns(all, pk)` comes from `columns(this, ch.table)` (cached `PRAGMA table_info`).

Test helpers. `SyncStoreTest.kt`: `Device(id)`, `device(id)` (started), `pull(to, from)`, `both(a, b)`, `item(id)` (`PlayItem("yt", id, VIDEO, "Title $id", "https://x/$id")`), `userPlaylists(name)`, `entries(playlistId)`. `SyncSessionTest.kt`: `Side(id, peer)` (library with a clock at the real time, `store`, `selection`, `awaitCaughtUp()`, `cursor()`), `pair(a, b)` (starts both stores and adds the peer rows), `connect(a, b, pipe)`, `Pipe()` and `pipe.cut()`, `SMALL_PAGE = 3`, `pipe.fromA.pages()`. Library calls: `createPlaylist(name)`, `addToPlaylist(id, item)`, `renamePlaylist(id, name)`, `createFolder(name)`, `setInFolder(folderId, playlistId, true)`, `addBookmark(item, positionMillis)`; DAO reads: `db.playlists().list()`, `entries(id)`, `listEntries()`, `listFolders()`, `listFolderMembers()`, `listExclusions()`, `insertExclusions(listOf(SmartExclusion(playlistId, source, itemId)))`, `db.bookmarks().list()`. Raw SQL in a test: `library.db.useWriterConnection { it.execSQL("...") }` (`androidx.room.execSQL`, `androidx.room.useWriterConnection`).

A log "written before database 37" is made in a test with `UPDATE sync_log SET row = json_remove(row, '$.thumbnails', '$.episode') WHERE tbl IN ('playlist_items', 'bookmarks')`, with the triggers left as they are (as on a device that has not reinstalled them, i.e. a peer on the previous release).

### 1. Tests first (red)
`SyncStoreTest`:
- `aRowWithoutANewColumnTakesItsDefault`: `a` creates `Mix` with `v1`; take `a.store.after(0, "b", limit = 1_000)`; strip `thumbnails` from the `playlist_items` change's row (parse with `Json.parseToJsonElement(row).jsonObject`, drop the key, re-encode); `b = device("b")`; `b.store.apply(changes)`: `rejected == 0`, `b.entries(id) == listOf("v1")`, B's entry has `thumbnails == emptyList()`, and B's logged row for it contains the `thumbnails` key (B relays complete rows).
- `aRowWithoutAColumnKeepsTheLocalValue`: B already has `v1` with a non-empty `thumbnails` (insert it on `a` with `PlaylistEntry(..., thumbnails = listOf(SizedImage(...)))` through the DAO and `pull(b, a)`); then `a` changes the entry's title (DAO upsert, so it is logged with a later ts) and its new change is stripped of `thumbnails` before `b.store.apply`: B has the new title and still the old `thumbnails`.
- `aRowWithoutARequiredColumnIsStillRejected`: strip `title` (NOT NULL, no default) instead: `rejected == 1`, no row on B.

`SyncSessionTest`:
- `aFreshPeerReceivesEveryPlaylistWithItsItemsAndFolders`:
  - `a = Side("a", peer = "b")`, `b = Side("b", peer = "a")`, neither started. On `a`, before sync: playlist `Old` with `o1`..`o4` (these rows predate the log and are seeded at start). On `b`, before sync: playlist `Fresh` with `b1` (the same-named merge of ADR 0095).
  - `pair(a, b)` (starts both). On `a` after the start: folder `Shows`; playlist `Fresh` with `f1`, `f2`; `setInFolder(Shows, Old)`, `setInFolder(Shows, Fresh)`; `renamePlaylist(Old, "Old one")` (its entry now comes after its items and its folder membership, so with 3 per page children arrive before their parent and are held); a smart exclusion on `Fresh` (`SmartExclusion(fresh, "yt", "x")` through the DAO); a bookmark `bm` (`addBookmark(item, 5_000)`).
  - Strip `thumbnails` and `episode` from `a`'s logged `playlist_items` and `bookmarks` rows (SQL above).
  - `connect(a, b, pipe)`; `b.awaitCaughtUp()`; then, since B's merge travels back and forth, wait until B has exactly one user playlist named `Fresh` (loop on `b.awaitCaughtUp()` under `withTimeout`, as other tests wait).
  - On B: user playlists (no `builtin`, no `remoteSource`) are exactly `Old one` and `Fresh`; `Old one` has `o1, o2, o3, o4` in that order; `Fresh` has `{f1, f2, b1}`; every `playlist_items` row has `thumbnails == emptyList()`; folder `Shows` exists once and its members are exactly the two playlists' ids on B; the exclusion `(Fresh's id on B, "yt", "x")` is there; the bookmark `bm` is there. `pipe.cut()`.
- `aPairedPeerThatSkippedStaleRowsGetsThemOnceTheSenderReinstalls` (the state of the user's devices today):
  - `pair()`; `a` has `Mix` with `v1`..`v4`; strip `thumbnails` from `a`'s logged `playlist_items` rows; connect, both caught up, cut.
  - Make B look like it rejected them under the old code: on B, delete its `playlist_items` rows and then every `sync_log` entry of `playlist_items` (in one `useWriterConnection` block; the second delete also removes the tombstones the first one logged). B's cursor of A stays where it is, past those entries.
  - Make A reinstall as after the 001.1 update: drop A's `sync_playlist_items_*` triggers (`SELECT name FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'sync\_playlist\_items\_%' ESCAPE '\'`), then `a.store.start("a")` (the reconcile gives the stale entries new `seq` numbers and complete rows).
  - Connect again, catch up: B's `Mix` has `v1`..`v4` again. `pipe.cut()`.
  This test passes with 001.1 alone; it is here as the #395 regression for devices that already paired. If it fails, the reconcile of 001.1 is broken: report it rather than changing 001.1's code here, unless the fix is a one-line slip.

Run them: the three `SyncStoreTest` ones and `aFreshPeerReceivesEveryPlaylistWithItsItemsAndFolders` fail (rejected stale rows); the paired-peer test passes already. Commit: `test(sync): a fresh peer receives every playlist, item and folder membership`.

### 2. The receiver lands a row that lacks a column (green)
- `SyncSchema.kt`: change the signature to
  ```kotlin
  /**
   * The upsert of a peer's row JSON (bound to ?1) into [table]. Only the columns in [present] are written: a column the row lacks (an entry
   * the peer logged before the column existed) takes its default on insert and keeps the local value on update (#395).
   */
  internal fun upsertSql(table: String, c: Columns, present: Set<String>): String
  ```
  `cols` and `values` iterate `c.all.filter { it in present }`; `rest` is that list minus `c.pk`; `DO NOTHING` when `rest` is empty. The key columns are always in `present`, since `apply` has already checked the row's key against the change's.
- `SyncStore.apply`, live branch: before the upsert, read the row's keys: `val present = runCatching { rowParser.parseToJsonElement(ch.row ?: "{}").jsonObject.keys }.getOrNull()`; when null (not a JSON object) count it `rejected` and `continue`; then `usePrepared(upsertSql(ch.table, cols, present))`. Everything after stays: `currentRow` logs the full row as stored, so B relays complete JSON.
- A NOT NULL column without a default that the row lacks still fails the insert and is rejected (the third test).

Commit: `fix(sync): a peer's row without a column takes the column's default`.

### 3. A full pull carries the receiver's own rows (the rest of #361 decision 2)
Tests first (red):
- `SyncSessionTest.aFullPullAlsoSendsTheReceiversOwnRows`: `pair()`; `b.add("s1")` (written by `b`); connect, catch up both, cut; `b.selection = Selection.ALL.copy(refetch = SyncType.SUBSCRIPTIONS.tables.toSet())`; connect again, catch up: a page from `a` (`pipe.fromA.pages()`) with `fullTable == "subscriptions"` holds the `s1` change with `device == "b"`; B still has `s1` once (applying its own row again is skipped as not newer).
- `SyncSelectionTest.theFullPullDropsWhatThePeerDidNotSend`: change the P3 assertion: P3 (this device's own row, not brought by the full pull) is now gone from the table and the log, with no tombstone. Add `anOwnRowThePeerSendsBackStays`: an own playlist P4 that the "full pull" brings back (apply it as a change with `device == "me"` and a later ts) stays after `caughtUp`.

Green:
- `SyncSession.push`, the full-table loop only: `store.after(from, EVERY_DEVICE, pageSize, setOf(table))` and, in the `left` count, `store.count(from, EVERY_DEVICE, setOf(table)) + store.count(0, EVERY_DEVICE, later)` (the delta count and the delta loop keep `peerId`), with `// why: a full pull replaces the receiver's copy of a type (ADR 0113), so it also carries the rows the receiver wrote itself` and `private const val EVERY_DEVICE = ""` (no device id is empty).
- `SyncStore.dropDistrusted`: drop the own-device condition, so every distrusted entry's row goes; update its KDoc.
- `docs/adr/0113-sync-log-follows-the-tables.md`: in the bullet about a type off longer than the tombstone lifetime, replace the sentence that says this device's own rows stay distrusted and unsent with: a full pull also carries the rows the receiver wrote itself, so every row the peer no longer has is removed. Keep the rest.

Commit: `fix(sync): a full pull also sends the receiver's own rows` (body: `Refs #361`; last commit of the plan: ends with `Closes #395`).

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*SyncStoreTest*' --tests '*SyncSessionTest*' --tests '*SyncInstallTest*' --tests '*SyncSelectionTest*' --tests '*SyncServiceTest*'
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm
sh scripts/check/adr-index.sh | diff - docs/adr/README.md
```

## Risks
- `SyncSessionTest` runs under `runTest` with Room on real threads, like its other tests; wait with `awaitCaughtUp()` under a timeout, never a fixed delay. The ADR 0095 merge makes more than one batch go each way; assert on B only after it holds one `Fresh`.
- Upsert SQL now depends on the row's keys; SQLite prepares each statement anyway, so no cache is needed. A peer row with extra keys (a column this device does not have) cannot happen between equal database versions and is ignored as before.
- Smart playlists show what the feed holds; with the feed rows also landing now, a fresh device sees them filled once the feed type has synced. Not asserted here.
- Other rejections (a unique index other than the key, `accepts` rules) still pass the cursor by design (#357); none applies to manual playlists.
- Manual check after merge (the user tests in the Flatpak build): pair a fresh device with one that has playlists from before the update (some in folders) and compare the playlist list, item counts and folders on both; then the same with the old device not yet updated.
