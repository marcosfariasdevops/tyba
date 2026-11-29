---
id: 001.1
title: "Sync: apply each page and store its cursor, full pulls in table apply order"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #358 (the last commit message ends with `Closes #358`). Device sync (ADR 0028, 0031) holds a whole backlog in memory and applies it in one transaction:
- `SyncSession.pull` (`sharedLogic/src/commonMain/kotlin/sync/SyncSession.kt`, about lines 186-211) adds every `Message.Changes` page to `pending` until `more = false`, then calls `store.apply(taken)` once and stores the cursor once.
- `SyncStore.apply` (`sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`, about lines 171-261) runs that whole batch in one immediate transaction, holding the writer (player position writes, UI writes) for as long as it takes.
- If the connection drops mid-batch (Android leaving the foreground), nothing was stored and the next session starts from the old cursor, so a first sync of a big feed cache may never finish.

After this change the receiver applies and commits each page on its own and stores the cursor after each page, so a dropped connection resumes from the last page that was stored. A full pull (a type turned back on, `Pull.full`) is sent table by table in table apply order and its progress is stored per table, so it resumes too. Orphan removal and same-name merging still run once, on the batch's last page.

This plan also takes one bullet of #359 that lives in this code: the `sync_peers` read-then-write in `SyncSession.pull` (about line 209) becomes one atomic UPDATE.

## Scope
In scope:
- Per-page apply and per-page cursor on the receiving side of `SyncSession`.
- `SyncStore.apply(changes, last)`: on a page that is not the last, rows left without their parent are taken back out and returned as held changes instead of being dropped; on the last page orphan handling and `mergeSameNamed` run as today.
- Sender: full pull pages go table by table in `Tables.synced` order (parents first), each table by `seq`, starting at the receiver's stored progress for that table.
- Wire: two new optional fields with defaults, so an older peer still works (it ignores them): `Message.Pull.fullFrom: Map<String, Long> = emptyMap()` and `Message.Changes.fullTable: String? = null`. `SYNC_PROTOCOL` stays 4: an older sender simply sends the full pull from 0 and without `fullTable`, which only means it does not resume.
- A device setting that stores per-peer, per-table full-pull progress, cleared with the re-pull.
- `SyncDao.advanceCursor` (one UPDATE) replacing the `peers.peer(...)?.let { putPeer(copy(...)) }` read-then-write in `SyncSession.pull`.

Not in scope: the other bullets of #359 (plan 002.1); `SyncService.setAddress` keeps its read-then-write here (002.1 fixes it). No Room schema change: `DB_VERSION` stays 40.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncSession.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncTables.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncSelection.kt`
- `sharedLogic/src/commonMain/kotlin/sync/Wire.kt`
- `sharedLogic/src/commonMain/kotlin/sync/AdmittedPeers.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncSessionTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncStoreTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncSelectionTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`

## Steps
Work in the plan's worktree. Commit after each step with a Conventional Commits header (`fix(sync): ...`, `test(sync): ...`); run `./gradlew spotlessApply` before each commit. Only `why:` comments; KDoc on new public or internal API. No mocks: use the existing two-`Side` harness over `Pipe` in `SyncSessionTest` (`Pipe.relayFromA`/`relayFromB` can drop or cut frames; `Pipe.cut()` ends the connection) and real `testLibrary()` databases.

