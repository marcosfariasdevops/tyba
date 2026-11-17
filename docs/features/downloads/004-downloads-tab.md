---
id: 004.1
title: Downloads tab under Library (Downloads and Archive sections, row actions, space used and cap)
wave: 004
depends_on: [003.1]
---

## Goal
Grill §3: a Downloads tab under Library, next to History, with two sections, "Downloads" (manual) and "Archive" (archive-as-you-go). Each row shows progress and offers pause/resume/cancel, delete and pin; the header shows the space used and the cap. Failed rows offer "Retry" (assumptions), MISSING rows "Download again" (grill §12), unavailable ones say "Download unavailable" (grill §1). Tapping a finished row plays it offline. The placeholder Downloads destination in the navigation bar goes away (the tab replaces it).

## Scope
In: `DownloadsPane.kt`, its strings, the fourth Library tab, removing the `Downloads` nav placeholder and its two strings.
Not in: menus that start downloads (004.2, 004.3), settings (004.4), the Android notification (004.5).

## Files
- `ui/src/commonMain/kotlin/DownloadsPane.kt`
- `ui/src/commonMain/composeResources/values/strings_downloads.xml`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/composeResources/values/strings.xml`

## Steps
Context (merged before this wave): `LocalPlayerUi.current.downloads` is the process's `DownloadManager` (`core/src/commonMain/kotlin/download/Manager.kt`: `downloads(): Flow<List<DownloadEntry>>`, `pause/resume/cancel/delete/setPinned(source, itemId, …)`, `UNAVAILABLE_ERROR`); `DownloadEntry` fields in `core/src/commonMain/kotlin/library/Entities.kt` (`kind`, `status`, `pinned`, `downloadedBytes`, `totalBytes`, `sizeBytes`, `error`); `DownloadEntry.toPlayItem()`; `archiveUsedBytes()` in `download/Rules.kt`; `archiveCapBytes()` in `download/DownloadSettings.kt`. Read `HistoryPane.kt` (row layout with thumbnail, menu) and `LibraryScreen.kt` and copy their style. Package `io.gitlab.marcosfariasdev.tyba.ui`; all text from compose resources (`io.gitlab.marcosfariasdev.tyba.ui.resources.*`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_downloads.xml` (keys prefixed `downloads_`, used only by `DownloadsPane.kt`): `downloads_header` = `Archive: %1$s of %2$s · Downloads: %3$s`, `downloads_section_manual` = `Downloads`, `downloads_section_archive` = `Archive`, `downloads_empty` = `Nothing downloaded yet.`, `downloads_section_empty` = `None`, `downloads_queued` = `Queued`, `downloads_progress` = `%1$s of %2$s`, `downloads_progress_unknown` = `%1$s`, `downloads_paused` = `Paused`, `downloads_failed` = `Failed: %1$s`, `downloads_unavailable` = `Download unavailable`, `downloads_missing` = `File missing`, `downloads_done` = `%1$s`, `downloads_pinned` = `Pinned`, `downloads_audio` = `Audio only`, and actions `downloads_pause` = `Pause`, `downloads_resume` = `Resume`, `downloads_cancel` = `Cancel`, `downloads_retry` = `Retry`, `downloads_again` = `Download again`, `downloads_delete` = `Delete`, `downloads_pin` = `Pin`, `downloads_unpin` = `Unpin`, `downloads_more` = `More`, `downloads_delete_title` = `Delete this download?`, `downloads_delete_body` = `The file is removed from this device.`, `downloads_delete_confirm` = `Delete`, `downloads_delete_dismiss` = `Keep`.
2. `DownloadsPane.kt`: `@Composable fun DownloadsPane(library: Library, onPlay: (PlayItem) -> Unit)`.
   - `val downloads = LocalPlayerUi.current.downloads`; `val rows by remember { downloads.downloads() }.collectAsState(emptyList())`; `val cap by library.archiveCapBytes().collectAsState(DEFAULT_ARCHIVE_CAP_BYTES)`.
   - Header line: `downloads_header` with `bytes(archiveUsedBytes(rows))`, `bytes(cap)`, `bytes(manual DONE sizes + pinned archive DONE sizes)`. `private fun bytes(b: Long): String` = `"%.1f GB".format(b / 1e9)` at or above 1 GB, else `"%.0f MB".format(b / 1e6)`.
   - `LazyColumn` with a section title per kind (`downloads_section_manual` for MANUAL, `downloads_section_archive` for ARCHIVE, `titleSmall` like History's day headers), each followed by its rows (newest first, as the DAO orders them) or `downloads_section_empty`. Both sections empty → `downloads_empty` centered.
   - Row (`ListItem`, key `"${source}/${itemId}"`): leading thumbnail box as in `HistoryRow` with a `LinearProgressIndicator` at the bottom while RUNNING/QUEUED (determinate `downloadedBytes / totalBytes` when `totalBytes` is known, else indeterminate while RUNNING); headline title (2 lines); supporting: creator, then a status line: QUEUED `downloads_queued`, RUNNING `downloads_progress`/`downloads_progress_unknown`, PAUSED `downloads_paused`, FAILED `downloads_unavailable` when `error == UNAVAILABLE_ERROR` else `downloads_failed` with the error, MISSING `downloads_missing`, DONE `downloads_done` with `bytes(sizeBytes)`; append `downloads_pinned` / `downloads_audio` when they apply.
   - Trailing: one primary `IconButton` by status (Icons from `material-icons-extended`, each with its string as content description): RUNNING/QUEUED → Pause (`Icons.Default.Pause`, `pause`); PAUSED → Resume (`PlayArrow`, `resume`); FAILED (not unavailable) → Retry (`Refresh`, `resume`); MISSING → Download again (`Download`, `resume`). Then a `MoreVert` menu: Cancel (not DONE/MISSING, `cancel`), Delete (DONE, MISSING, FAILED: opens the confirm dialog, then `delete`), Pin/Unpin (`setPinned`).
   - Click on a DONE row → `onPlay(entry.toPlayItem())` (the controller plays the local file).
   - All calls via `rememberCoroutineScope().launch { ... }`.
3. `LibraryScreen.kt`: add a fourth tab after History, `Tab(selected == 3, { selected = 3 }, text = { Text(stringResource(Res.string.library_tab_downloads)) })`, and route `3 -> DownloadsPane(library, onPlay)` (History stays `2`).
4. `strings.xml`: add `library_tab_downloads` = `Downloads`; remove `nav_downloads` and `placeholder_downloads`.
5. `App.kt`: remove the `Downloads` entry of `enum class Destination` and the now-unused `KeyboardArrowDown` import. Nothing else changes.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/DownloadsPane.kt ui/src/commonMain/kotlin/LibraryScreen.kt
! grep -n 'nav_downloads\|placeholder_downloads' ui/src/commonMain/kotlin/App.kt ui/src/commonMain/composeResources/values/strings.xml
grep -q 'DownloadsPane' ui/src/commonMain/kotlin/LibraryScreen.kt
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- No UI tests (PRD); the manual checklist (004.6) covers the tab.
- Wave 004 siblings own `FeedScreen.kt`, `HistoryPane.kt`, `QueuePanel.kt`, `PlayerScreen.kt`, `SubscriptionsPane.kt`, `SettingsScreen.kt` and their string files; do not touch them.
- Progress comes from DB writes throttled to 500 ms by the manager; the bar updates at that pace.
