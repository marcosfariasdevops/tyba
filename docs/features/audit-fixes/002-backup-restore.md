---
id: 002.2
title: Backup and restore - media links by identity, no 64 MB export cap, UTC auto-backup names (findings 3, 4, 8, 19)
wave: 002
depends_on: []
---

## Goal
Issue #198, findings 3, 8 and 19 in the backup tables code that PR #197 introduced (`BackupTables.kt`, `Backup.kt`):
- 3: a restore matches media links by name, so two different links named "Foo" collapse into one (in Replace too, because `byName` is filled while inserting).
- 8: export builds the whole JSON as one string and refuses anything over 64 MB uncompressed, so a big library cannot be backed up and auto-backup fails on every run.
- 19: auto-backup file names use the device's local time and pruning sorts by name, so a DST fall-back (or a zone change) can prune the newest copy.

Finding 4 (merge restore of own volumes overwrites newer local edits) is **already fixed** on dev by #197: the `customVolumes` table in `BackupTables.kt` is a `rowTable(..., MergeRule.NEWER, time = { it.updatedAtMillis })`, and `BackupTablesTest` (the test building `volume("v", "Old", 5)` against a local `volume("v", "Local", 10)`) proves the newer local row wins. No work for it.

## Scope
In:
- 3: `mediaLinks()` in `BackupTables.kt`. Replace never matches links: every backup link with two or more members becomes its own new link. Merge matches a backup link to a **pre-existing local** link only when the names are equal ignoring case AND their member sets overlap (a member is `Triple(source, kind, refId)`); links inserted by this restore are never match targets. `run.mediaLinkIds` keeps one entry per backup link, in order (groups refer to links by index).
- 8: `encodeBackup` streams the JSON straight into the gzip stream (no JSON string, no byte array of the JSON) through a byte-counting stream, and refuses only above the restore cap, so the existing rule "export refuses what restore would refuse" (test `encodeRefusesWhatRestoreWouldRefuse`) still holds. The restore cap `MAX_BACKUP_BYTES` rises from 64 MB to 512 MB (zip-bomb guard in `decode`). Auto-backup failure: `autoBackupIfDue` records the failure in the error log (`CrashReports.error("autobackup", e)`, then rethrows as now) and records the attempt time in a new device pref, so a failing auto-backup is tried at most once per interval (also across launches).
- 19: `backupFileName` writes UTC with a `Z` marker: `tyba-backup-yyyy-MM-dd-HHmmZ.json.gz`. `backupsToPrune` parses each name's stamp into an instant (a `Z` name as UTC, an old name without `Z` in the device zone, the zone it was written in) and keeps the newest `keep` by instant.
Not in: `BackupRestore.kt`, `Startup.kt`, UI (`DataSettings.kt` keeps calling `backupFileName(...)`), the Mihon decoder's own cap, `customVolumes` (finding 4, done).