1. Tests first (red):
   - `SyncSessionTest.aDroppedConnectionResumesFromTheLastStoredPage`: side A has 10 subscriptions (`a.add(*ids(10))`), `SMALL_PAGE` is 3. Set `pipe.relayFromA` so that after it has passed the second `Message.Changes` frame it calls `pipe.cut()` and passes nothing more. After the session ends, B has exactly the 6 rows of the first two pages and `b.cursor()` equals the second page's `upTo`. Connect again over a new `Pipe`: B's `Message.Pull.after` (read from `pipe.fromB`) equals that cursor, and after `b.awaitCaughtUp()` B has all 10.
   - `SyncSessionTest.eachPageIsCommittedOnItsOwn`: with a relay that holds A's third page back (keep it in a `CompletableDeferred` and release it later), B's rows of pages 1 and 2 are readable from B's database (`b.subscriptions()`) before the third page is released. Await the state with an event, not a delay: wait on `b.library.db.subscriptions().observe...`/a `Flow.first { it.size == 6 }` (or Turbine `test { }`), whichever DAO flow exists.
   - `SyncSessionTest.aFullPullResumesPerTable`: B turns a type back on so it re-pulls from A (`Selection` with `refetch`/`refetchTypes` and the new `fullFrom`, or through `SyncSelection.setSyncs` as `SyncSelectionTest` does). Cut after the second full page; reconnect; the second `Message.Pull.fullFrom` carries the stored per-table seq, A's first full page of the second session starts after it, and B ends with every row.
   - `SyncSessionTest.aChildBeforeItsParentWaitsForTheNextPage`: a delta in `seq` order where a playlist entry comes on page 1 and its playlist (renamed later, so its log entry has a higher `seq`) on page 2. After the batch B has both, and if the connection is cut after page 1, B's stored cursor is below the entry's `seq` (so it is sent again).
   - `SyncStoreTest`: `apply(listOf(child), last = false)` where the parent row is missing returns the child in `Applied.held`, writes no row and no log entry for it, and the transaction commits; `apply(listOf(child), last = true)` drops it as today (`orphansRemoved = 1`, `held` empty).
   - `SyncSelectionTest`: the full-pull progress of a type is cleared when that type is cleared from `RefetchPref` (`Exchange.caughtUp`), when the peer is forgotten (`forget`), and reset when the type is turned back on again (`setSyncs(type, true)` after off).
