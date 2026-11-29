---
id: 002.1
title: "Sync: session lifecycle (stop, removed devices, backoff, catch-up, replaced connections, peer row writes)"
wave: 002
depends_on: [001.1]
---

## Goal
Fix Forgejo issue #359 (the last commit message ends with `Closes #359`). All files are under `sharedLogic/src/commonMain/kotlin/sync/` unless named otherwise; line numbers are from `dev` before wave 001 and may have moved:
1. **Handlers outlive stop.** `SyncService.acceptLoop` (about line 454), `dialLoop` (about line 476) and `pair` (about line 353) launch connection handlers on the service-wide `scope`, not under the `running` job. `stop()` cancels `running` only, so a dial that finishes after `stop()` registers and syncs while sync is off.
2. **A device removed on another member stays here.** `SyncService.remove` (about lines 376-383) cleans up only when called on this device. When another member removes a device, the `sync_devices` row disappears here through sync, but its live session, its `sync_peers` row, its `LastSeenPref`/`PeerDetailsPref` entries and its `RefetchPref` (and, since plan 001.1, `RefetchFromPref`) entries stay. Worse, a rename or hello on a member that has not seen the removal yet writes the `sync_devices` row again (`AdmittedPeers.sync` about line 83 writes the name from the hello), and that newer write beats the removal's tombstone and re-admits the device everywhere.
3. **Backoff counts a dead session as a success.** `handleConnection` calls `backoff.succeeded` (about line 635) before the session runs; a peer that answers `Bye("not paired")` at once, or a batch that always throws, reconnects every 15 s, against ADR 0102.
4. **Catch-up waits for members that cannot answer.** `awaitCaughtUp` (about lines 293-299) waits its whole timeout for a member whose status shows a version mismatch or "not paired there".
5. **A replaced connection marks the peer disconnected.** `PeerRecords.disconnected` (about lines 331-342) sets `connected = false` in `_status` even when `current` is false, so the new connection that replaced it shows as disconnected.
6. **`sync_peers` read-then-write.** `SyncService.setAddress` (about lines 386-392) and `PeerRecords.connected`/`mismatched` read a `SyncPeer`, copy it and write it back, racing with the session's cursor update. (The session's own cursor write was made atomic by plan 001.1 with `SyncDao.advanceCursor`; check it is there and leave it.)

## Scope
In scope: the six bullets, with tests, a new synced table for removals (Room migration 40 -> 41) and amendments to ADR 0028 and ADR 0102.
Not in scope: the hello contents, TLS versions, unadmitted slots and tunnels per peer (plan 003.1, which builds on the cleanup function added here); synced extension rows (plan 003.2).

Database version: this plan bumps `DB_VERSION` from 40 to 41. No other plan of this batch changes the schema.

## Files
- `sharedLogic/src/commonMain/kotlin/sync/SyncService.kt`
- `sharedLogic/src/commonMain/kotlin/sync/AdmittedPeers.kt`
- `sharedLogic/src/commonMain/kotlin/sync/PeerRecords.kt`
- `sharedLogic/src/commonMain/kotlin/sync/PairingSession.kt`
- `sharedLogic/src/commonMain/kotlin/sync/DialBackoff.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncStore.kt`
- `sharedLogic/src/commonMain/kotlin/sync/SyncTables.kt`
- `sharedLogic/src/commonMain/kotlin/library/Tables.kt`
- `sharedLogic/src/commonMain/kotlin/library/Database.kt`
- `new: sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/41.json`
- `sharedLogic/src/commonTest/kotlin/library/MigrationTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncServiceTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/PeerRecordsTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/DialBackoffTest.kt`
- `sharedLogic/src/commonTest/kotlin/sync/SyncStoreTest.kt`
- `docs/adr/0028-device-sync.md`
- `docs/adr/0102-sync-on-battery.md`

## Steps
Commit per step (`fix(sync): ...`, `test(sync): ...`, `docs(adr): ...`); `./gradlew spotlessApply` before each commit. Only `why:` comments; KDoc on new public/internal API. No mocks. Tests never assert on elapsed time: inject the clock (`testLibrary(clock = { now })` with a test-owned `var now` or `AtomicLong`; `DialBackoff(clock = { now })`) and wait on events (`StateFlow.first { }`, Turbine), never on `delay`.

