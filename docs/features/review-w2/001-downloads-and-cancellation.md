---
id: 001.5
title: "Downloads and cancellation: rethrow CancellationException, no pause race, a failed move rolls back, atomic refresh lease"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #374 (end the last commit message with `Closes #374`). In `sharedLogic/src/commonMain/kotlin/`:
1. `runCatching` around suspend calls swallows `CancellationException`: `library/Podcast.kt` `fetchText` (about line 111), `library/Library.kt` `storeWrites` loop (about line 83), `library/BackupTables.kt` extension restore (about lines 462-470, a cancelled restore keeps looping and records each extension as failed), and `library/Refresh.kt` around `deviceSync.catchUp` (about line 108).
2. `download/DownloadManager.kt` `process` (about lines 362-393) and `processChapter` (about lines 418-430) read the row (`dao.get`) and then `dao.upsert` a copy; a `pause()` between the two (its conditional `UPDATE ... WHERE status IN ('QUEUED','RUNNING')`) is overwritten with DONE, QUEUED or FAILED.
3. `DownloadManager.moveTo` (about lines 232-253): when `store.move` throws for one row, the rows before it already point at the new folder, the rest at the old one, and `store.choose(to)` never runs, so new downloads keep going to the old folder.
4. `library/Refresh.kt` `round` (about lines 113-120): the refresh lease is `get`, `leaseAllows`, then `put`, not atomic (low; two rounds on one device can both claim).

## Scope
In scope: the four items. Not in scope: the N+1 queries and observers of `DownloadManager` (plan 002.1, issue #373), the lease race across devices (sync latency decides that; ADR on the lease stays).

## Files
- `sharedLogic/src/commonMain/kotlin/library/Podcast.kt`
- `sharedLogic/src/commonMain/kotlin/library/Library.kt`
- `sharedLogic/src/commonMain/kotlin/library/BackupTables.kt`
- `sharedLogic/src/commonMain/kotlin/library/Refresh.kt`
- `sharedLogic/src/commonMain/kotlin/library/DownloadDao.kt`
- `sharedLogic/src/commonMain/kotlin/download/DownloadManager.kt`
- `sharedLogic/src/commonMain/kotlin/download/DownloadStore.kt`
- `sharedLogic/src/commonTest/kotlin/download/ManagerTest.kt`
- `sharedLogic/src/commonTest/kotlin/download/StoreTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/BackupTablesTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/PodcastTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/RefreshLeaseTest.kt`

## Steps
1. Tests first (red):
   - `BackupTablesTest` (or the restore test that drives extension restore): cancelling the restore job while the second of three extensions is being restored ends the job with `CancellationException` and records no "failed" outcome for the rest.
   - `PodcastTest`: cancelling a `podcastExtras` call while `fetchText` waits on a hanging fake HTTP engine cancels it (the job ends cancelled, not with null extras returned to a live caller).
   - `ManagerTest`: the new DAO writes refuse a row that is no longer RUNNING: put a row in PAUSED, call `completeIfRunning(...)` / `requeueIfRunning(...)` / `failIfRunning(...)` and assert 0 rows changed and the row stays PAUSED; with RUNNING they write as before.
   - `ManagerTest`/`StoreTest`: `moveTo` with two DONE rows where the second copy fails (make `File(target, <second file name>)` an existing non-empty directory so `copyTo` throws) leaves both rows and files in the old folder, the old folder still current, no stray copy in the target, and rethrows.
   - `RefreshLeaseTest`: two rounds started together on one library claim the lease once (the second is `leftToPeer` or waits); keep the existing lease tests.
2. Cancellation: replace each `runCatching` above with `try { ... } catch (e: CancellationException) { throw e } catch (@Suppress("TooGenericExceptionCaught") e: Exception) { ... }` and a `why:` comment, as `Call.kt` does. In `BackupTables.kt` keep the per-extension outcome for real failures. In `Library.kt` the store-write loop rethrows cancellation and still reports other failures to `CrashReports`.
3. DAO: add to `DownloadDao` conditional updates that return the changed row count, modelled on `pause`: `completeIfRunning(source, itemId, path, sizeBytes, completedAtMillis, detailJson, subtitlesJson)`, `completeChapterIfRunning(source, itemId, path, sizeBytes, pageCount, completedAtMillis)`, `requeueIfRunning(source, itemId, attempts, retryAtMillis)` and `failIfRunning(source, itemId, attempts, error)`, each `... WHERE source = :source AND itemId = :itemId AND status = 'RUNNING'` (look at the `DownloadEntry` columns and at what the current `copy(...)` calls set, and set exactly those). KDoc each. In `process`/`processChapter` use them instead of `get` + `upsert`; when the DONE update changes 0 rows, discard the artifact (`fetcher.discard(art)` / delete the chapter folder) as the existing `row.status != RUNNING` branch does. The UNAVAILABLE `FAILED` writes (about lines 348 and 405) use `failIfRunning` too.
4. `moveTo`: move every DONE row's files first while collecting the moved rows, without saving; if one move throws, move the already moved files back (or delete the copies when the originals still exist), save nothing and rethrow, with `store.choose` left on the old location. Only when all moved: save the rows, delete the old files, then `store.choose(to)`. `DownloadStore.move(e, target, save)` takes a `save` callback: collect the new entries in a list from that callback, then write them in one `useWriterConnection { it.immediateTransaction { ... } }` after the loop. `DownloadStore.move` deletes the old file and subtitles right after `save` (about lines 63-65): split it so the copy (`move` returning the new entry) and the deletion of the originals (a second function, called only after every row moved and was saved) are separate, and add a rollback that deletes the copies.
5. Lease: wrap `get`, `leaseAllows` and `put` in `lib.db.useWriterConnection { tx -> tx.immediateTransaction { ... } }` (the pattern of `Matches.kt` `rematchAll`), with `identity()` and the clock read before the transaction.
6. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*download.ManagerTest' --tests '*download.StoreTest' --tests '*download.SeriesManagerTest' --tests '*library.BackupTablesTest' --tests '*library.PodcastTest' --tests '*library.RefreshLeaseTest' --tests '*library.RefreshTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- Room KMP DAO calls inside `useWriterConnection { immediateTransaction { } }` run on that connection (the codebase already does this); a DAO call from another coroutine waits for it, which is the point.
- `downloads` is not a synced table, so the new UPDATE queries do not interact with sync triggers.
- Plan 002.1 edits `DownloadManager.kt`, `DownloadDao.kt` and `Library.kt` again in wave 002; keep the changes here to the lines the four items need.
- `moveChapter` in `DownloadStore.kt` moves a chapter folder; give it the same copy-then-delete split.
