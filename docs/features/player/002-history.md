---
id: 002.2
title: History core - record progress, resume rule, pause history, day grouping, backup
wave: 002
depends_on: [001.1]
---

## Goal
The watch-history rules in `:core` (grill §2, §3): one row per (source, itemId) with position, duration, last watched and finished; resume when position > 10 s and not in the last 5 %; live keeps no position; "pause history" records nothing; history grouped by day and searchable; history included in the backup.

## Scope
In: `History.kt`, `Backup.kt` (history field), tests.
Not in: when progress gets recorded (the controller, 003.1), any UI (003.4, 004.2), the step 6 archive rule.

## Files
- `core/src/commonMain/kotlin/library/History.kt`
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonTest/kotlin/library/HistoryTest.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`

## Steps
Context from 001.1: `HistoryEntry(source, itemId, type, title, url, creatorId, creatorName, thumbnail, positionMillis, durationMillis, lastWatchedAtMillis, finished)`, `library.db.history()` (`observe()`, `list()`, `get(source, itemId)`, `upsert`, `insertAll`, `delete(source, itemId)`, `deleteAll()`), `PlayItem` and `HistoryEntry.toPlayItem()`. `Library.clock()` gives now in millis. Settings DAO: `get/observe/put(Setting(k, v))/delete`. Package `io.gitlab.marcosfariasdev.tyba.core.library`, explicit `public`. Use `java.time` (commonMain may use JVM APIs, see `Rss.kt`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. Rules in `History.kt`:
   ```kotlin
   public const val HISTORY_PAUSED: String = "history.paused"   // "true" when paused; synced with the backup
   public const val RESUME_MIN_MILLIS: Long = 10_000
   public const val FINISHED_FRACTION: Double = 0.95
   public fun isFinished(positionMillis: Long, durationMillis: Long?): Boolean   // duration known and > 0 and position >= 95 %
   public fun resumePositionOf(entry: HistoryEntry?): Long                     // 0 when null, finished, or position <= 10 s; else position
   ```
2. Recording:
   ```kotlin
   public fun Library.historyPaused(): Flow<Boolean>
   public suspend fun Library.setHistoryPaused(paused: Boolean)
   /** Upserts the row for [item]; no-op while history is paused. Live: the row is kept (it shows in History) but position stays 0 and finished false. */
   public suspend fun Library.recordProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, live: Boolean)
   public suspend fun Library.resumePosition(item: PlayItem): Long  // resumePositionOf(db.history().get(...)); 0 for live items
   ```
   `recordProgress` sets `lastWatchedAtMillis = clock()`, copies display fields from the item (title, thumbnail, creator may have changed), and sets `finished = isFinished(...)`. A finished row stays finished when a later call reports a smaller position only if that position is within the last 5 % (i.e. recompute; do not make it sticky; rewatching from the start un-finishes it, which is what "resume from 0" needs).
3. Listing:
   ```kotlin
   /** Newest first; [query] matches the title case-insensitively (blank = all). */
   public fun Library.history(query: String = ""): Flow<List<HistoryEntry>>
   public sealed interface HistoryDay {
       public data object Today : HistoryDay
       public data object Yesterday : HistoryDay
       public data class On(val date: java.time.LocalDate) : HistoryDay
   }
   public fun groupByDay(entries: List<HistoryEntry>, today: java.time.LocalDate, zone: java.time.ZoneId): List<Pair<HistoryDay, List<HistoryEntry>>>
   /** "source/itemId" -> entry, for the feed's watched marks. */
   public fun Library.watched(): Flow<Map<String, HistoryEntry>>
   public suspend fun Library.removeFromHistory(source: String, itemId: String)
   public suspend fun Library.clearHistory()
   ```
   `groupByDay` keeps input order inside each group and the groups in first-seen order.
   Add `// shortcut: search filters in memory over the whole table; move to SQL LIKE if history grows past a few thousand rows`.
4. `Backup.kt`: add `@Serializable internal data class BHistory(...)` with the `HistoryEntry` fields; add `val history: List<BHistory> = emptyList()` as the last field of `Backup` (old backups without it still restore; `BACKUP_VERSION` stays 1). `exportBackup` writes `db.history().list()`. `restoreBackup` (inside the existing transaction) does `db.history().deleteAll()` then `db.history().insertAll(...)`. Update the KDoc of `restoreBackup` to mention history.
5. `HistoryTest.kt` (`runTest`, `testLibrary(now = …)`): resume rule boundaries (10 000 → 0, 10 001 → resume, 95 % → finished → 0, unknown duration → resume); paused records nothing and leaves existing rows; live keeps position 0; re-record updates title and `lastWatchedAtMillis`; search is case-insensitive; `groupByDay` with entries today, yesterday and three days ago in `ZoneId.of("UTC")`; `watched()` keys; remove and clear.
6. `BackupTest.kt`: extend `fill` with one history row and `snapshot` with `db.history().list()`, so `roundTrip` covers it; add a test that a backup JSON without a `history` key restores (build it like the existing hand-made gzip tests in that file).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*HistoryTest*' --tests '*BackupTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Restoring a backup replaces the device's history (same as subscriptions); that is the existing restore contract.
- Do not touch `Entities.kt` or the DAOs (owned by 001.1; schema changes would need a migration).
