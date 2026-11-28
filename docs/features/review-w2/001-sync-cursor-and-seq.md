---
id: 001.1
title: "Sync: hold the cursor before a clock-rejected change, never reuse a seq, clear a re-pull only when the peer sent it"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #357 (end the last commit message with `Closes #357`). Three bugs in device sync (ADR 0028, 0031), all in `sharedLogic/src/commonMain/kotlin/sync/`:
1. `SyncSession.pull` (about lines 192-205) stores `cursor = m.upTo` whatever `store.apply` did. `SyncStore.apply` (about line 174) rejects a change whose `ts > clock() + MAX_FUTURE_MILLIS` (the peer's clock is more than a day ahead); that change is then never asked for again.
2. Every new `seq` is `COALESCE(MAX(seq), 0) + 1` over `sync_log` (`SyncSchema.kt` `logRow`, about line 30; `SyncStore.apply`'s log insert, about line 220; `install`'s and `renumber`'s base). `SyncStore.prune` -> `SyncDao.dropTombstones` (and `removeOrphans`) can delete the entry holding the top `seq`, so the next change reuses that number and a peer whose cursor already equals it skips the change.
3. A peer with sync paused answers with `Selection.PAUSED` (no tables), so its push sends one empty final page; this side's `onCaughtUp` then runs `Exchange.caughtUp()` (the inner class of the selection in `SyncSelection.kt`) (`SyncSelection.kt`, about lines 98-110) and clears `RefetchPref` for that peer, so the full re-pull never happens.

## Scope
In scope:
- Cursor: hold it just before the lowest `seq` among the changes rejected for a future timestamp, and show "clock differs" for that peer in the Devices list and the tray (both use `peerProblem` in `DevicesSettings.kt`).
- A monotonic counter in `sync_state` that every new `seq` comes from; Room migration 38 -> 39 with its exported schema and a migration test.
- Clear a re-pulled type only when the peer's `Message.Pull.tables` (what the peer takes) covered all of that type's tables.

Not in scope: changes rejected for other reasons (bad key, constraint failure, not accepted) stay rejected for good, as now; the issue names only the clock case. No protocol (wire) change. `FakePeers` (`testing`) is the relay fake, not a sync peer: use the two-`Side` harness over `Pipe` in `SyncSessionTest` for session tests.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncSession.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncSchema.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncTables.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncSelection.kt`
- `sharedLogic/src/commonMain/kotlin/sync/AdmittedPeers.kt`
- `sharedLogic/src/commonMain/kotlin/sync/PeerRecords.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncService.kt`
- `sharedLogic/src/commonMain/kotlin/library/Database.kt`
- `new: sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/39.json`
- `sharedLogic/src/commonTest/kotlin/library/MigrationTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncSessionTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncStoreTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncSelectionTest.kt`
- `sharedUI/src/commonMain/kotlin/DevicesSettings.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_devices.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_devices.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_devices.xml`

## Steps
1. Tests first (red), each with an injected clock (`SyncStore(db, clock = { now })`, `SyncSession(..., clock = ...)`):
   - `SyncStoreTest`: `apply` of a batch whose second change (by seq) is more than `MAX_FUTURE_MILLIS` ahead reports that change's `seq` in the result (see step 2).
   - `SyncSessionTest`: side B's clock is 2 days ahead of A's; B edits a row; after the session A's stored cursor for B (`SyncDao.peer(B).cursor`) is below that change's seq, the row is not applied, and A's `PeerRecords`/status reports the clock problem. Then A's clock moves forward past the change, a new session runs, and the row arrives (the cursor was held, so B sends it again).
   - `SyncStoreTest`: log entries 1..3, the top one a tombstone older than the cutoff; `prune()` drops it; the next local change gets seq 4, not 3. Also after `renumber` and after `apply`.
   - `SyncSessionTest` or `SyncSelectionTest`: A has a re-pull pending for B (`setSyncs(type, true)` after it was off); B has sync paused (`SyncPausedPref` true); after the session `RefetchPref` still holds that type for B. With B not paused, it is cleared as before.
   - `MigrationTest.v38To39KeepsSyncState`: build a v38 file (the existing `fileAt(38)` helper) with a `sync_state` row and log entries up to seq 7; after opening, `SyncDao.state()` keeps device and clock, and the next logged change gets seq 8.
2. `SyncStore.apply`: while looping, record the lowest `ch.seq` among changes rejected by the `MAX_FUTURE_MILLIS` check. Add it to `Applied` as a new last property `val clockAheadSeq: Long? = null` (public data class; the default keeps other callers compiling) with a KDoc line.
3. `SyncSession.pull`: after `store.apply(taken)`, store `cursor = held?.let { minOf(m.upTo, it - 1) } ?: m.upTo` and never lower it below the stored cursor. Report through a new `run` callback `onClockAhead: (Boolean) -> Unit = {}` (true when the batch had a clock-rejected change, false otherwise). `taken` empty: no change to the clock state. Document the callback in `run`'s KDoc list.
4. `PeerRecords`/`SyncService`: add `PeerProblem.CLOCK_DIFFERS` with a KDoc line ("the peer's clock is more than a day ahead; its newer changes wait until the clocks agree"). `AdmittedPeers.sync` passes `onClockAhead = { records.clockAhead(peerId, it) }`; the new `PeerRecords.clockAhead(peer, on)` sets `problem = CLOCK_DIFFERS` on the peer's current `PeerStatus` (keep `connected`) or clears it when it is `CLOCK_DIFFERS` and `on` is false. `PeerOverview.state` already turns a problem into `PeerState.PROBLEM`.
5. `DevicesSettings.peerProblem`: `PeerProblem.CLOCK_DIFFERS -> stringResource(Res.string.devices_clock_differs)`. Add `devices_clock_differs` to the three `strings_devices.xml` files: en "Clock differs from this device; check the date and time", pt "Relógio diferente deste aparelho; confira a data e a hora", zh "时钟与本设备不一致；请检查日期和时间".
6. Counter: `SyncState` gets `val lastSeq: Long = 0` (KDoc: the highest `seq` ever given on this device; it never goes back, so a pruned entry's number is not reused). Bump `DB_VERSION` to 39 and add `AutoMigration(from = 38, to = 39)` to the `@Database` list in `Database.kt`. Build once (`:sharedLogic:compileKotlinJvm`) so Room exports `schemas/.../39.json`; commit it.
7. Every place that hands out a seq takes it from the counter, guarded by the log's own maximum so an existing database needs no data step: `UPDATE sync_state SET lastSeq = MAX(lastSeq, (SELECT COALESCE(MAX(seq), 0) FROM sync_log)) + 1 WHERE id = 0` then `(SELECT lastSeq FROM sync_state WHERE id = 0)`. In `SyncSchema.logRow` put the bump into the trigger body before the insert (next to `TICK`). In `SyncStore.apply` bump before each log insert. `install` (seeding with `?1 + ROW_NUMBER()`) and `renumber` read the base from the same expression and, after writing, set `lastSeq` to the new `MAX(seq)`. `lastSeq()`/`observeLastSeq()` may stay on `MAX(seq)` of the log.
8. Triggers: `triggerTag` hashes only the table's columns, so changed trigger SQL would never replace installed triggers (`CREATE TRIGGER IF NOT EXISTS`). Add a format constant (for example `private const val TRIGGER_FORMAT = 2`) to the hashed string, with a `why:` comment, so `start()` drops the old triggers and installs the new ones.
9. Refetch: `Exchange.caughtUp(peerTables: Set<String>)` clears only the types in `selection.refetchTypes` whose `type.tables` are all in `peerTables`; keep `cleared` true only once every refetch type was cleared. `AdmittedPeers.sync` remembers the peer's `Message.Pull` from `onPull` and passes its `tables.toSet()` (empty when no Pull came) to `exchange.caughtUp`.
10. `./gradlew spotlessApply`, commit per step. KDoc on every new public item; comments only `why:`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncSessionTest' --tests '*sync.SyncStoreTest' --tests '*sync.SyncSelectionTest' --tests '*library.MigrationTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*DevicesSettingsTest' --tests '*StringResourcesTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm :sharedUI:detekt :sharedUI:detektMainJvm :sharedUI:lintAndroidMain
test -f sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/39.json
grep -q 'DB_VERSION: Int = 39' sharedLogic/src/commonMain/kotlin/library/Database.kt
```

## Risks
- Peers sync only at the same `DB_VERSION` (ADR 0028), so every device must update; that is the normal cost of a schema change. Plan 002.1 (wave 002) bumps to 40 after this one; do not take 40 here.
- `PeerRecords.connected` writes a fresh `PeerStatus(true, ...)`, which clears the clock problem at each connection until the first batch sets it again; that is fine.
- A held cursor makes the peer resend from that seq at every connection while the clocks differ; the resent changes are skipped (not newer) except the clock-rejected ones, which stay rejected until the clock catches up.
- If `SyncSessionTest` sessions use real time, keep the clock injection on the store and session only; do not add waits on rows (docs/testing.md "Hunting a bug" 3).
