---
id: 001.3
title: One core "open this file" entry point whose outcome the UI only renders
wave: 001
depends_on: []
---

## Goal
Data settings decides what a picked file is in the UI. `ui/src/commonMain/kotlin/DataSettings.kt:128-200` has two picker lambdas: the import picker calls `isMihonBackup` then `previewMihon` or `importFile`; the restore picker calls `isEncryptedBackup` then `previewRestore`; the password dialog calls `previewRestore(bytes, password)` and catches `WrongBackupPassword` and `BackupRejected`. Each path catches its own exceptions.

Deepen the existing `ImportOutcome` seam in `core/src/commonMain/kotlin/library/Imports.kt` into one entry point, `Library.openFile(name, bytes)`, that tells the kind of file and returns an outcome: a Mihon preview, a locked (encrypted) backup, a restore preview, imported subscriptions, an unknown file, or a rejected one. Unlocking a locked backup is a second call whose outcome is opened, wrong password or rejected: a wrong password is an outcome, not an exception the UI catches. The UI renders outcomes.

## Scope
In scope:
- `Imports.kt`: the extended `ImportOutcome`, `UnlockOutcome`, `Library.openFile`.
- `DataSettings.kt`: both pickers and the password dialog render outcomes from `openFile` / `unlock`.
- Core tests on real bytes (`OpenFileTest.kt`), `ImportsTest.kt` only if an assertion on `ImportOutcome` needs the new shape.

Wave decision (planner): 001.2 (backup-tables) rewrites `Backup.kt` and `BackupRestore.kt` in the same wave. This plan does not touch those files: it only calls the public `previewRestore(bytes, password)`, `isEncryptedBackup(bytes)`, `previewMihon(bytes)`, `isMihonBackup(name)`, `importFile(name, bytes)` and the exception types `BackupRejected` / `WrongBackupPassword`, whose signatures 001.2 keeps. Its tests build backups with the public `exportBackup` (and the internal `exportBackup(sections, password, kdf)` that `EncryptedBackupTest` uses, which 001.2 keeps too), so they hold for format 4 and format 5 alike. That keeps the two plans in one wave without a shared file.

Behaviour changes (list them in the commit body):
1. Both pickers accept every kind of file: Restore on a subscription export imports it, Import on a Tyba backup opens the restore preview (or the password dialog for an encrypted one), Restore on a Mihon backup opens the Mihon import. Before, each picker knew only its own kinds and showed an error for the rest.
2. A subscription file that does not parse (for example a broken NewPipe zip) is the Rejected outcome; the notice text is the same as before (`common_failed` with the reason).
3. Opening a Mihon backup now shows the busy bar while it is read, like every other file.

Not in scope (siblings own these files in wave 001; do not edit them):
- `Backup.kt`, `BackupRestore.kt`, `BackupTables.kt` (new), `Tables.kt`, every `Backup*Test.kt`, `EncryptedBackupTest.kt`, `ModulePrefs.kt`, `GLOSSARY.md`, `docs/adr/` (001.2).
- `SectionWalk.kt`, `Volumes.kt`, `download/Manager.kt` and their tests (001.1); `BrowseCatalog.kt` and its test (001.4).
- `ui/.../BackupDialogs.kt` and `BackupDialogsTest.kt`: the dialogs keep their parameters (`BackupPasswordDialog(onDismiss, onSubmit: suspend (String) -> String?)`, `RestoreDialog`, `MihonImportDialog`); `BackupDialogsTest` must pass unchanged.
- `MihonImport.kt`, `BackupCrypto.kt`: unchanged.
- `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/library/Imports.kt`
- `core/src/commonTest/kotlin/library/OpenFileTest.kt`
- `core/src/commonTest/kotlin/library/ImportsTest.kt`
- `ui/src/commonMain/kotlin/DataSettings.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step; end each commit message with a `Refs #196` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API.

