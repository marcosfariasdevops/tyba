---
id: 001.3
title: Split DownloadManager into queue, artifact fetch and download store; row actions in Rules
wave: 001
depends_on: []
---

## Goal
`download/Manager.kt` (335 lines) does three jobs. Split it: the manager keeps the queue and the rows; a new artifact-fetch module turns a chosen download into files; a new download-store module owns where files live (managed-path containment, move, delete, the chosen location). The actions a Downloads row offers become a pure function in `Rules.kt`, so the UI only maps them to strings and icons.

## Scope
In scope:
- New `download/Artifact.kt` and `download/Store.kt`; `Manager.kt` delegates to them.
- The download location setting in `Manager.kt` (`currentLocation`, `moveTo`, today raw `db.settings()` calls at lines ~72 and ~167) moves into the store and goes through the existing `DownloadLocationPref` (`prefValue` / `set`). This item owns those lines (sibling 002.1 does not touch `Manager.kt`). Stored key and value unchanged.
- `Rules.kt`: row actions, kept bytes, and `nextStatus` refusing RESUME for an unavailable FAILED row (grill answer 4).
- `ui/src/commonMain/kotlin/DownloadsSection.kt` maps the actions.

Invariants:
- `DownloadManager`'s public API and constructor stay the same (Android `AndroidDownloads.kt`, desktop `UiShots.kt`, `ui` tests and `ManagerTest` construct it; `resolve` stays an internal constructor parameter).
- Files, names (`fileBase`), temp names (`.part`, `.video.part`, `.audio.part`, `.<lang>.sub.part`), subtitle conversion and fallback naming, eviction and retry behave as today.
- Keep the failure text line (`t.message ?: t::class.simpleName`) as is: the shared `errorText()` arrives with sibling 001.1 the same wave.

Not in scope: `DownloadSettings.kt` (002.1 owns it), `Fetch.kt` (`fetchTo` is reused unchanged), the `MediaEntry` signature (001.4 changes it; `DownloadsSection` keeps passing only `progress`, `indeterminate`, `status`, `statusColor`, `actions`, `primary`, `queueActions`, `downloadActions`, which 001.4 keeps).

## Files
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonMain/kotlin/download/Artifact.kt` (new)
- `core/src/commonMain/kotlin/download/Store.kt` (new)
- `core/src/commonMain/kotlin/download/Rules.kt`
- `core/src/commonTest/kotlin/download/ArtifactTest.kt` (new)
- `core/src/commonTest/kotlin/download/StoreTest.kt` (new)
- `core/src/commonTest/kotlin/download/RulesTest.kt`
- `core/src/commonTest/kotlin/download/ManagerTest.kt` (only if a moved private needs a new path)
- `ui/src/commonMain/kotlin/DownloadsSection.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `Rules.kt` (pure, no I/O):
   - Move `UNAVAILABLE_ERROR` here from `Manager.kt` (same package, same name: imports elsewhere keep working).
   - `nextStatus(status, event, attempts = 0, error: String? = null)`: RESUME returns null for `FAILED` when `error == UNAVAILABLE_ERROR`; everything else unchanged.
   - ```kotlin
     public enum class DownloadAction { PAUSE, RESUME, RETRY, DOWNLOAD_AGAIN, CANCEL, DELETE, PIN, UNPIN }
     /** [primary]: the row's main button, or null; [menu]: the rest, in display order. */
     public data class RowActions(val primary: DownloadAction?, val menu: List<DownloadAction>)
     public fun rowActions(e: DownloadEntry): RowActions
     /** Finished files that never count against the archive cap: manual, or pinned. */
     public fun keptBytes(entries: List<DownloadEntry>): Long
     ```
     Rules, copied from `DownloadsSection.kt` today: primary = PAUSE when RUNNING or QUEUED; RESUME when PAUSED; RETRY when FAILED and `nextStatus(..., RESUME, error = e.error) != null`; DOWNLOAD_AGAIN when MISSING; else null. Menu = CANCEL when not DONE and not MISSING; DELETE when DONE, FAILED or MISSING; then PIN or UNPIN. `keptBytes` = sum of `sizeBytes` over DONE rows that are MANUAL or pinned (place it next to `archiveUsedBytes`).
3. `Store.kt`:
   ```kotlin
   /** Where downloads live. Never deletes or moves a file outside every download location (a restored backup can carry any path). */
   internal class DownloadStore(private val library: Library, private val host: DownloadHost) {
       fun locations(): List<DownloadLocation>
       /** The chosen location ([DownloadLocationPref]), else the first. */
       suspend fun current(): DownloadLocation
       suspend fun choose(to: DownloadLocation)            // library.set(DownloadLocationPref, to.path)
       fun managed(path: String): Boolean
       /** The row's file and subtitle sidecars when managed, and the temp files of [base] in [dir]. */
       fun deleteFiles(e: DownloadEntry, base: String, dir: File)
       /** Copies a DONE row's managed file and managed sidecars into [target], calls [save] with the updated row, then deletes the old copies. False when there is no managed file to move. */
       suspend fun move(e: DownloadEntry, target: File, save: suspend (DownloadEntry) -> Unit): Boolean
   }
   ```
   Move `managed`, `deleteFiles` and the copy loop of `moveTo` here unchanged in behaviour.