1. Tests first (red):
   - `PeerRecordsTest.aConnectionAReplacementSupersededDoesNotCloseTheNewOne`: today it asserts `status.connected == false` after `disconnected("p", current = false)`; that is the bug. Change it to assert `true` (the replacing connection is still up) and keep the other assertions.
   - `DialBackoffTest`: a new pure function in `DialBackoff.kt`, `internal fun sessionFailed(endedWithBye: Boolean, threw: Boolean, lastedMillis: Long): Boolean` = `(endedWithBye || threw) && lastedMillis < SHORT_SESSION_MILLIS` (new `internal const val SHORT_SESSION_MILLIS = 30_000L`): true for Bye after 1 s, true for an exception after 1 s, false for Bye after 31 s, false for a session that ended without Bye or exception (the connection simply closed).
   - `SyncServiceTest.aMemberThatSaysNotPairedIsBackedOff`: reuse the setup of `aStrangerGetsNothing` (the stranger believes it is in A's group, A does not). Once the stranger's status for A shows `NOT_PAIRED_THERE`, `stranger.sync.backoffDue(a.id())` (a new `internal fun backoffDue(id: String): Boolean = backoff.due(id)` on `SyncService`, for tests) is false while the stranger's injected clock has not moved, and true after the test moves its clock past `DIAL_BASE_MILLIS`.
   - `SyncServiceTest.catchUpDoesNotWaitForAMemberThatCannotAnswer`: same setup; `assertTrue(stranger.sync.awaitCaughtUp(60_000))` (with the bug it times out and returns false).
   - `SyncServiceTest.aDeviceRemovedElsewhereIsForgottenHere`: three nodes paired as in `aThirdDeviceJoinsTheWholeGroup`; A removes C. On B, wait (event: `b.sync.devices().first { list -> list.none { it.id == c } }`) until C's row is gone; then B's `status.value` has no entry for C, `b.library.db.sync().peer(c)` is null, `b.library.prefValue(RefetchPref)` and `PeerDetailsPref` have no entry for C. Then `c.sync.rename("Renamed")` and let C dial B and A (`c.sync.networkChanged()`); C's row never comes back on A or B: wait until C's status for B shows `NOT_PAIRED_THERE`, then assert `b.sync.devices().first()` still has no C.
   - `SyncServiceTest.nothingSyncsAfterStop`: pair A and B, wait until connected, `a.sync.stop()`, then `b.sync.networkChanged()` so B dials A at once; wait until B's status for A is not connected (event), then assert `a.sync.status.value.values.none { it.connected }` and `!a.sync.isRunning`.
   - `SyncStoreTest`: with a `sync_removed` row for id `x`, `apply` of a `sync_devices` upsert for `x` from a peer is rejected (`rejected == 1`, no row); a delete for `x` is still applied.
   - `MigrationTest.v40To41AddsSyncRemovals`: a v40 file (`fileAt(40)`) with a `sync_devices` row opens at 41, keeps the row, and `SyncDao.removals()` is empty.
2. Removal record (bullet 2):
   - `SyncTables.kt`: new entity `@Entity(tableName = "sync_removed") public data class SyncRemoval(@PrimaryKey val id: String, val removedAtMillis: Long)` with KDoc (a device removed from the group; synced, so every member refuses it until it is paired again). `SyncDao`: `observeRemovals(): Flow<List<SyncRemoval>>`, `suspend fun removals(): List<SyncRemoval>`, `suspend fun removed(id: String): SyncRemoval?`, `@Upsert suspend fun putRemoval(r: SyncRemoval)`, `@Query("DELETE FROM sync_removed WHERE id = :id") suspend fun deleteRemoval(id: String)`.
   - `Database.kt`: add `SyncRemoval::class` to `entities`, `DB_VERSION = 41`, `AutoMigration(from = 40, to = 41)`. Build once (`./gradlew :sharedLogic:compileKotlinJvm`) so Room writes `schemas/.../41.json`; commit it.
   - `Tables.kt`: add `Table("sync_removed", BackupRole.Left("the sync group; pairing rebuilds it"), SyncRole.Synced(null))` as the first entry of `Tables.all`, before `sync_devices`, so a batch applies a removal before any device row (`TableRegistryTest` holds `Tables` against the newest schema).
   - `SyncStore.accepts`: a `sync_devices` change that is not a delete is rejected when `sync_removed` has its id (read it with a prepared statement on the transaction's connection `c`, as `repoKey` does).
   - `SyncService.remove(deviceId)`: write `SyncRemoval(deviceId, library.clock())` and delete the device row in one writer transaction, then run the cleanup below.
   - `PairingSession` (successful pairing, about lines 99-104): `deleteRemoval(peer.id)` before `putDevice`, so pairing again with a removed device works and the deletion travels to the group.
3. Cleanup for removals from anywhere (bullet 2): a private `suspend fun forgetDevice(id: String)` in `SyncService` doing what `remove` does after the delete today: close and drop its session (`sessions.remove(id)?.close()`), `relayProxies.remove(id)?.close()`, `records.forget(id)`, `backoff.reset(id)`, `selection.forget(id)`. In `start()`'s running scope, collect `dao.observeDevices()` (ids only, `distinctUntilChanged`) and run `forgetDevice` for every id that was in the previous emission and is not in this one; also collect `dao.observeRemovals()` and, for a removal whose id still has a `sync_devices` row (it arrived before the row's tombstone), delete that row (`dao.deleteDevice`) and `forgetDevice`. Never act on this device's own id. Plan 003.1 adds closing the peer's tunnels to `forgetDevice`.
4. Handlers under `running` (bullet 1): keep a `runScope: CoroutineScope?` set in `start()` from the `running` job (for example `CoroutineScope(scope.coroutineContext + running)` built from the launched job, or launch every handler with `running.launch`-equivalent through a child scope), and launch the handlers of `acceptLoop`, `dialLoop` and `pair` on it, so `stop()`'s `cancelAndJoin` cancels and waits for them. `register` refuses (returns false) when `running?.isActive != true`.
5. Backoff (bullet 3): `AdmittedPeers.sync` returns the peer's Bye reason (`String?`, what `session.run` returns). In `handleConnection`, take `library.clock()` when the session starts; after `peers.sync` returns or throws, call `sessionFailed(endedWithBye = bye != null, threw = <an exception other than CancellationException>, lastedMillis = clock() - started)`; when true and `c.dialed`, `backoff.failed(c.peerId)`, else keep `backoff.succeeded` (move the `succeeded` call to after the session, or keep it before and let `failed` override it after; either way a short failing session leaves the member backed off).
6. Catch-up (bullet 4): a member counts as answered in `awaitCaughtUp` when `caughtUp`, `unreachable`, or its `problem` is `UPDATE_THIS`, `UPDATE_PEER` or `NOT_PAIRED_THERE`. Update the KDoc ("...or cannot exchange with this device").
7. Replaced connections (bullet 5): in `PeerRecords.disconnected`, update `_status` (and `_remote`'s `playing = false`) only when `current` is true.
8. Peer row writes (bullet 6): replace the read-copy-write of `SyncPeer` with single statements in `SyncDao`: `setAddress(id, address)` as `INSERT INTO sync_peers (deviceId, address, cursor) VALUES (:id, :address, 0) ON CONFLICT(deviceId) DO UPDATE SET address = excluded.address`; `connected` as an upsert that sets only `lastAddress` and `dbVersion`; `mismatched` as an UPDATE of `dbVersion`. Use `@Query` with these statements, or a `@Transaction` DAO method that reads and writes in one transaction; either is fine. Keep `SyncPeer`'s other columns untouched by each statement. Confirm `SyncSession` uses `advanceCursor` (plan 001.1).
9. ADRs (titles unchanged, so `docs/adr/README.md` needs no update):
   - `docs/adr/0028-device-sync.md`: append `## Amendment (2026-11-28): removals are recorded` with bullets: removing a device writes it to the synced `sync_removed` table and deletes its `sync_devices` row; a member refuses a `sync_devices` row for a removed id, so a rename or hello on a member that has not seen the removal cannot bring it back; a member that learns of a removal closes that device's connection and forgets what it stored about it; pairing with the device again clears the removal; database 41, so every device updates together.
   - `docs/adr/0102-sync-on-battery.md`: append `## Amendment (2026-11-28): a short failed session is a failed dial` with one bullet: a dialed session that ends in a `Bye` or an error within 30 s counts as a failed dial for the backoff; a member whose status shows a version mismatch or "not paired there" is not waited for by a catch-up.
10. Last commit body ends with `Closes #359`.

## Acceptance
```sh
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*sync.SyncServiceTest' --tests '*sync.PeerRecordsTest' --tests '*sync.DialBackoffTest' --tests '*sync.SyncStoreTest' --tests '*sync.AdmittedPeersTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.MigrationTest' --tests '*library.TableRegistryTest'
ANDROID_HOME=$HOME/.local/opt/android-sdk timeout 1200 flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:lintAndroidMain
test -f sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/41.json
grep -q 'DB_VERSION: Int = 41' sharedLogic/src/commonMain/kotlin/library/Database.kt
sh scripts/check/docs.sh
```

## Risks
- Peers sync only at the same `DB_VERSION` (ADR 0028), so every device must update; that is the normal cost of a schema change.
- The sync log of an existing group has no `sync_removed` rows, so a device removed before this version can still come back once; that is acceptable.
- `SyncServiceTest` runs real TLS on loopback with `dialEveryMillis = 100`; use `networkChanged()` / `catchUp` to make a node dial now and wait on status flows; do not add sleeps. Plan 004.2 later removes the remaining real-time waits in sync tests.
- `TableRegistryTest` and `Renumber.kt`'s `TABLES_AT_20` hold different schemas: add the new table only to `Tables`, not to `TABLES_AT_20`.
- If `Selection`/`SyncSelection.forget` from plan 001.1 is named differently on the branch, call whatever clears both refetch prefs for a peer.
