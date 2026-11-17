---
id: 003.4
title: UI - Settings import, OPML export, backup/restore, auto-backup folder
wave: 003
depends_on: [002.1, 002.3, 002.4, 002.6]
---

## Goal
The data part of Settings: import a file (OPML, Takeout CSV, FreeTube, NewPipe), export OPML, back up now, restore with confirmation, choose/clear an auto-backup folder, and run the periodic auto-backup while the app is open (grill §7, PRD backup).

## Scope
In: `DataSettings.kt` (replace both 002.6 stubs `DataSettings(library)` and `AutoBackupEffect(library)`, same signatures) and its strings file.
Not in: background auto-backup when the app is closed (WorkManager later), pruning old backup files, UI tests.

## Files
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_data.xml`

## Steps
Context: `:ui` package `io.gitlab.marcosfariasdev.tyba.ui`; `DataSettings` is placed by `SettingsScreen` inside a vertically scrolling `Column`, so use plain `Column`s, no lazy lists. Every user-visible string in `strings_data.xml` with keys prefixed `data_`. Core (`io.gitlab.marcosfariasdev.tyba.core.library`): `importOpml(xml)`, `exportOpml()` (002.1); `importTakeout(csv)`, `importFreeTube(text)`, `importNewPipe(bytes)` (002.3); all imports return `ImportResult(added, existing, groups, skipped)`; `exportBackup(): ByteArray`, `restoreBackup(bytes)` (throws `BackupRejected`), `backupFileName(now)`, `autoBackupIfDue(write)`, `AUTO_BACKUP_FOLDER`, `AUTO_BACKUP_LAST` (002.4); `db.settings().get/put/delete/observe(key)`, `Setting(key, value)`, `library.clock`. Files via FileKit 0.17.0 (dependency added in 001.1; XDG portal on Linux, SAF on Android, no init needed): `rememberFilePickerLauncher(type = FileKitType.File(setOf(...))) { file: PlatformFile? -> }`, `rememberFileSaverLauncher { file: PlatformFile? -> }` with `.launch(suggestedName, extension)`, `rememberDirectoryPickerLauncher { dir: PlatformFile? -> }` (package `io.github.vinceglb.filekit.dialogs.compose`); `file.readBytes()`, `file.readString()`, `file.write(bytes)`, `file.writeString(text)`, `file.name`, `dir / "name"` (`io.github.vinceglb.filekit.*`, suspend where IO); persist a folder across launches with `dir.bookmarkData().bytes` and restore with `PlatformFile.fromBookmarkData(BookmarkData(bytes))`. Base64 via `kotlin.io.encoding.Base64`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. `DataSettings(library)`: a section title "Library data" and these rows (`ListItem` or `TextButton`s), each with a busy indicator and a result/error line (`Text` under the section; errors show the exception message after a localized prefix):
   - **Import subscriptions**: file picker (no extension filter, so `.db`/`.zip` from other apps are selectable). Dispatch by lowercase file name: `.opml`/`.xml` -> `importOpml(readString)`; `.csv` -> `importTakeout`; `.zip` -> `importNewPipe(readBytes)`; `.json` -> `importNewPipe(readBytes)` when the text contains `"app_version"`, else `importFreeTube`; `.db` -> `importFreeTube`; anything else -> error "Unknown file type". Show "Added %1$d, already subscribed %2$d, groups %3$d, skipped %4$d".
   - **Export OPML**: saver `launch("tyba-subscriptions", "opml")` -> `writeString(exportOpml())`.
   - **Back up now**: saver `launch(suggestedName = backupFileName(library.clock()).removeSuffix(".gz"), extension = "gz")` -> `write(exportBackup())`.
   - **Restore**: picker -> confirm `AlertDialog` ("Restoring replaces your subscriptions, groups and settings") -> `restoreBackup(readBytes())`.
   - **Auto-backup folder**: shows the chosen folder name or "Off"; "Choose folder" -> directory picker -> store `Base64.encode(dir.bookmarkData().bytes)` under `AUTO_BACKUP_FOLDER`; "Turn off" -> delete the key. Show last auto-backup time from `AUTO_BACKUP_LAST` when set. Observe the key with `db.settings().observe(AUTO_BACKUP_FOLDER).collectAsState(null)`.
2. `AutoBackupEffect(library)`: `LaunchedEffect(Unit) { while (true) { runCatching { library.autoBackupIfDue { name, bytes -> folder(library)?.let { (it / name).write(bytes) } ?: error("no folder") } }; delay(1.hours) } }` where `folder` decodes the bookmark from settings (returns null when unset). Failures are swallowed (retried next hour) but keep `AUTO_BACKUP_LAST` untouched (core already does that when `write` throws).
3. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/DataSettings.kt
```

## Risks
- Folder persistence is platform-specific: on Android it relies on FileKit taking a persistable SAF permission in `bookmarkData()`; inside the Flatpak the portal path must stay valid across restarts. If `fromBookmarkData` fails at runtime, show the error and ask the user to choose the folder again; do not crash. Not verifiable by compile; note it in the commit message for the manual checklist.
- Prefix string keys with `data_`. Do not edit `SettingsScreen.kt`, `App.kt` or `strings.xml`.
