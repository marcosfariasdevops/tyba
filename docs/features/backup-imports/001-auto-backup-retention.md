---
id: 001.1
title: Auto-backup interval, copies to keep and its own sections
wave: 001
depends_on: []
---

## Goal
Issue #172. Auto-backup today runs every 24 h, fixed (`AUTO_BACKUP_INTERVAL_MILLIS` in `core/src/commonMain/kotlin/library/Backup.kt:27`), never prunes old files (the `shortcut:` at `Backup.kt:546`), and always backs up `DEFAULT_BACKUP_SECTIONS`. Make the interval a setting (6 h, 12 h, 24 h, 2 days, weekly; default 24 h), add copies to keep (1-30, default 10) with pruning of the oldest `tyba-backup-*.json.gz` files after a successful write, and give auto-backup its own saved section picks (default: every section but Secrets; Secrets is never offered, ADR 0086). The auto-backup card in Settings > Data > Backup gets two sliders and a sections row. The commit ends with `Closes #172`.

## Scope
In scope:
- Core: three device prefs, an `AutoBackupFolder` interface (write, list, delete), a pure `backupsToPrune`, the new `autoBackupIfDue`, and `Library.start` taking the folder.
- UI: the FileKit implementation of the folder, the auto-backup card (interval slider, keep slider, sections row and dialog), settings catalogue entries, strings in the three locales.
- Tests: core first (TDD), then the UI dialog test.

Not in scope:
- The manual backup, restore, encryption. Anything Mihon (sibling 001.2). The series journey and `strings_series.xml` (sibling 001.3).
- Do not edit `gradle/libs.versions.toml`, `core/build.gradle.kts`, `testing/src/commonMain/kotlin/MihonFixture.kt` (001.2) or `.claude/skills/verify-tyba/**` (001.3).

## Files
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonMain/kotlin/library/Startup.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`
- `core/src/commonTest/kotlin/library/StartupTest.kt`
- `core/src/commonTest/kotlin/library/PrefRegistry.kt`
- `testing/src/jvmMain/kotlin/ModulePrefs.kt` (only if `PrefTest` asks for sample values)
- `testing/src/commonMain/kotlin/MemoryBackupFolder.kt` (new)
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/kotlin/App.kt` (line 189, the `library.start` call)
- `ui/src/commonMain/kotlin/BackupDialogs.kt`
- `ui/src/commonMain/kotlin/SettingsCatalogue.kt`
- `ui/src/commonMain/composeResources/values/strings_data.xml`, `values-pt/strings_data.xml`, `values-zh/strings_data.xml`
- `ui/src/jvmTest/kotlin/BackupDialogsTest.kt`
- `desktopApp/src/test/kotlin/verify/Journey.kt` (line 189) and `desktopApp/src/test/kotlin/shots/UiShots.kt` (line 147): the `start` call

## Steps
1. Tests first, in `core/src/commonTest/kotlin/library/BackupTest.kt`. Replace `autoBackup` and add the tests below. They use a `MemoryBackupFolder` (step 2): an in-memory `MutableMap<String, ByteArray>`, with optional `failWrite`, `failList` and `failDelete` flags.
   - `autoBackupFollowsTheInterval`: no folder pref -> false. With `AutoBackupFolderPref` set: true. At `now + HOURS_24.millis - 1`: false. At `+1`: true. Set `AutoBackupIntervalPref` to `HOURS_6`; 6 h later: true. A write that throws keeps `AutoBackupLastPref` unchanged (as today).
   - `autoBackupKeepsTheNewestCopies`: the folder holds 12 files `tyba-backup-2026-01-<dd>-1200.json.gz` (dd 01..12), plus `notes.txt`, `tyba-backup-old.json.gz` and `my-tyba-backup-2026-01-01-0000.json.gz`. Keep is 10, then one run: the 10 newest matching files remain (the new one included), and the three non-matching files are untouched.
   - `aFailedWritePrunesNothing`: `failWrite`, 12 old files: they all remain.
   - `aFailedPruneStillCountsAsABackup`: `failDelete` (and separately `failList`): `autoBackupIfDue` returns true, the file is written, and `AutoBackupLastPref` is set.
   - `autoBackupUsesItsOwnSections`: set `AutoBackupSectionsPref` to `{PLAYLISTS}`. Run once. `previewRestore(written).sections == setOf(BackupSection.PLAYLISTS)`.
   - `theSectionsPrefNeverHoldsSecrets`: `AutoBackupSectionsPref.decode("SECRETS,TITLES") == setOf(TITLES)`. `decode("") == null` (reads as the default). `decode("NOPE") == null`. The default is `DEFAULT_BACKUP_SECTIONS`.
   - `backupsToPruneKeepsTheNewestMatchingNames`: the pure function, with keep 1 and keep 30, plus unsorted input.
   - In `StartupTest.kt`, replace every `{ n, _ -> written += n }` lambda and `writeBackup = ...` with a `MemoryBackupFolder` (or one that records names). Replace `AUTO_BACKUP_INTERVAL_MILLIS` with `AutoBackupInterval.HOURS_24.millis`.
