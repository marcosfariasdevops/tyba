---
id: 002.4
title: Backup/restore (gzipped, versioned JSON) and auto-backup scheduling
wave: 002
depends_on: [001.1]
---

## Goal
Export the library to one gzipped, versioned JSON file and restore it (replacing the library), plus the core side of the optional periodic auto-backup to a user folder.

## Scope
In: `Backup.kt`, edits to `SettingsDao.kt` (owned here in wave 2), `BackupTest.kt`.
Backed up: subscriptions, groups (with filters and members), extension repos (url + pinned key), user-granted domains, settings except `device.*` keys. Not backed up: cached feed items, installed extension code and per-extension store (reinstall from the repos), refresh status. History/playlists do not exist yet.
Not in: file pickers and folder writing (UI, 003.4), WorkManager.

## Files
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonMain/kotlin/library/SettingsDao.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`

## Steps
Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. From 001.1: entities `Subscription`, `Group`, `GroupMember`, `Repo(url, publicKey, addedAtMillis)`, `Grant(extensionId, domain)`, `Setting(key, value)`; DAOs `db.subscriptions()` (`list`, `insertIgnore`, `deleteAll`), `db.groups()` (`list`, `listMembers`, `insert`, `addMembers`, `deleteAll`), `db.extensions()` (`listRepos`, `insertRepos` (ignore conflicts), `listGrants`, `addGrants`, `deleteAllGrants`), `db.settings()` (`get`, `list`, `put`, `delete`, `deleteAll`); `Library.clock`; transactions `db.useWriterConnection { it.immediateTransaction { … } }` (see `Merge.kt`); `testLibrary(now = …)`. `kotlinx.serialization` plugin is applied in `:core`; `ContentType` is `@Serializable`. gzip via `java.util.zip` (fine in commonMain: both targets are JVM). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. `SettingsDao.kt`: add
   ```kotlin
   @Query("DELETE FROM settings WHERE `key` NOT LIKE 'device.%'") public suspend fun deleteSynced()
   ```
2. `Backup.kt`:
   - `public const val BACKUP_VERSION: Int = 1`, `public const val AUTO_BACKUP_FOLDER: String = "device.autobackup.folder"` (UI stores the folder handle here), `public const val AUTO_BACKUP_LAST: String = "device.autobackup.last"`, `public const val AUTO_BACKUP_INTERVAL_MILLIS: Long = 24 * 60 * 60 * 1000L`.
   - `@Serializable` DTOs (private or public, your call): `Backup(version: Int, createdAtMillis: Long, subscriptions: List<BSub>, groups: List<BGroup>, repos: List<BRepo>, grants: List<BGrant>, settings: Map<String, String>)`, `BSub(source, creatorId, name, url?, avatar?, addedAtMillis)`, `BGroup(name, position, types: Set<ContentType>, sources: Set<String>, allChannels: Boolean = false, members: List<BKey>)`, `BKey(source, creatorId)`, `BRepo(url, publicKey)`, `BGrant(extensionId, domain)`. Encode with `Json { ignoreUnknownKeys = true; encodeDefaults = true }`.
   - `public class BackupRejected(message: String) : Exception(message)`.
   - `public suspend fun Library.exportBackup(): ByteArray` - read everything, gzip the JSON.
   - `public suspend fun Library.restoreBackup(bytes: ByteArray)` - gunzip (reject anything that is not gzip or decompresses past 64 MB), decode, reject `version > BACKUP_VERSION` or `< 1` with `BackupRejected`; decode fully **before** touching the DB. Then in one transaction: `subscriptions().deleteAll()` (cascades members and feed items), `groups().deleteAll()`, insert subscriptions, insert groups (new ids) and their members (only keys present in the backup's subscriptions), `deleteAllGrants()` + `addGrants`, `insertRepos` (merge: keep existing repos and their installed extensions), `settings().deleteSynced()` + put the backup settings whose keys do not start with `device.`. The UI asks for confirmation first (grill assumption: restore replaces the library after a confirm).
   - `public fun backupFileName(nowMillis: Long): String` -> `tyba-backup-yyyy-MM-dd-HHmm.json.gz` in the system zone.
   - `public suspend fun Library.autoBackupIfDue(write: suspend (fileName: String, bytes: ByteArray) -> Unit): Boolean` - return false when `AUTO_BACKUP_FOLDER` is unset or `clock() - last < AUTO_BACKUP_INTERVAL_MILLIS`; else `write(backupFileName(clock()), exportBackup())`, then store `AUTO_BACKUP_LAST = clock()`, return true. If `write` throws, do not update `AUTO_BACKUP_LAST` and rethrow.
3. `BackupTest.kt`: round trip (fill subs, two groups with filters and a shared member plus one `allChannels = true` group, a repo, a grant, a synced and a `device.` setting -> export -> restore into a second `testLibrary()` -> equal content, `device.` key absent); restore replaces existing subs/groups; unknown future version and non-gzip bytes throw `BackupRejected` and leave the DB untouched; `autoBackupIfDue` is false without a folder, true once with a folder, false again before 24 h, true after (vary `now` via two libraries or a mutable clock captured in the lambda you pass to `Library(...)` directly).
4. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.library.BackupTest'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Restoring repos with a pinned key different from the local one is ignored by `insertRepos` (IGNORE): the local key wins. Intended (TOFU, ADR 0003).
- Auto-backup writes one file per run with a timestamped name; old files are not pruned. Leave a `// shortcut:` comment.
- Data loss: never delete before the backup decoded and validated.