2. `Imports.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`). Replace `ImportOutcome` (`:150-154`) with:
   ```kotlin
   /** What a file the user picked turned out to be, from [Library.openFile]; the UI shows each one and decides nothing. */
   public sealed interface ImportOutcome {
       /** Subscriptions were imported (OPML, Takeout, NewPipe, FreeTube). */
       public data class Imported(val result: ImportResult) : ImportOutcome
       /** A Mihon backup, read and waiting for its mapping step (ADR 0087). */
       public data class Mihon(val preview: MihonPreview) : ImportOutcome
       /** A Tyba backup, read and checked, waiting for the user's picks. */
       public data class Restore(val preview: RestorePreview) : ImportOutcome
       /** An encrypted Tyba backup (ADR 0086): [unlock] it with its password. */
       public class Locked internal constructor(private val library: Library, private val bytes: ByteArray) : ImportOutcome {
           /** Reads the backup with [password]; a wrong password is [UnlockOutcome.WrongPassword], never an exception. */
           public suspend fun unlock(password: String): UnlockOutcome
       }
       /** A file of a known kind that could not be read; [reason] is shown to the user. */
       public data class Rejected(val reason: String) : ImportOutcome
       /** Not a kind of file Tyba reads. */
       public data object Unknown : ImportOutcome
   }

   /** How unlocking a [ImportOutcome.Locked] backup went. */
   public sealed interface UnlockOutcome {
       public data class Opened(val preview: RestorePreview) : UnlockOutcome
       public data object WrongPassword : UnlockOutcome
       public data class Rejected(val reason: String) : UnlockOutcome
   }
   ```
   `unlock`: `library.previewRestore(bytes, password)` -> `Opened`; catch `WrongBackupPassword` -> `WrongPassword` (catch it before `BackupRejected`, it is a subclass); `BackupRejected` -> `Rejected(e.errorText())`; rethrow `CancellationException`. `errorText()` is `io.gitlab.marcosfariasdev.tyba.core.extension.errorText` (`core/src/commonMain/kotlin/extension/Call.kt:8`).
   Add the entry point:
   ```kotlin
   /**
    * Opens a file the user picked, whatever its kind: a Mihon backup by its name (.tachibk, .proto.gz), an encrypted Tyba backup by its header,
    * a Tyba backup by its gzip header, else a subscription export by its name ([importFile]). A file of a known kind that does not read is
    * [ImportOutcome.Rejected]. Writes nothing except for an imported subscription file.
    */
   public suspend fun Library.openFile(name: String, bytes: ByteArray): ImportOutcome
   ```
   Order, each step wrapped so `BackupRejected`, `IllegalArgumentException` and other parse `Exception`s (not `CancellationException`) become `Rejected(e.errorText())`:
   1. `isMihonBackup(name)` -> `Mihon(previewMihon(bytes))`.
   2. `isEncryptedBackup(bytes)` -> `Locked(this, bytes)`.
   3. gzip header (`bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()`) -> `Restore(previewRestore(bytes))`. Add a `// why:` that a Tyba backup is told by its content, since users rename it, and that Mihon's own gzip files were caught by name in step 1.
   4. else `importFile(name, bytes)` (returns `Imported` or `Unknown`).
   Keep `importFile` public with its KDoc and behaviour (it now returns only `Imported` or `Unknown`); keep `isMihonBackup`; update `isMihonBackup`'s KDoc to point at `openFile` instead of saying "not [importFile]".
   Commit.

3. `OpenFileTest.kt` in `core/src/commonTest/kotlin/library/`, on real bytes, with `testLibrary()` and `runTest` (see `ImportsTest.kt` for the subscription fixtures and `EncryptedBackupTest.kt:18` for the fast KDF, `KdfParams(iterations = 1, memoryKiB = 8, parallelism = 1)`, used through the internal `exportBackup(sections, password, kdf)`):
   - `aTybaBackupOpensItsRestorePreview`: a library with one subscription; `openFile("anything.bin", lib.exportBackup())` is `Restore` and its `preview.sections` contains `BackupSection.TITLES`; nothing was written to the opening library.
   - `anEncryptedBackupIsLockedAndAWrongPasswordIsAnOutcome`: bytes from `exportBackup(DEFAULT_BACKUP_SECTIONS, "correct horse", fast)`; `openFile("b.json.gz", bytes)` is `Locked`; `unlock("wrong pass")` is `UnlockOutcome.WrongPassword`; `unlock("correct horse")` is `Opened`.
   - `aMihonBackupOpensItsPreview`: `openFile("Library.tachibk", sampleMihonBackup())` is `Mihon` (`sampleMihonBackup()` is in `testing/src/commonMain/kotlin/MihonFixture.kt`).
   - `aMihonNameWithBytesThatAreNotOneIsRejected`: `openFile("x.tachibk", "nope".encodeToByteArray())` is `Rejected`.
   - `aBrokenTybaBackupIsRejected`: gzip of `"{not json"` named `x.json.gz` is `Rejected` (a reason is non-blank).
   - `subscriptionFilesAreImported`: the OPML and Takeout fixtures of `ImportsTest` (copy the strings, they are private there) give `Imported` with the same counts `ImportsTest.importFileDispatchesByNameAndSniff` asserts.
   - `aBrokenSubscriptionFileIsRejected`: an empty zip named `np.zip` (as `ImportsTest.kt:106` builds `emptyZip`) is `Rejected` (today `importFile` throws `IllegalArgumentException` there; `importFile` keeps throwing).
   - `anUnknownFileIsUnknown`: `openFile("notes.txt", "garbage".encodeToByteArray())` is `Unknown`.
   `ImportsTest.kt`: keep it passing; change it only if it no longer compiles (it uses `ImportOutcome.Imported` and `ImportOutcome.Unknown`, which stay).
   Commit.