2. `testing/src/commonMain/kotlin/MemoryBackupFolder.kt`, package `io.gitlab.marcosfariasdev.tyba.core.library`: a public `MemoryBackupFolder(val files: MutableMap<String, ByteArray> = linkedMapOf(), var failWrite = false, var failList = false, var failDelete = false) : AutoBackupFolder`. Each operation throws `IllegalStateException` when its flag is set. Doc comment: "An auto-backup folder in memory, for tests."
3. Core, in `Backup.kt`:
   ```kotlin
   /** How often a due auto-backup runs (#172). */
   public enum class AutoBackupInterval(public val millis: Long) { HOURS_6(6h), HOURS_12(12h), HOURS_24(24h), DAYS_2(48h), WEEK(7d) }   // millis literals
   public val AutoBackupIntervalPref: Pref<AutoBackupInterval> = enumPref("device.autobackup.interval", PrefScope.DEVICE, AutoBackupInterval.HOURS_24)
   public const val AUTO_BACKUP_KEEP_MAX: Int = 30
   /** How many auto-backups stay in the folder; older ones are deleted after each successful write. */
   public val AutoBackupKeepPref: Pref<Int> = Pref("device.autobackup.keep", PrefScope.DEVICE, 10, Int::toString) { it.toIntOrNull()?.takeIf { n -> n in 1..AUTO_BACKUP_KEEP_MAX } }
   /** The sections an auto-backup holds; never Secrets, since an auto-backup is never encrypted (ADR 0086). */
   public val AutoBackupSectionsPref: Pref<Set<BackupSection>> = Pref("device.autobackup.sections", PrefScope.DEVICE, DEFAULT_BACKUP_SECTIONS,
       { s -> s.sortedBy { it.ordinal }.joinToString(",") { it.name } }) { v -> v.split(',').mapNotNull { n -> BackupSection.entries.firstOrNull { it.name == n } }.toSet().minus(BackupSection.SECRETS).ifEmpty { null } }
   /** The folder auto-backups go to, as the platform reaches it. */
   public interface AutoBackupFolder {
       public suspend fun write(name: String, bytes: ByteArray)
       /** The names of the files in the folder. */
       public suspend fun list(): List<String>
       public suspend fun delete(name: String)
   }
   ```
   - Delete `AUTO_BACKUP_INTERVAL_MILLIS` and the `shortcut:` comment.
   - `internal fun backupsToPrune(names: List<String>, keep: Int): List<String>`: keep only names matching `Regex("""tyba-backup-\d{4}-\d{2}-\d{2}-\d{4}\.json\.gz""")` (matchEntire). Sort them descending; the stamp sorts by time, add a `why:` comment saying so. Return `drop(keep)`.
   - `public suspend fun Library.autoBackupIfDue(folder: AutoBackupFolder): Boolean`:
     1. Return false when there is no folder pref, or when `clock() - last < prefValue(AutoBackupIntervalPref).millis`.
     2. Write `backupFileName(clock())` with `exportBackup(prefValue(AutoBackupSectionsPref) - BackupSection.SECRETS)`.
     3. Set the last pref.
     4. Then prune best-effort: catch any `Exception` except `CancellationException`, around `folder.list()` and around each `folder.delete`.
     5. Return true.
     Add a `why:` comment on pruning after the write: a failed write must never cost an old copy. Update the doc comment.
