---
id: 001.9
title: "Backups: stream-decode the JSON instead of inflating it whole, a memory-aware cap, bounded nesting"
wave: 001
depends_on: []
---

## Goal
The backup item of Forgejo issue #373 (end commits with `Refs #373`; plan 002.1 closes #373). `sharedLogic/src/commonMain/kotlin/library/Backup.kt` `decode` (about lines 577-600) inflates up to `MAX_BACKUP_BYTES` (512 MB) into a `ByteArrayOutputStream`, copies it into a `ByteArray` (`toByteArray`), then into a `String` (`decodeToString`), then parses a `JsonElement` tree: three full copies of the text plus the tree. `library/MihonBackup.kt` `decodeMihonBackup` (about lines 109-121) does the same up to 64 MB with one extra copy. On Android that can be past the heap. Deeply nested JSON is untrusted input too.

## Scope
In scope: decode by streaming from the `GZIPInputStream` through a counting stream that enforces the cap; a cap that depends on the heap; a nesting guard; the Mihon decode without the extra copy. Not in scope: the export side (`encodeBackup` already streams into gzip), the backup format, the restore logic, and the rest of #373 (plan 002.1).

## Files
- `sharedLogic/src/commonMain/kotlin/library/Backup.kt`
- `sharedLogic/src/commonMain/kotlin/library/MihonBackup.kt`
- `sharedLogic/src/commonTest/kotlin/library/BackupTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/MihonBackupTest.kt`

## Steps
1. Tests first (red), in `BackupTest`:
   - The existing `decodeRefusesAboveItsCap` keeps passing (`BackupRejected` above `maxBytes`).
   - The measurement (grill.md: a test, not a doc in the tree), deterministic: gzip `{"version": <BACKUP_VERSION>, ]` followed by 8 MB of spaces and decode it with `maxBytes = 1 shl 20`. Today the whole body is inflated first, so it fails with "Backup is too large"; streaming fails at the `]` with "Unreadable backup", having read only the start. Assert the second message. Also record peak heap before and after on one local run over a generated 30 MB backup (`Runtime.totalMemory() - freeMemory()` sampled during the decode) and put both numbers in the commit message, in the style of `docs/build-performance.md`.
   - JSON nested 100 000 arrays deep is rejected with `BackupRejected` (no `StackOverflowError`).
   - `MihonBackupTest`: the existing tests pass; a body over the cap is still refused.
2. `Backup.kt`: add a private `CappedInputStream(source, maxBytes)` (mirror of the existing `LimitedStream` for output) that throws `BackupRejected("Backup is too large")` past `maxBytes`. In `decode`, build `GZIPInputStream(gzip.inputStream()).buffered()` -> `CappedInputStream` and parse with `json.decodeFromStream<JsonElement>(...)` (`@OptIn(ExperimentalSerializationApi::class)`, as `encodeBackup` already does), keeping the same `BackupRejected` mapping for `IOException`, `SerializationException` and `IllegalArgumentException`. The version check and `decodeFromJsonElement<Backup>` stay.
3. Cap: `internal val backupDecodeCap: Int = minOf(MAX_BACKUP_BYTES.toLong(), Runtime.getRuntime().maxMemory() / 4).toInt()` with a `why:` comment (an Android heap of 256-512 MB cannot hold a 512 MB backup plus its tree); `decode`'s default `maxBytes` uses it. `encodeBackup` keeps `MAX_BACKUP_BYTES`, so a desktop export larger than an Android heap allows is refused on that phone with "Backup is too large", which is the honest answer.
4. Nesting: check whether kotlinx-serialization's `JsonTreeReader` already handles deep nesting without recursion (it switches to a `DeepRecursiveFunction` past a depth); the 100 000-deep test decides. If it overflows, count `[`/`{` depth in `CappedInputStream` (outside strings) and reject past 512 with `BackupRejected("Backup is nested too deeply")`.
5. `MihonBackup.kt`: read the inflated bytes into a buffer sized from the stream (no second `toByteArray` copy: reuse the `ByteArrayOutputStream`'s buffer, or read into a growing `ByteArray` directly) and pass it to `ProtoBuf.decodeFromByteArray`; kotlinx ProtoBuf has no stream decoder, so one copy remains. Lower `MIHON_MAX_BYTES` the same way as step 3 (`minOf(64 MB, maxMemory / 8)`).
6. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.BackupTest' --tests '*library.MihonBackupTest' --tests '*library.EncryptedBackupTest' --tests '*library.BackupPropertyTest' --tests '*fuzz.DecodeBackupFuzzTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
```

## Risks
- `decodeFromStream` of a `JsonElement` still builds the whole tree; the saving is the three text copies, not the tree. Decoding straight into `Backup` would avoid the tree but the code reads `version` first; keep the tree unless the measurement shows it dominates.
- The fuzz target `DecodeBackupFuzzTest` tolerates only `BackupRejected`; every new failure path must throw that type.
- Plan 001.5 edits `BackupTables.kt` in the same wave; this plan stays out of it.