4. `DataSettings.kt`. Replace the two picker lambdas (`:128-141` importer, `:149-158` restorePicker) with one handler both launchers call:
   ```kotlin
   val open: (PlatformFile?) -> Unit = { file -> if (file != null) launchOp { show(library.openFile(file.name, file.readBytes())) } }
   ```
   where a local `suspend fun show(o: ImportOutcome): String?`-style function maps outcomes (adapt `launchOp` so a null message shows no notice, or add a small sibling of it): `Imported` -> `getString(Res.string.data_import_result, added, existing, groups, skipped)` (as `:138`); `Unknown` -> `getString(Res.string.data_unknown_type)`; `Rejected` -> `getString(Res.string.common_failed, o.reason)`; `Mihon` -> `mihon = o.preview`, no notice; `Restore` -> `pendingRestore = o.preview`, no notice; `Locked` -> `locked = o`, no notice. `lockedFile: ByteArray?` becomes `locked: ImportOutcome.Locked?`. The password dialog (`:181-189`) becomes:
   ```kotlin
   locked?.let { l ->
       BackupPasswordDialog({ locked = null }) { password ->
           when (val u = l.unlock(password)) {
               is UnlockOutcome.Opened -> { pendingRestore = u.preview; locked = null; null }
               UnlockOutcome.WrongPassword -> getString(Res.string.data_restore_password_wrong)
               is UnlockOutcome.Rejected -> u.reason
           }
       }
   }
   ```
   Drop the imports that become unused (`isMihonBackup`, `previewMihon`, `isEncryptedBackup`, `WrongBackupPassword`, `BackupRejected`, `previewRestore`, `importFile` if no longer used). No `try`/`catch` of a backup exception remains in the file; `launchOp`'s generic catch stays (it covers reading the file). The `restoreBackup` call in the restore dialog stays as it is.
   Commit.

5. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*OpenFileTest*' --tests '*ImportsTest*' --tests '*MihonImportTest*' --tests '*EncryptedBackupTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*BackupDialogsTest*' --tests '*MihonImportScreenTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
grep -q 'fun Library.openFile(name: String, bytes: ByteArray): ImportOutcome' core/src/commonMain/kotlin/library/Imports.kt
! grep -nE 'isEncryptedBackup|isMihonBackup|WrongBackupPassword|BackupRejected|previewMihon|previewRestore' ui/src/commonMain/kotlin/DataSettings.kt
test "$(grep -c 'library.openFile(' ui/src/commonMain/kotlin/DataSettings.kt)" = 1
```

## Risks
- `WrongBackupPassword` extends `BackupRejected`: catch order in `unlock` decides whether a wrong password is reported as such.
- A gzip file that is neither a Tyba backup nor named like a Mihon one (for example a renamed `.proto.gz`) is now Rejected with the backup's reason ("Unreadable backup" / "Unsupported backup version") rather than "unknown file type". Acceptable: it is a gzip file Tyba cannot read.
- `Locked` holds the file's bytes until the dialog closes, as `lockedFile` did.
- 001.2 changes what `previewRestore` reads (format 5). The tests here use bytes from `exportBackup`, never a hand-written backup, so they pass before and after 001.2 merges.