4. `Startup.kt`: `start(scope, backupEvery, backupFolder: AutoBackupFolder)` replaces `writeBackup`, and calls `autoBackupIfDue(backupFolder)`. Update the KDoc.
5. Register the three prefs in `PrefRegistry.kt` `AllPrefs`, next to `AutoBackupFolderPref, AutoBackupLastPref`. Run `PrefTest`. If it asks for sample values, add them to `testing/src/jvmMain/kotlin/ModulePrefs.kt` (`AutoBackupKeepPref.key to 5`, `AutoBackupSectionsPref.key to setOf(BackupSection.TITLES)`). Do not add any function that only forwards to these public prefs (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
6. UI, `DataSettings.kt`:
   - Replace `writeAutoBackup` with `internal fun autoBackupFolder(library: Library): AutoBackupFolder`, a FileKit implementation that uses `folder(library)`:
     - write: `(dir / name).write(bytes)`;
     - list: `dir.list().map { it.name }`;
     - delete: `(dir / name).delete()`. These are FileKit core (`io.github.vinceglb.filekit.list` and `delete`, FileKit 0.17).
     - Each throws `error("no folder")` when there is no folder.
   - `App.kt:189` becomes `library.start(backupFolder = autoBackupFolder(library))`. The two desktopApp tests pass `MemoryBackupFolder()`; desktopApp has `testImplementation(project(":testing"))`.
7. The auto-backup card, while a folder is set, under the existing `ActionRow(Setting.dataAuto, ...)`:
   - **Interval slider**, test tag `autobackup-interval`:
     - Material3 `Slider` over `0f..4f` with `steps = 3`, one stop per `AutoBackupInterval` entry.
     - Its title is `data_auto_interval` and its value label is the entry's string.
     - Hold a local value while dragging and write `library.set(AutoBackupIntervalPref, ...)` in `onValueChangeFinished`.
   - **Keep slider**, test tag `autobackup-keep`: `1f..30f`, `steps = 28`, label `pluralStringResource(Res.plurals.data_auto_keep_value, n, n)`. Same write-on-finish rule.
   - **Sections row**: `ActionRow(Setting.dataAutoSections, ...)`, test tag `autobackup-sections`. The hint lists the picked section names. It opens `AutoBackupSectionsDialog`.
   - Read the prefs with `rememberPref(library, X).value`.
   - Put the slider row in a small private composable in this file. Give each slider a `semantics { contentDescription = <title> }` so a journey `slide <tag> <value>` works.
8. `BackupDialogs.kt`: `internal fun AutoBackupSectionsDialog(initial: Set<BackupSection>, onDismiss: () -> Unit, onConfirm: (Set<BackupSection>) -> Unit)`.
   - An `AlertDialog` with `SectionChecks(BackupSection.entries - BackupSection.SECRETS, picked)`.
   - A note (`data_auto_sections_note`: "Automatic backups are never encrypted, so they never hold Secrets.").
   - Confirm is `common_save`, enabled while `picked` is not empty. Cancel is `common_cancel`.
   - Doc comment citing ADR 0086.
9. `SettingsCatalogue.kt`, next to `dataAuto`, so Settings search finds them:
   - `dataAutoInterval = add(SettingsSection.BACKUP, Res.string.data_auto_interval, pref = AutoBackupIntervalPref)`;
   - `dataAutoKeep = add(..., Res.string.data_auto_keep, pref = AutoBackupKeepPref)`;
   - `dataAutoSections = add(..., Res.string.data_auto_sections, Res.string.data_auto_sections_hint)`.
10. Strings, in `values`, `values-pt` and `values-zh`/`strings_data.xml`. Translate pt and zh yourself.
    - `data_auto_interval` "Back up every"
    - `data_auto_interval_6h` "6 hours", `_12h` "12 hours", `_24h` "24 hours", `_2d` "2 days", `_week` "Week"
    - `data_auto_keep` "Copies to keep"
    - plurals `data_auto_keep_value` "Keep %1$d copy" / "Keep %1$d copies"
    - `data_auto_sections` "Sections of automatic backups"
    - `data_auto_sections_hint` "What each automatic backup holds"
    - `data_auto_sections_note` as above
    - Update `data_auto_hint` to "Off. Choose a folder to keep recent backups in it."
11. `BackupDialogsTest.kt`: add `theAutoBackupDialogNeverOffersSecrets`. There is no `section-SECRETS` node. Unticking TITLES and saving gives `DEFAULT_BACKUP_SECTIONS - TITLES`. Unticking all disables Save.
12. Run the acceptance commands and fix what fails. Commit per step; the last commit ends with `Closes #172`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*BackupTest*' --tests '*StartupTest*' --tests '*PrefTest*' --tests '*BackupSectionsTest*' --tests '*EncryptedBackupTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*BackupDialogsTest*' --tests '*SettingsCatalogue*' --tests '*SettingsSearch*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileTestKotlin
! grep -rn 'AUTO_BACKUP_INTERVAL_MILLIS\|writeAutoBackup\|old files are never pruned' core ui desktopApp testing --include=*.kt
grep -q 'AutoBackupKeepPref' core/src/commonTest/kotlin/library/PrefRegistry.kt
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- FileKit `list()` on an Android tree URI from a bookmark: if it is unsupported there, `list` throws. Pruning is best-effort, so the backup itself still succeeds. Say so in the PR. The desktop works.
- A manual backup saved into the auto-backup folder has the same name pattern and is pruned with the rest. The issue accepts this (only the app's own pattern is deleted). Mention it in the PR.
- Existing users get pruning down to 10 on their next run (grill decision).
- `scripts/check.sh` runs the whole `./gradlew check` and can take long. If it passes 600 s, run it with a longer timeout; do not drop it.
- Siblings: 001.2 owns `gradle/libs.versions.toml`, `core/build.gradle.kts`, `core/.../library/MihonBackup.kt` and `testing/src/commonMain/kotlin/MihonFixture.kt`. 001.3 owns `.claude/skills/verify-tyba/journeys/series.journey` and `strings_series.xml`. Do not edit them.