## Files
- `core/src/commonMain/kotlin/library/BackupTables.kt`
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonTest/kotlin/library/BackupTablesTest.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`
- `core/src/commonTest/kotlin/library/PrefRegistry.kt`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. Read `docs/adr/0085-backup-sections-and-merge.md` and `docs/adr/0090-a-backup-table-owns-its-backup-behaviour.md`, then `BackupTables.kt` (`mediaLinks()`, `groups()` which reads `run.mediaLinkIds` by index), `Backup.kt` (`MAX_BACKUP_BYTES`, `encodeBackup`, `decode`, `backupFileName`, `autoBackupName`, `backupsToPrune`, `autoBackupIfDue`), `crash/ErrorLog.kt` (`CrashReports.error`), `BackupTablesTest.kt` (`seedEveryTable`, `srcAndDst`), `BackupTest.kt` (`autoLib`, `MemoryBackupFolder`, `oldCopies`, the auto-backup tests) and `PrefRegistry.kt` (`AllPrefs`: every declared `Pref` must be listed; `PrefTest` checks it).

1. Finding 3, tests first, in `BackupTablesTest.kt`:
   - Merge: local link "Foo" with members {x, y}; the backup holds a link "foo" with members {p, q} (disjoint) and a link "Foo" with {x, z} (overlapping). After a MERGE restore there are two links named Foo (case aside): the local one now has {x, y, z}, and a new one has {p, q}.
   - Replace: the backup holds two links both named "Foo" with disjoint members; after a REPLACE restore there are two links, each with its own members; a backup group that refers to the second link (by index) points at the second link, not the first.
   Build the links with the media-links DAO (`db.mediaLinks().insert` + `addMembers`, as `seedEveryTable` does) on a source library and restore its `exportBackup()` into another. Both fail today (one merged link).
   Fix `mediaLinks()`: in replace, no lookup at all. In merge, before the loop read the local links and their members once (`db.mediaLinks().list()`, `db.mediaLinks().listMembers()`), group local links by `name.lowercase()`; for a backup link pick the first local link with that name whose member keys intersect the backup link's member keys; otherwise insert a new link (when it has two or more members) as today. Do not add inserted links to the lookup. Update the KDoc above `mediaLinks()` ("A merge matches a media link by name and a shared member"). Commit.
2. Finding 8, tests first, in `BackupTest.kt`:
   - A backup over the old cap encodes: build `Backup(BACKUP_VERSION, 0, setOf(BackupSection.SETTINGS), mapOf("settings" to JsonPrimitive("a".repeat(65 * 1024 * 1024))))` (use the real constructor fields of `Backup`; any table name works for encoding) and assert `encodeBackup(backup)` returns bytes whose gunzipped length is above 64 MiB (count with a read loop, do not hold it). Today it throws `BackupRejected`.
   - `decode` refuses above its cap: give `decode` an internal `maxBytes: Int = MAX_BACKUP_BYTES` parameter and assert a 2 MiB backup is refused with `maxBytes = 1 shl 20`; assert `MAX_BACKUP_BYTES == 512 * 1024 * 1024` (make it `internal const`).
   - Keep `encodeRefusesWhatRestoreWouldRefuse` passing (`encodeBackup(backup, maxBytes = 10)` throws `BackupRejected`).
   Fix: `internal fun encodeBackup(backup: Backup, maxBytes: Int = MAX_BACKUP_BYTES): ByteArray` writes `json.encodeToStream(Backup.serializer(), backup, counting)` where `counting` is a small private `OutputStream` wrapper around the `GZIPOutputStream` that throws `BackupRejected("Backup is too large")` once more than `maxBytes` were written (add `@OptIn(ExperimentalSerializationApi::class)` if the compiler asks). `decode` uses its `maxBytes`. Update the KDoc of `exportBackup` (refused when larger than a restore accepts, 512 MB of JSON). Update `BackupTablesTest.kt` line ~128 if the signature change needs it (`encodeBackup(without, Int.MAX_VALUE)` still compiles). Commit.
3. Finding 8, auto-backup failure, test first, in `BackupTest.kt`: with the folder set and `failWrite = true`, `autoBackupIfDue` throws (as now) and `AutoBackupLastPref` is unchanged; then with `failWrite = false` and the clock moved less than the interval it returns false and writes nothing; once the interval has passed since the failed attempt it writes. Today the second call writes.
   Fix: add `internal val AutoBackupTriedPref: Pref<String?> = optionalStringPref("device.autobackup.tried", PrefScope.DEVICE)` next to `AutoBackupLastPref` (KDoc: when auto-backup last tried and failed) and list it in `AllPrefs` in `PrefRegistry.kt` beside the other auto-backup prefs. In `autoBackupIfDue`: due only when both `AutoBackupLastPref` and `AutoBackupTriedPref` are older than the interval (or unset); wrap the export+write in `try`/`catch (e: CancellationException) { throw e } catch (e: Exception) { set(AutoBackupTriedPref, clock().toString()); CrashReports.error("autobackup", e); throw e }`. Update the function's KDoc (a failed attempt is logged and waits one interval). Commit.
4. Finding 19, tests first, in `BackupTest.kt`:
   - `backupFileName(0) == "tyba-backup-1970-01-01-0000Z.json.gz"` whatever the device zone.
   - Give `backupsToPrune` an internal `zone: ZoneId = ZoneId.systemDefault()` parameter. With `zone = ZoneId.of("Europe/Berlin")` (UTC+2 in July) and `keep = 1`: names `tyba-backup-2026-07-01-1400.json.gz` (old, local: 12:00 UTC) and `tyba-backup-2026-07-01-1300Z.json.gz` (13:00 UTC, newer): the old one is pruned, the new one kept. A DST fall-back case with `ZoneId.of("America/New_York")` (2026-11-01, 01:30 local happens twice; with UTC names `...-0530Z` and `...-0645Z` the later instant is kept). Names that match neither pattern are never pruned (keep the existing `autoBackupKeepsTheNewestCopies` assertions).
   - Update the regex in `autoBackupFollowsTheInterval` to accept the `Z`.
   Fix: `backupFileName` formats `Instant.ofEpochMilli(nowMillis).atOffset(ZoneOffset.UTC)` and appends `Z` before `.json.gz`. `autoBackupName` becomes `Regex("""tyba-backup-(\d{4}-\d{2}-\d{2}-\d{4})(Z?)\.json\.gz""")`; `backupsToPrune` maps each matching name to its instant (`LocalDateTime.parse(stamp, fileStamp)`, then `toInstant(ZoneOffset.UTC)` for `Z`, else `atZone(zone).toInstant()`), sorts newest first (ties by name, descending) and drops `keep`. Replace the old "name order is time order" `// why:` with one that says old names are local time and new ones UTC. Commit.
5. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:jvmTest --tests '*BackupTest*' --tests '*BackupTablesTest*' --tests '*BackupSectionsTest*' --tests '*BackupMappingTest*' --tests '*EncryptedBackupTest*' --tests '*RestoreTrustTest*' --tests '*MediaLinksTest*' --tests '*PrefTest*' --tests '*OpenFileTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:compileAndroidMain :ui:compileKotlinJvm
```

## Risks
- The 65 MiB encode test needs roughly 200 MB of heap; the Gradle test JVM default (512 MB) covers it. Do not build the JSON as a string in the test beyond the one `"a".repeat(...)`.
- `decode` still reads up to 512 MB into memory before parsing; acceptable (grill: the cap is a zip-bomb guard).
- Users with an auto-backup that keeps failing now get one attempt per interval instead of one per hour; the error log says why.
- Old local-time backups stay prunable: the parse uses the device zone they were written in. A device that changed zone since misorders old copies by at most the zone difference, once.
- `:ui:compileKotlinJvm` checks that `DataSettings.kt` still compiles against `backupFileName`.
