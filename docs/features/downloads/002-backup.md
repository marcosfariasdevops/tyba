---
id: 002.5
title: Backup keeps download metadata and always-archive flags; restored rows without a file show as missing
wave: 002
depends_on: [001.1]
---

## Goal
Grill §12: the backup keeps the downloads' metadata (always-archive flags, pinned items; download settings already travel as synced settings), never the files. After a restore, a download whose file is not on this device shows as MISSING ("Download again").

## Scope
In: `Backup.kt` (new optional fields, export, restore) and `BackupTest.kt`.
Not in: the files themselves, the "Download again" action (003.1/004.1), UI. `BACKUP_VERSION` stays 1 (the new keys are optional, like `history`).

## Files
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`

## Steps
Context (merged in 001.1): `Subscription.alwaysArchiveSinceMillis: Long?`; `DownloadEntry` with `DownloadKind`/`DownloadStatus` and `DownloadDao` (`list()`, `insertAll()`, `deleteAll()`), all in `core/src/commonMain/kotlin/library/`. Download settings use keys `downloads.*` (synced by the existing settings map) and `device.downloads.location` (device-only, already excluded by the `device.` rule). Read `Backup.kt` and `BackupTest.kt` in full first. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Backup.kt`:
   - `BSub`: add a last field `val alwaysArchiveSinceMillis: Long? = null`; export it from `Subscription`, restore it into `Subscription(...)`.
   - Add
     ```kotlin
     @Serializable internal data class BDownload(
         val source: String,
         val itemId: String,
         val type: ContentType,
         val title: String,
         val url: String,
         val creatorId: String? = null,
         val creatorName: String? = null,
         val thumbnail: String? = null,
         val durationSeconds: Long? = null,
         val kind: DownloadKind,
         val audioOnly: Boolean = false,
         val height: Int? = null,
         val pinned: Boolean = false,
         val path: String? = null,
         val sizeBytes: Long = 0,
         val detailJson: String? = null,
         val subtitlesJson: String? = null,
         val createdAtMillis: Long,
         val completedAtMillis: Long? = null,
     )
     ```
     and `val downloads: List<BDownload> = emptyList()` as the last field of `Backup`.
   - Export: every row of `db.downloads().list()` (progress, attempts, retry and error are runtime state and are not kept).
   - Restore, inside the existing transaction, after history: rows already on this device stay as they are (they describe local files); for each backup row whose `(source, itemId)` is not present locally insert a `DownloadEntry` with the backed-up fields and `status = if (path != null && java.io.File(path).exists()) DownloadStatus.DONE else DownloadStatus.MISSING` (`db.downloads().insertAll(...)`). Never delete or touch files. Update the KDoc of `restoreBackup`: "downloads are merged; a restored download without its file is MISSING".
2. `BackupTest.kt`:
   - `fill`: flag subscription `a` (`alwaysArchiveSinceMillis = 7`), and add one DONE archive download whose `path` is a real temp file (`File.createTempFile("tyba-dl", ".mp4").apply { deleteOnExit() }`), `pinned = true`, `sizeBytes = 3`, `detailJson = "{}"`, `createdAtMillis = 1`, `completedAtMillis = 2` (leave progress/attempts/error at their defaults).
   - `snapshot`: add `lib.db.downloads().list()`. `roundTrip` stays green: the file exists on this machine, so the restored row is DONE and equal.
   - New `restoreMarksMissingFiles`: a source row DONE with `path = "/nonexistent/x.mp4"` → after restore into a fresh library its status is MISSING, `pinned` and `kind` kept.
   - New `restoreKeepsLocalDownloads`: the destination already has a download `X` not in the backup → `X` is still there after restore, and the backup's rows were added.
   - `restoresBackupWithoutHistoryKey` (a v1 file without `downloads`) keeps passing unchanged.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*BackupTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Backups made by this build restore on older builds: `ignoreUnknownKeys = true` drops `downloads` and the new `BSub` field.
- `path` is an absolute device path; on another device the file is absent, so the row is MISSING, which is the intended "Download again" path (grill §12).
- Do not touch other files: 002.1–002.4 and 002.6 run in parallel.
