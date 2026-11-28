---
id: 001.1
title: "Sync: orphans of a peer batch are dropped without tombstones"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #356 (end the commit message with `Closes #356`). After `SyncStore.apply` the rows left without their parent are deleted while the triggers are live (`applying = 0`), so each one logs a fresh tombstone with a newer timestamp and travels back to the peer. Example: device B has Subscriptions off and Feed cache on. A sends feed rows for channels B does not follow, B inserts them, deletes them as FK orphans, logs tombstones and sends them back, and A loses its feed cache for those channels on every refresh. Also, `PRAGMA foreign_key_check` scans the whole database on every batch, including the 5 s position writes.

## Scope
In scope:
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`: `apply()` and `removeOrphans()` (now around lines 159-275).
- A regression test in `SyncStoreTest`.

Out of scope: the order of `mergeSameNamed` (it must keep running with the triggers on, after `applying = 0`, as its `why:` comment says); paging or cursors; ADR 0028 (it does not describe orphan handling, so it needs no change).

Background you need:
- Every FK in the schema is `ON DELETE CASCADE`, and `apply` runs with `PRAGMA defer_foreign_keys = ON`. A parent deleted by a peer's tombstone cascades to its local children with `applying = 1`, so those children log nothing. The orphans `foreign_key_check` finds at the end of a batch are therefore rows the batch itself wrote whose parent is missing on this device (a parent the peer does not send, or that this device does not hold). No orphans exist before a batch, since each batch ends FK-clean.
- `sync_state.applying = 1` turns the logging triggers off (`SyncSchema.kt`, `ACTIVE`).
- In `apply`, each applied change is written to `sync_log` with `INSERT ... ON CONFLICT (tbl, pk) DO UPDATE`.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncStoreTest.kt`

## Steps
1. Read `SyncStore.apply`, `removeOrphans`, `currentRow`, `columns` and `pkMatch`/`rowJson` (in `SyncSchema.kt`, read only), plus the test helpers at the top of `SyncStoreTest.kt` (`Device`, `device()`, `pull()`, `both()`, `sub()`).
2. In `apply`, collect the set of tables the batch touched: the `ch.table` of every change that was applied (written or deleted).
3. Move orphan removal before `UPDATE sync_state SET applying = 0 ...`, so the deletes run with the triggers off. Change `removeOrphans(c, tables)` so that:
   - it runs `PRAGMA foreign_key_check(<table>)` (quoted with `quoted()`) once per touched table instead of the whole-database form. Only a touched table can hold a new orphan, because every FK cascades.
   - for each orphan `(table, rowid)` it reads the row's key first (`SELECT json_array(<pk cols>) FROM <table> WHERE rowid = ?1`, built like `normalizedPk`/`rowKey` from `columns(c, table).pk`), deletes the row, then deletes its `sync_log` entry (`DELETE FROM sync_log WHERE tbl = ?1 AND pk = ?2`). Dropping the log entry instead of tombstoning means this device neither keeps nor re-sends a row it cannot hold, and the peer keeps its copy. Note: a table whose pk is `rowid` (the `Columns` fallback) uses the rowid as its key the same way.
   - it returns the number of distinct orphans removed (`Applied.orphansRemoved` keeps its meaning).
4. Keep `mergeSameNamed(this)` after `applying = 0`, as now. A merge cascades through FKs and does not create orphans, so no second orphan pass is needed after it.
5. Update the KDoc of `apply`: rows the batch wrote whose parent this device does not hold are removed without being logged, so they are not sent back as deletions.
6. Add a test to `SyncStoreTest`, e.g. `feedRowsForAChannelTheReceiverDoesNotFollowAreNotDeletedOnTheSender`:
   - `val a = device("a"); val b = device("b")`. On `a`, subscribe to a channel (`a.library.db.subscriptions().upsert(sub("c1"))`, or whatever the existing tests use) and store a feed row for it (`a.library.db.feed().upsertAll(listOf(FeedItem(...)))` with `source = "yt"`, `creatorId = "c1"`, the fields in `Entities.kt` `FeedItem`).
   - Pull from `a` into `b` with only the feed tables, as a device with Subscriptions off does: write a local pull variant that passes `tables = setOf("feed_items")` to `from.store.after(...)` (the `after` signature takes `tables: Set<String>?`).
   - Assert `b` holds no `feed_items` row for `c1` (it was an orphan), `b.store.logged("feed_items", <pk>)` is null, and `Applied.orphansRemoved == 1`.
   - Then `pull(a, b)` (everything b has) and assert `a` still has its feed row, and `a.store.logged("feed_items", <pk>)` is not a tombstone (`deleted == false`). Build `<pk>` with the same JSON form the log uses (read it from `a.store.after(0, "b")` instead of building it by hand).
7. Run the existing `SyncStoreTest` cases too (the acceptance command runs the whole class). `anEntryAddedToAPlaylistDeletedElsewhereGoes` must still pass: the playlist tombstone cascades on A, and on B the orphan entry is dropped with its log entry.
8. `./gradlew spotlessApply`, commit with `Closes #356`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncStoreTest'
```

## Risks
- `PRAGMA foreign_key_check(table)` reports the child table and rowid of each violating row of that table only. Make sure the tables you pass are children (the touched tables), not just parents.
- A row whose parent comes in a later batch is dropped here and is not re-sent, because the peer's cursor has moved past it. This is unchanged from today, and the row is no longer deleted on the peer, which is the bug.
- Comments must be `why:` lines or KDoc (`comments` hook).
