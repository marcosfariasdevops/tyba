---
id: 002.2
title: One action runner for the UI's busy/error launches, with one re-entry guard and one error text
wave: 002
depends_on: [001.3]
---

## Goal
About a dozen places in `ui/src/commonMain/kotlin/` hand-write `scope.launch { busy = true; try { … } catch (e: CancellationException) { throw e } catch (e: Exception) { error = … } finally { busy = false } }`, with uneven re-entry guards (some check `if (!busy)`, some set `busy` before the launch, some inside it, some not at all) and two error texts (`errorText()` from core, `Throwable.shortMessage()` in `PlaylistHeader.kt:95`). A small `ActionRunner` already exists in `ExtensionSettings.kt:67-92` (used by `ExtensionSettings.kt`, `ExtensionPage.kt`, `ManualInstall.kt`) but has no re-entry guard, and `busy` goes false when the first of two overlapping runs ends.

Deepen it into the one **action runner** for the UI (`ui/src/commonMain/kotlin/ActionRunner.kt`): busy, error, `run`, `runIfIdle`, cancellation never a failure, one error-text rule (`errorText()` from `core/.../extension/Call.kt:8`, optionally wrapped in a screen's own string), and an optional `report` for screens that show failures as a notice. Convert the hand-written copies listed below. It is UI policy and holds Compose state, so it stays in `ui` (grill decision 3).

## Scope
In scope (each conversion keeps the screen's visible behaviour except where listed under Behaviour changes):
- New `ActionRunner.kt`: `ActionRunner`, `rememberActionRunner` (moved out of `ExtensionSettings.kt` and extended).
- `ExtensionSettings.kt`: delete the old class and function (callers in `ExtensionSettings.kt`, `ExtensionPage.kt`, `ManualInstall.kt` keep compiling with the same names; `ExtensionPage.kt` and `ManualInstall.kt` need no edit unless the compiler says so).
- `DataSettings.kt`: `launchOp` (`:116-121`) and `open` (`:131-140`) on one runner with `report = { notices.show(it) }`; `AddFeedDialog`'s add (`:315-327`).
- `MihonImportScreen.kt`: the import button (`:110-134`).
- `RemotePlaylistScreen.kt`: `load(more)` (`:82-99`) and Save synced (`:125-136`).
- `TagScreen.kt`: `load(more)` (`:91-108`).
- `PlaylistsSection.kt`: `sync` (`:228-241`).
- `PlaylistImport.kt`: `add` (`:43-61`).
- `MediaLinkScreen.kt`: `refresh` (`:151-158`) and `EditMembersDialog`'s `run` (`:412-423`).
- `SeriesScreen.kt`: the `queue` launcher (`:192-205`; 001.3 reworked other parts of this file, find it by its `// why: the page's scope, not the sheet's` comment).
- `PlaylistHeader.kt`: delete `shortMessage()` once nothing calls it.
- New `ui/src/jvmTest/kotlin/ActionRunnerTest.kt`.

Not converted, on purpose (they are not "a user action with busy and error"): `reader/ReaderScreen.kt` (a `produceState` load and a lookup helper), `LinkedText.kt` (its guard is the URL being resolved and its failure notice carries an Open in browser action), `ExtensionSettings.kt`'s `LaunchedEffect(repos)` preview loop, `MihonImportScreen.kt`'s per-repo preview (it maps a failure to a `RepoCheck` value), `SeriesScreen.kt`'s `DownloadChaptersSheet` (`produceState` of a `Result`).

The runner's rules (read from the copies; this is the one policy):
1. `run(block)`: `busy` turns true at once (before the coroutine starts, as `MihonImportScreen` and `AddFeedDialog` do, so a second tap in the same frame sees it) and `error` clears; the block runs in the runner's scope; `busy` is false again when every run started has ended (a count, not a flag).
2. A `CancellationException` is rethrown, never shown, and still ends the run (busy drops).
3. Any other `Exception` becomes `describe(e)` (default `e.errorText()`); it goes to `report` when one is given, else into `error`.
4. `runIfIdle(block)`: does nothing while `busy` (the `if (!busy)` / `if (loading) return` guards of the copies).
5. `error` stays a settable property (screens clear it, and `PlaylistImport` sets its own "unknown link" text inside the block).

Behaviour changes (list them in the commit body):
1. `PlaylistsSection`, `RemotePlaylistScreen` (Save synced) and `PlaylistImport` show `errorText()` instead of `shortMessage()`: the first non-empty message along the cause chain instead of the first line of the top message. `shortMessage()` is deleted.
2. `DataSettings.launchOp` and `open` caught `Throwable`; the runner catches `Exception`, so an `Error` (out of memory, a linkage error) is no longer turned into a notice.
3. `ExtensionSettings`/`ExtensionPage`/`ManualInstall`: `busy` now stays true while any of two overlapping runs is still going (before, the first to end cleared it).
4. `MediaLinkScreen.refresh`: an exception from `refreshSubscription` (it returns its own errors, so only an unexpected one) is now caught into the runner's error (not shown) instead of escaping the screen's scope.
5. `RemotePlaylistScreen`: the load and the save each have their own runner; the page shows `loader.error ?: saver.error`, and starting a load no longer clears a save's error.

Not in scope: `PlaybackSession.kt`, `Controller.kt` (002.1 runs in parallel in core); every other file; `GLOSSARY.md`; `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `ui/src/commonMain/kotlin/ActionRunner.kt`
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/kotlin/MihonImportScreen.kt`
- `ui/src/commonMain/kotlin/RemotePlaylistScreen.kt`
- `ui/src/commonMain/kotlin/TagScreen.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`
- `ui/src/commonMain/kotlin/PlaylistImport.kt`
- `ui/src/commonMain/kotlin/MediaLinkScreen.kt`
- `ui/src/commonMain/kotlin/SeriesScreen.kt`
- `ui/src/commonMain/kotlin/PlaylistHeader.kt`
- `ui/src/jvmTest/kotlin/ActionRunnerTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #202` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read `ExtensionSettings.kt:60-95` and each site listed in Scope before changing it (line numbers are from before wave 001; 001.3 changed `SeriesScreen.kt`, so search for the code there).

2. `ActionRunner.kt` (package `io.gitlab.marcosfariasdev.tyba.ui`):
   ```kotlin
   /**
    * A user action that runs in the background (a save, an import, a page load): whether one runs, and the text of the last failure.
    * One rule for every screen: a cancellation is never a failure; any other exception becomes [describe]'s text, which goes to [report]
    * when given (a notice), else to [error].
    */
   internal class ActionRunner(
       private val scope: CoroutineScope,
       private val describe: suspend (Throwable) -> String = { it.errorText() },
       private val report: (suspend (String) -> Unit)? = null,
   ) {
       /** Some run started here has not ended. */
       val busy: Boolean
       var error: String?
       /** Runs [block]; [busy] at once, [error] cleared. */
       fun run(block: suspend () -> Unit): Job
       /** [run], unless one is still running: then nothing. */
       fun runIfIdle(block: suspend () -> Unit): Job?
   }

   @Composable
   internal fun rememberActionRunner(describe: suspend (Throwable) -> String = { it.errorText() }, report: (suspend (String) -> Unit)? = null): ActionRunner
   ```
   `busy` is backed by `mutableIntStateOf(0)` (`running > 0`); `run` increments it before `scope.launch`, decrements in `finally`. `error` by `mutableStateOf<String?>(null)`. `rememberActionRunner` uses `rememberCoroutineScope()` and `remember { … }`; `describe` and `report` are read through `rememberUpdatedState` so a recomposition's new lambdas are used. Delete the old `ActionRunner`/`rememberActionRunner` from `ExtensionSettings.kt` (and its now-unused imports). Run `flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm`; commit.

3. `ActionRunnerTest.kt` in `ui/src/jvmTest/kotlin/` (package `io.gitlab.marcosfariasdev.tyba.ui`). Plain tests, no Compose UI: `runBlocking`, `val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())` cancelled at the end, gates with `CompletableDeferred`, waits with `withTimeout(5_000) { while (cond) delay(10) }` (snapshot state is readable outside composition). Cases:
   - `busyAtOnceAndUntilTheBlockEnds`: `run { gate.await() }`: `busy` true right after `run` returns (before any suspension); complete the gate, join: `busy` false.
   - `aFailureBecomesTheErrorText`: `run { throw IllegalStateException("boom") }` joined: `error == "boom"`, `busy` false.
   - `describeWrapsTheText`: `ActionRunner(scope, describe = { "Failed: ${it.errorText()}" })`: error `"Failed: boom"`.
   - `reportTakesTheTextInsteadOfError`: with `report = { reported += it }`: `reported == listOf("boom")`, `error == null`.
   - `cancellationIsNotAFailure`: `val j = run { awaitCancellation() }; j.cancelAndJoin()`: `error == null`, `busy` false.
   - `aNewRunClearsTheLastError`: after a failure, `run { }` joined: `error == null`.
   - `runIfIdleIsIgnoredWhileBusy`: `run { gate.await() }`; `runIfIdle { called = true }` returns null and `called` stays false; after the gate, `runIfIdle` runs.
   - `overlappingRunsKeepBusyUntilTheLastEnds`: two gated runs; open the first: `busy` still true; open the second: false.
   - `theErrorCanBeSetInsideTheBlock`: `run { error = "unknown link" }` joined: `error == "unknown link"` (the `PlaylistImport` case).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*ActionRunnerTest*'`; commit.

4. Convert, one commit per file or two, running `flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm` after each:
   - `DataSettings.kt`: `val ops = rememberActionRunner(describe = { getString(Res.string.common_failed, it.errorText()) }, report = { notices.show(it) })`; `fun launchOp(block: suspend () -> String) { ops.run { notices.show(block()) } }` (drop the unused `errorKey` parameter after checking no caller passes it); `open = { file -> if (file != null) ops.run { show(library.openFile(file.name, file.readBytes()))?.let { notices.show(it) } } }`; every `busy` read becomes `ops.busy`. `AddFeedDialog`: `val add = rememberActionRunner()`; confirm `add.run { library.addRssFeed(url.trim()); onDismiss() }`; `busy` -> `add.busy`, `error` -> `add.error` (keep where it is shown and cleared).
   - `MihonImportScreen.kt`: `val importing = rememberActionRunner(describe = { getString(Res.string.common_failed, it.errorText()) })`; the button `val d = loaded ?: return@Button; importing.runIfIdle { … onDone(result, added) }`; `busy`/`error` reads -> `importing.busy`/`importing.error` (check every other reader of `busy` and `error` in the file, e.g. the close button and the error line).
   - `TagScreen.kt` and `RemotePlaylistScreen.kt` `load(more)`: `val loader = rememberActionRunner()`; `fun load(more: Boolean) { loader.runIfIdle { try { val page = …; items = …; cursor = page.nextCursor } finally { if (items == null) items = emptyList() } } }` (on success `items` is set, so the `finally` only acts on a failure, as the catch did); `loading` -> `loader.busy`, `error` -> `loader.error`. `RemotePlaylistScreen` Save synced: `val saver = rememberActionRunner()`; `saver.runIfIdle { library.addSyncedPlaylist(…) }`; `saving` -> `saver.busy`; where the page shows `error`, show `loader.error ?: saver.error`.
   - `PlaylistsSection.kt`: `val syncer = rememberActionRunner()` keyed like today's state (`remember(id)`: wrap with `key(id) { … }` or add an `id` key parameter if needed; today `syncing`/`syncError` are `remember(id)`); `sync = { syncer.runIfIdle { library.syncPlaylist(id) } }`; `syncing` -> `syncer.busy`, `syncError` -> `syncer.error`.
   - `PlaylistImport.kt`: `val adding = rememberActionRunner(describe = { getString(Res.string.playlists_import_failed, it.errorText()) })`; `add = { if (link.isNotBlank()) adding.runIfIdle { val found = library.resolvePlaylistLink(link); if (found == null) adding.error = getString(Res.string.playlists_import_unknown) else { onAdded(library.addSyncedPlaylist(found.first, found.second)); onDismiss() } } }`; `busy`/`error` -> `adding.busy`/`adding.error`.
   - `MediaLinkScreen.kt`: `val refresher = rememberActionRunner()`; `refresh = { val members = link?.followed.orEmpty(); refresher.runIfIdle { members.forEach { library.refreshSubscription(it.source, it.creatorId) } }; reload++ }`; `refreshing` -> `refresher.busy` (keep the `remember(route.id)` lifetime: wrap or key the runner by `route.id` as today's state is). `EditMembersDialog`: `val actions = rememberActionRunner()`; `run = { block -> actions.run(block) }` or replace its uses with `actions.run`; `error` -> `actions.error`.
   - `SeriesScreen.kt` `queue`: `val queuing = rememberActionRunner(describe = { getString(Res.string.series_download_failed, it.errorText()) }, report = { notices.show(it) })`; `queue = { start -> queuing.run { val n = start(); notices.show(if (n == 0) getString(Res.string.series_download_nothing) else getPluralString(Res.plurals.series_download_queued, n, n)) } }`. Keep the `// why:` above it (the page's scope outlives the sheet: `rememberActionRunner` is called in `SeriesScreen`, so it is).
   - `PlaylistHeader.kt`: delete `shortMessage()` (grep: no caller left).
   Remove imports nothing uses any more (`CancellationException`, `launch`, `errorText` where unused). Commit.

5. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*ActionRunnerTest*' --tests '*MihonImportScreenTest*' --tests '*MihonImportDraftTest*' --tests '*BackupDialogsTest*' --tests '*LayoutSectionsTest*' --tests '*PlaylistOriginTest*' --tests '*MediaLinkUiTest*' --tests '*TagChipsTest*' --tests '*PushedRoutesTest*' --tests '*ComicOwnVolumesTest*' --tests '*ComicVolumesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -rn 'shortMessage' ui/src/commonMain/kotlin
! grep -n 'class ActionRunner' ui/src/commonMain/kotlin/ExtensionSettings.kt
grep -q 'fun runIfIdle(' ui/src/commonMain/kotlin/ActionRunner.kt
test "$(grep -c 'catch (e: CancellationException)' ui/src/commonMain/kotlin/DataSettings.kt ui/src/commonMain/kotlin/TagScreen.kt ui/src/commonMain/kotlin/RemotePlaylistScreen.kt ui/src/commonMain/kotlin/PlaylistsSection.kt ui/src/commonMain/kotlin/PlaylistImport.kt ui/src/commonMain/kotlin/MediaLinkScreen.kt | awk -F: '{s+=$2} END {print s}')" = 0
```

## Risks
- State lifetimes: several copies keep `busy`/`error` in `remember(id)` or `remember(route.id)`; a runner remembered without that key would carry a busy flag or an error across a change of playlist or link. Keep the same keys (the `rememberActionRunner` call inside `key(id) { }`, or give `rememberActionRunner` a `vararg keys: Any?` passed to `remember`).
- `describe` uses `getString`, which suspends; it is called inside the runner's coroutine, so that is fine.
- `MihonImportScreen.kt`'s repo preview and `SeriesScreen.kt`'s `DownloadChaptersSheet` keep their own `catch (e: CancellationException)`; the last acceptance line does not cover those two files for that reason.
