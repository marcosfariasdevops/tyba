# audit-fixes: grill

Source: ponytail-audit of tyba at 9b89ef1 (2026-11-17). Each item lists the defect, where, and the agreed fix. No grill round: the audit already fixed scope; defaults below are assumptions the planner applies.

## Items

1. **Restore can make the app delete/move any file.** `core/src/commonMain/kotlin/library/Backup.kt:150-157` restores `DownloadEntry.path` and `subtitlesJson` paths unchecked; `download/Manager.kt` `deleteFiles` (L134-139), `moveTo` (L146-161) and archive eviction (L233, via `delete`) then delete or move those files. Fix: in `DownloadManager`, only delete/move a file whose canonical path is inside one of `host.locations()` (files outside are left alone; the row is still removed). Test in `ManagerTest`: a DONE ARCHIVE row whose path is a temp file outside the locations; `delete()` removes the row but the file still exists.
2. **Two loads at once in PlayerController.** `core/src/commonMain/kotlin/player/Controller.kt`: `open()` (L93-96) cancels `loadJob`, but `next()` (L214-216), `previous()` (L218-223) and `onEvent(Ended/NextRequested/PreviousRequested)` (L250-262) call `play()`/`start()` directly, so an older load can finish last and play the wrong item. Fix: every load goes through one path that cancels the previous `loadJob` and launches the new one (keep `next()`/`previous()` public API usable from UI `scope.launch { controller.next() }`). Test in `ControllerTest`: slow fake extension/resolve for item B, `next()` then `open(C)`, assert C is what is playing and nowPlaying.item == C.
3. **Repos over plain http.** `core/src/commonMain/kotlin/extension/Repos.kt` `normalizeRepoUrl` (L23) accepts `http://`, so a MITM can pin its key on first use. Fix: reject `http` unless host is `localhost` or `127.0.0.1`. Test in `ReposTest`.
4. **Update dropping `userDomains` bricks the extension.** `extension/Runtime.kt:102` `load()` throws via `requireGrantable` for each stored grant when the manifest has `userDomains = false` (after an update, or grants restored from a backup). Fix: `Library.openRuntime` (Repos.kt:116) passes grants only when `manifest.userDomains` is true. Test in `ReposTest`.
5. **No time limit on extension calls.** `extension/Runtime.kt:85-90` `call()`; a promise that never resolves hangs `refresh()` forever. Fix: `withTimeout(30_000)` around the evaluate in `call()` (timeout surfaces as `ExtensionRejected("<id>.<fn> timed out")`). Test in `RuntimeTest` with an extension returning `new Promise(() => {})` and an injectable/smaller timeout.
6. **Archive cap exceeded by one file.** `download/Manager.kt:231-234` evicts before download with `incomingBytes = 0`. Fix: also run the same eviction after an ARCHIVE row is upserted DONE (the new file is newest, so it is evicted last). Test in `ManagerTest`.
7. **State rule in two places.** `download/Rules.kt:17-18` `DownloadEvent.START`/`SUCCEED` are used only in tests; Manager sets RUNNING/DONE directly. Fix: delete both events and their rows in `RulesTest`.
8. **Unused DAO method.** `library/DownloadDao.kt:15` `insertIgnore` is never called. Delete.
9. **Stale full-row upserts.** `download/Manager.kt` `pause()` (L105-109) and `setPinned()` (L141-143) read a row and upsert it whole, so a finish in between is overwritten (PAUSED with path null). Fix: targeted DAO `@Query` updates (`UPDATE downloads SET status='PAUSED' WHERE source=? AND itemId=? AND status IN ('QUEUED','RUNNING')`; `UPDATE downloads SET pinned=? WHERE ...`).
10. **Double read per feed change.** `download/Manager.kt:175` collects `feed().observe()` but `queueAlwaysArchive()` (L306-310) re-reads the feed table. Fix: pass the emitted list in.

## Assumptions

- Timeout value 30 s (item 5), applied per call; no QuickJS interrupt handler work in this batch.
- Item 1 guards file operations only; restore still accepts repos and grants from the backup (out of scope).
- Item 3 keeps http for localhost/127.0.0.1 only, for local dev repos.
- Item 7: delete the events rather than routing Manager through `nextStatus`.
- Items 1, 6, 9, 10 all touch `download/Manager.kt`: put them in one feature (or sequential waves) to avoid sibling overlap. Items 3 and 4 both touch `extension/Repos.kt`: same.
- Gate: `sh scripts/check.sh` (runs `./gradlew check`; needs `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` in worktrees). Narrower per-feature acceptance: `./gradlew :core:jvmTest --tests '<Class>'`.
