---
id: 001.1
title: Downloads hardening - path guard, archive cap after download, targeted updates, dead code
wave: 001
depends_on: []
---

## Goal
Fix audit items 1, 6, 7, 8, 9, 10 (`grill.md`) in the download manager: never delete or move a file outside the download locations, keep the archive under its cap after a download, stop full-row upserts racing a finish, drop unused rules/DAO code, and stop re-reading the feed table.

## Scope
In: `DownloadManager`, `DownloadDao`, `Rules.kt` and their tests.
Not in: `library/Backup.kt` (restore keeps accepting paths; the guard lives in the manager), `player/`, `extension/`, UI. Public API of `DownloadManager` stays as is.

## Files
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonMain/kotlin/download/Rules.kt`
- `core/src/commonMain/kotlin/library/DownloadDao.kt`
- `core/src/commonTest/kotlin/download/ManagerTest.kt`
- `core/src/commonTest/kotlin/download/RulesTest.kt`

## Steps
Context: read `Manager.kt`, `Rules.kt`, `DownloadDao.kt`, `ManagerTest.kt` (the `Env` helper: in-memory Room, `FakeHost` with locations `dir/a` and `dir/b`, `bodies` map served by the mock HTTP client, `runNext()` drives one download inline) and `RulesTest.kt`. Package `io.gitlab.marcosfariasdev.tyba.core.download`, explicit `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. Path guard (item 1). In `DownloadManager` add
   ```kotlin
   /** True when [path] lies inside one of the download locations; a restored backup can carry any path, and we must not delete or move files we did not write. */
   private fun managed(path: String): Boolean {
       val f = File(path).canonicalFile.toPath()
       return host.locations().any { f.startsWith(File(it.path).canonicalFile.toPath()) }
   }
   ```
   - `deleteFiles()`: delete `e.path` and each subtitle `url` only when `managed(...)`. Temp files (built from `dir`) stay as is.
   - `moveTo()`: `val old = e.path?.takeIf(::managed)?.let(::File)?.takeIf { it.exists() } ?: continue`; a subtitle whose url is not `managed` is kept unchanged (not copied, not deleted).
   - Eviction and `delete()` go through `deleteFiles()`, so the row is still removed and the outside file is left alone.
   Test `ManagerTest.deleteLeavesOutsideFile`: `val f = Files.createTempFile("outside", ".mp4").toFile()` (outside `t.dir`); upsert `item("1").toDownloadEntry(DownloadKind.ARCHIVE, false, null, 1).copy(status = DONE, path = f.path, sizeBytes = 1, subtitlesJson = encodeSubtitles(listOf(Subtitle(f.path, "en"))))`; `t.m.delete("ext", "1")` → row gone, `f.exists()`. Also `moveTo(t.m.locations()[1])` on such a row leaves `f` in place and the row path unchanged (same test or a second one).
2. Archive cap after download (item 6). Extract the eviction in `process()` into `private suspend fun evictArchive(skip: String? = null)` (history map + `evictionPlan(dao.list().filter { it.key != skip }, watched, library.archiveCapBytes().first())` + `delete()` each). Call `evictArchive()` before the download as today, and `evictArchive(skip = e.key)` right after the DONE upsert when `e.kind == ARCHIVE`. `skip` keeps the file just written (it is newest anyway) and avoids `delete()` cancelling the running job from inside itself.
   Test `ManagerTest.evictsAfterDownload`: `setArchiveCapBytes(100)`; one DONE ARCHIVE row "old" of 60 B with a real file in `dir/a` (copy the `put` helper from `eviction()`); `t.bodies["https://m/v.mp4"] = ByteArray(60)`; `archive(item("new"), null, false)`; `runNext()` → "old" row and file gone, "new" DONE and its file exists. Existing `eviction()` must still pass.
3. Targeted updates (item 9). In `DownloadDao` add
   ```kotlin
   @Query("UPDATE downloads SET status = 'PAUSED' WHERE source = :source AND itemId = :itemId AND status IN ('QUEUED', 'RUNNING')")
   public suspend fun pause(source: String, itemId: String): Int
   @Query("UPDATE downloads SET pinned = :pinned WHERE source = :source AND itemId = :itemId")
   public suspend fun setPinned(source: String, itemId: String, pinned: Boolean)
   ```
   (Room stores enums by name.) `DownloadManager.pause()`: `if (dao.pause(source, itemId) == 0) return`, then cancel the job as today. `setPinned()`: `dao.setPinned(source, itemId, pinned)`.
   Test `ManagerTest.pauseDoneIsNoop`: download + `runNext()` → DONE; `pause()` → still DONE with the same `path`. `setPinned(..., true)` → `row.pinned`, path unchanged.
4. Unused code (items 7, 8). Delete `DownloadEvent.START` and `SUCCEED` and their `when` branches in `Rules.kt`; in `RulesTest.transitionTable` delete the two table rows and the `assertNull(nextStatus(PAUSED, DownloadEvent.START))` line. Delete `insertIgnore` from `DownloadDao` (and the `OnConflictStrategy`/`Insert` imports only if now unused: `insertAll` still uses them).
5. Feed read once (item 10). `internal suspend fun queueAlwaysArchive(feed: List<FeedItem>)` uses `feed` instead of `library.db.feed().observe().first()`; `start()` collects `library.db.feed().observe().collect { queueAlwaysArchive(it) }`. Update `ManagerTest.alwaysArchive` to `t.m.queueAlwaysArchive(t.lib.db.feed().observe().first())` (import `kotlinx.coroutines.flow.first`).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ManagerTest*' --tests '*RulesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- `/tmp` may be a symlink on some systems: compare canonical paths on both sides (as above), never raw strings.
- A single archive file bigger than the cap is never evicted by the post-download pass (`skip`); the next archive download evicts it. Acceptable.
- `pause()` racing a finish: the targeted update only matches QUEUED/RUNNING, so a DONE row stays DONE; `process()` already re-reads the row and drops the file when it is no longer RUNNING.
