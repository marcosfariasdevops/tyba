---
id: 002.3
title: Mihon import and tracking - one grouped progress count, fractional last chapter, NaN scores (findings 9, 15, 20)
wave: 002
depends_on: []
---

## Goal
Issue #198, findings 9, 15 and 20:
- 9: `TrackedDao.finishedEntries` runs a `json_extract` scan of `history` (no index on it) and `importMihon` calls it once per imported work inside its one write transaction, so a big Mihon library holds the writer for a long time.
- 15: `Series.isLast` compares `ref.number?.toInt() == count`, so chapter 12.5 of a 12-entry last season counts as the last one and completes a rewatch early.
- 20: a Mihon tracker score of NaN (or infinity) aborts the import: `trackerScore` calls `NaN.roundToInt()` (throws), and `TrackerRecord.score` would store NaN in a NOT NULL column.

## Scope
In:
- 9: a new grouped DAO query counting finished entries per series of one source (history + pending_progress, same rules as `finishedEntries`), used once per source after the import loop in `importMihon` instead of once per work. No schema change, no index, no migration (grill).
- 15: `isLast` compares the entry number as a Double: `ref.number == count.toDouble()`.
- 20: a NaN or infinite score counts as no score: `trackerScore` returns null, and the stored `TrackerRecord.score` is `0.0` for it.
Not in: `finishedEntries` itself (still used by `Tracking.kt` for one series), the history table, `MihonFixture.kt`, UI.

## Files
- `core/src/commonMain/kotlin/library/Tracking.kt`
- `core/src/commonMain/kotlin/library/MihonImport.kt`
- `core/src/commonMain/kotlin/library/MihonBackup.kt`
- `core/src/commonTest/kotlin/library/TrackingTest.kt`
- `core/src/commonTest/kotlin/library/MihonImportTest.kt`
- `core/src/commonTest/kotlin/library/MihonBackupTest.kt`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. Read `docs/adr/0087-importing-a-mihon-backup.md` and `docs/adr/0070-tracking-lists.md`; then `Tracking.kt` (`TrackedDao.finishedEntries`, `Series.isLast`, `trackAfterHistory`), `MihonImport.kt` (`importMihon`: the `db.useWriterConnection { immediateTransaction { for (w in resolved) ... } }` loop that ends with `finishedEntries` per work), `MihonBackup.kt` (`trackerScore`, the `score` field of the tracking message), `MihonImportTest.kt` (`library()`, `mapping()`, `sampleMihonBackup()`) and `testing/src/commonMain/kotlin/MihonFixture.kt` (the public `tachibk { message(...) { varint/float/string } }` builder; read only).

1. Finding 15, test first. Make `Series.isLast` `internal`. In `TrackingTest.kt` add a test: a series whose last section has `entryCount = 12`; `isLast` is false for an `EntryRef` of that section with `number = 12.5`, true for `12.0`, false for `11.0`. It fails today on 12.5. Fix: `ref.number == count.toDouble()`. Commit.
2. Finding 20, tests first. In `MihonBackupTest.kt`: `assertNull(trackerScore(1, Float.NaN))`, `assertNull(trackerScore(2, Float.POSITIVE_INFINITY))`, `assertNull(trackerScore(1, Float.NEGATIVE_INFINITY))`. In `MihonImportTest.kt`: build a small backup with `tachibk { ... }` (one favourite manga on source 1001, copy the shape of Alpha in `sampleMihonBackup()`, with a tracking message whose `float(8, Float.NaN)`, plus the source entry `message(101) { string(1, "Manga Site"); varint(2, 1001) }`), preview and import it with `library()`/`mapping()`: the import succeeds, the tracked row's `score` is null and the stored `TrackerRecord` has `score == 0.0`. Both fail today.
   Fix: `trackerScore` returns null when `!score.isFinite() || score <= 0f`; in `importMihon` store `t.score.takeIf { it.isFinite() }?.toDouble() ?: 0.0` in the `TrackerRecord`. Update `trackerScore`'s KDoc (null for no score, NaN or infinity). Commit.
3. Finding 9, test first. In `Tracking.kt` add to `TrackedDao`:
   ```kotlin
   /** Finished entries per series of [source], counted like [finishedEntries]; series with none are absent. */
   @Query("SELECT seriesId, SUM(n) AS n FROM (SELECT json_extract(episode, '$.seriesId') AS seriesId, COUNT(*) AS n FROM history WHERE source = :source AND finished = 1 GROUP BY 1 UNION ALL SELECT seriesId, COUNT(*) AS n FROM pending_progress WHERE source = :source AND finished = 1 GROUP BY seriesId) WHERE seriesId IS NOT NULL GROUP BY seriesId")
   public suspend fun finishedEntriesBySeries(source: String): List<SeriesCount>
   ```
   with `public data class SeriesCount(val seriesId: String, val n: Int)` (KDoc). Keep the `// why:` about `'$.seriesId'` next to it. Adjust the SQL if Room's verifier rejects it, keeping the same result. In `TrackingTest.kt` add a test: history rows finished/unfinished for two series of one source and one of another source, plus finished and unfinished `pending_progress` rows; `finishedEntriesBySeries(source)` equals `finishedEntries(source, s)` for each series and omits the other source. (Red: it does not exist yet.)
   Use it in `importMihon`: inside the same transaction, keep each upserted row in a list during the loop and drop the per-work `finishedEntries` call; after the loop, for each distinct source of the written rows, call `finishedEntriesBySeries(source)` once and upsert a row only when its progress differs (`row.copy(progress = counts[seriesId] ?: 0)`). Add a `// why:` (one grouped count per source instead of a history scan per work). The existing `MihonImportTest` assertions (`alpha.progress == 2` and the rest) must stay green. Commit.
4. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:jvmTest --tests '*TrackingTest*' --tests '*MihonImportTest*' --tests '*MihonBackupTest*' --tests '*SeriesTest*' --tests '*HistoryTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:compileAndroidMain
```

## Risks
- Finding 9 is a speed fix with unchanged results; its test pins the grouped query's counts against `finishedEntries`, and the import tests pin the behaviour. The grouped query still scans `history` with `json_extract`, but once per source instead of once per work.
- Room checks the query at compile time (KSP); a type mismatch on `json_extract` shows up there. `SeriesCount` must be a public class for the generated DAO.
- `isLast` is now exact: a source that numbers its last entry 12.0 of 12 still matches; one that numbers it 12.5 of 12 no longer completes the series by itself (progress count still can, by total).