4. `Artifact.kt`:
   ```kotlin
   /** What a finished fetch wrote: the media file and the subtitles kept (urls are local paths). */
   internal data class Artifact(val file: File, val subtitles: List<Subtitle>)

   internal class ArtifactFetcher(private val http: HttpClient, private val host: DownloadHost) {
       /** Writes [choice] of [streams] into [dir] as `<base>.<ext>`: fetches into `<base>.part` (resuming), or video+audio parts then mux, or the manifest; then the subtitles picked for [language] (converted, else kept with a fallback suffix); then renames the part. [choice] is never Unavailable. */
       suspend fun fetch(choice: DownloadChoice, streams: Streams, audioOnly: Boolean, dir: File, base: String, language: String, onProgress: (done: Long, total: Long?) -> Unit): Artifact
       /** Deletes what [fetch] wrote (the row was cancelled meanwhile). */
       fun discard(a: Artifact)
   }
   internal fun fileBase(e: DownloadEntry): String
   ```
   Move the body of `process` from "val part = File(dir, "$base.part")" to the `.part` rename (including the `// shortcut: a 10 MiB cap` comment), and `fileBase`, here. The 500 ms progress throttle and the DAO write stay in the manager (it passes `onProgress`).
5. `Manager.kt`: build `private val store = DownloadStore(library, host)` and `private val fetcher = ArtifactFetcher(http, host)`; `locations()`, `currentLocation()`, `remove`, `moveTo`, `process` delegate. `process` keeps: resolve, `chooseDownload`, the Unavailable row, eviction, the RUNNING re-check after fetch (`fetcher.discard` when the row is gone or not RUNNING), the DONE upsert, the failure/retry upsert. `resume` passes `error = e.error` to `nextStatus`. Remove the now-unused `Setting` import and `db.settings()` use.
6. `DownloadsSection.kt`: replace the inline `kept` computation with `keptBytes(rows)` and the `actions` / `primary` `when`s with `rowActions(e)` mapped by one local function `DownloadAction -> ItemAction` (same strings and icons as today: PAUSE `downloads_pause`/Pause, RESUME `downloads_resume`/PlayArrow, RETRY `downloads_retry`/Refresh, DOWNLOAD_AGAIN `downloads_again`/Download, CANCEL `common_cancel`/Close, DELETE `common_delete`/Delete (opens the confirm dialog), PIN `downloads_pin`/PushPin, UNPIN `downloads_unpin`/Outlined.PushPin). Status text and colours stay in the UI.
7. Tests:
   - `RulesTest.kt`: `rowActionsTable` with one row per (status, error, pinned) case: QUEUED, RUNNING, PAUSED, DONE, DONE pinned, FAILED with an error, FAILED with `UNAVAILABLE_ERROR` (primary null, menu DELETE + PIN), MISSING; `nextStatus(FAILED, RESUME, error = UNAVAILABLE_ERROR) == null` and with another error `== QUEUED`; `keptBytes` counts manual DONE and pinned archive DONE, not unpinned archive, not unfinished.
   - `ArtifactTest.kt` (temp dir, `HttpClient(MockEngine { ... })` like `FetchTest`, `FakeHost` from `download/FakeHost.kt`): single stream -> `<base>.<ext>` with the body bytes, no `.part` left; separate video+audio -> `FakeHost.mux` called, one `<base>.<muxExtension>`; a subtitle `forEngine` converts is written as `<base>.<lang>.<format extension>` (pick the input from `SubtitleConvertTest`), one it cannot convert is kept under its URL's suffix; a subtitle URL without a usable suffix gets `vtt`; an HTTP error on a subtitle drops that subtitle only; `discard` deletes file and subtitles.
   - `StoreTest.kt` (temp dir, `FakeHost`): `managed` true inside location `a`, false for `/tmp/elsewhere` and for `a/../outside`; `deleteFiles` on a row whose path and subtitle paths are outside every location leaves those files; `move` copies a managed file to the target, calls `save` with the new path, deletes the old; `current()` falls back to the first location and follows `choose`.
   - `ManagerTest.kt` must stay green unchanged; fix only imports if a symbol moved.
8. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*RulesTest*' --tests '*ArtifactTest*' --tests '*StoreTest*' --tests '*ManagerTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f core/src/commonMain/kotlin/download/Artifact.kt
test -f core/src/commonMain/kotlin/download/Store.kt
! grep -n 'settings()' core/src/commonMain/kotlin/download/Manager.kt
grep -q 'fun rowActions' core/src/commonMain/kotlin/download/Rules.kt
grep -q 'rowActions(' ui/src/commonMain/kotlin/DownloadsSection.kt
grep -q 'keptBytes(' ui/src/commonMain/kotlin/DownloadsSection.kt
```

## Risks
- `download()` calls `resume()` for a FAILED row; with the stricter rule an unavailable item cannot be re-queued from a menu's "Download" either. That is grill answer 4.
- `DownloadLocationPref` is an optional string pref: `set(DownloadLocationPref, to.path)` writes the same key and value as before (a path is never null).
- Keep `scope.launch { dao.setProgress(...) }` in the manager: the artifact module must stay free of the DAO so its test needs no database.