2. `Wire.kt`: add `val fullFrom: Map<String, Long> = emptyMap()` as the last parameter of `Message.Pull` (KDoc: per table, the last `seq` of that table's full pull this side already stored; the sender starts each table after it) and `val fullTable: String? = null` as the last parameter of `Message.Changes` (KDoc: set on a full-pull page, the one table it carries). Keep `wireJson` as is (`encodeDefaults = true`, `ignoreUnknownKeys = true`). Update the KDoc of `Changes.more` ("further pages follow; each page is applied on its own").
3. `SyncTables.kt` (`SyncDao`): add
   `@Query("UPDATE sync_peers SET cursor = MAX(cursor, :cursor), lastSeenAtMillis = :at WHERE deviceId = :id") suspend fun advanceCursor(id: String, cursor: Long, at: Long)`.
   The existing `afterIn` already pages one table by `seq` when given a one-element list; reuse it for full pages.
4. `SyncStore.apply(changes: List<Change>, last: Boolean = true): Applied`:
   - Add `val held: List<Change> = emptyList()` as the last property of `Applied` (KDoc: changes whose row was left without its parent on a page that is not the last; not written, to be applied again with the next page).
   - When `last` is false: after the loop, run `PRAGMA foreign_key_check` on the touched tables (as `removeOrphans` does), delete each orphan row and its `sync_log` entry (the same unlogged removal `removeOrphans` does, with the triggers still quiet because `applying = 1`), and map each removed `(table, key)` back to the `Change` of this call with that table and normalised pk; return those as `held` and do not count them in `applied`. Do not run `mergeSameNamed` on a page that is not the last (a merge could delete a parent that a later page's children need).
   - When `last` is true: exactly today's behaviour (`removeOrphans`, then `mergeSameNamed`).
   - Update the KDoc of `apply` to describe both.
5. `SyncSelection.kt`:
   - New device pref next to `RefetchPref`: `internal val RefetchFromPref: Pref<Map<String, Map<String, Long>>> = Pref("device.sync.refetch.from", PrefScope.DEVICE, emptyMap(), encode, decode)` (per peer id, per table, the last stored `seq` of the full pull; JSON like `RefetchPref`, decode failure -> null like it). Add it to `AllPrefs` in `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt` next to `RefetchPref` (`PrefTest` checks every `Pref` of the module is listed there).
   - `Selection` gets `val fullFrom: Map<String, Long> = emptyMap()`; `current(peer)` fills it from `RefetchFromPref[peer]` restricted to `refetch` tables.
   - `Exchange` gets `suspend fun progressed(table: String, seq: Long)` that stores `max(old, seq)` for `(peer, table)` under `lock`; `caughtUp` also removes the progress entries of the tables of every type it clears; `forget(peer)` drops the peer's progress; `setSyncs(type, true)` (turning a type back on) removes that type's tables from every peer's progress before it writes `RefetchPref`.
6. `SyncSession`:
   - The `Pull` it sends carries `fullFrom = selection.fullFrom`.
   - `pull()`: replace the `pending` list with per-page handling. Keep `carried: List<Change>` (held changes from the previous page), `batchReceived: Long` (for `onIncoming`) and `batchClockAhead: Boolean`. For each `Changes` page: `taken = carried + m.changes.filter { it.table in selection.tables }`; if not empty, `val r = store.apply(taken, last = !m.more)`, `carried = r.held`, `batchClockAhead = batchClockAhead || r.clockAheadSeq != null`, `onApplied(tables of taken)`, `onCount(0, applied count)`. The cursor to store is `m.upTo`, lowered to `seq - 1` of the lowest of `r.clockAheadSeq` and the held changes' seqs when there are any; store it with `peers.advanceCursor(peerId, cursor, clock())` (MAX keeps it from going back). When `m.fullTable != null`, call the new `run` callback `onFullPage(table, seq)` with the page's last `seq` of that table, or (lowest held seq of that table) - 1 when it held some. When `!m.more`: `onClockAhead(batchClockAhead)` (only if anything was taken in the batch, as today), `onCaughtUp()`, then reset `carried`, `batchReceived`, `batchClockAhead`.
   - `push()`: the full round iterates `Tables.synced.map { it.name }.filter { it in full }` in that order; for each table, `from = asked.fullFrom[table] ?: 0`, page with `store.after(from, peerId, pageSize, setOf(table))`, send `Changes(page, more = true, upTo = after, remaining = <what is left of this table, the later full tables and the delta>, fullTable = table)`. `remaining` is for a progress bar; an estimate with `store.count` is fine.
   - Add `onFullPage: suspend (table: String, seq: Long) -> Unit = { _, _ -> }` to `run` and document it in the KDoc list; update the class KDoc ("applies each page of the peer's changes as it arrives and stores the cursor after it").
7. `AdmittedPeers.sync`: pass `onFullPage = { t, s -> exchange.progressed(t, s) }`.
8. Last commit: `fix(sync): ...` with body ending `Closes #358`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncSessionTest' --tests '*sync.SyncStoreTest' --tests '*sync.SyncSelectionTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.PrefTest' --tests '*library.PrefRoutingTest' --tests '*sync.WireTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm
grep -q 'fun advanceCursor' sharedLogic/src/commonMain/kotlin/sync/SyncTables.kt
```

## Risks
- Foreign keys are enforced and deferred inside `apply` (`PRAGMA defer_foreign_keys = ON`), so a page that commits with an orphan would fail at commit. That is why a non-last page takes orphans back out and holds them; do not skip that step.
- A held change keeps the cursor below it; if its parent never arrives (a table this side does not take, or a keep rule), it is dropped on the last page as today and the cursor moves past it on the next batch's last page.
- `onApplied` now runs per page; derived state (categories, links) recomputes more often. That is acceptable; if a test counts `onApplied` calls, it now counts pages.
- `HandoffTest`, `SyncServiceTest` and `TunnelTest` also run sessions; if one of them fails, check whether it counted batches. Do not add real-time waits; plan 004.2 later removes the remaining ones.
- `SyncSessionTest.kt` is edited again in wave 004 (plan 004.2); keep new tests on events (Turbine, `Channel.receive`, `Flow.first`) so that plan has nothing to rewrite in them.
