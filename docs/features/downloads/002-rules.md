---
id: 002.2
title: Archive rules - status transitions, retry backoff, 30 s trigger, eviction order, always-archive filter
wave: 002
depends_on: [001.1]
---

## Goal
The download rules the PRD wants unit-tested in `:core` (PRD § Testing "archive eviction"; grill assumptions), as pure functions the manager (003.1) wires together: download state transitions with 3 retries and backoff, the 30 s archive trigger (grill §4), eviction order and cap accounting (grill §6), and the new-item rule for "always archive" creators (grill §5).

## Scope
In: `download/Rules.kt` and `download/RulesTest.kt`.
Not in: any I/O, the queue/runner, the playback watcher (003.1), UI. No DAO changes.

## Files
- `core/src/commonMain/kotlin/download/Rules.kt`
- `core/src/commonTest/kotlin/download/RulesTest.kt`

## Steps
Context (merged in 001.1): `core/src/commonMain/kotlin/library/Entities.kt` has `DownloadEntry` (fields `kind`, `status`, `pinned`, `sizeBytes`, `attempts`, `createdAtMillis`, `completedAtMillis`, …), `DownloadKind` MANUAL/ARCHIVE, `DownloadStatus` QUEUED/RUNNING/PAUSED/DONE/FAILED/MISSING, `Subscription.alwaysArchiveSinceMillis`, `FeedItem`; `core/src/commonMain/kotlin/download/Metadata.kt` has `downloadKey(source, itemId)` and `DownloadEntry.key` ("source/itemId"). Read them first. Package `io.gitlab.marcosfariasdev.tyba.core.download`, explicit `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run, `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Rules.kt`, transitions:
   ```kotlin
   public const val MAX_RETRIES: Int = 3
   public const val MAX_PARALLEL_DOWNLOADS: Int = 2

   public enum class DownloadEvent { START, SUCCEED, FAIL, PAUSE, RESUME, FILE_MISSING, RELAUNCH }

   /** The next status, or null when [event] does not apply to [status]. [attempts] = failed attempts including this one (FAIL only). */
   public fun nextStatus(status: DownloadStatus, event: DownloadEvent, attempts: Int = 0): DownloadStatus?

   /** Wait before retry [attempts] (1-based): 30 s, 60 s, 120 s. */
   public fun retryDelayMillis(attempts: Int): Long = 30_000L shl (attempts - 1).coerceAtLeast(0)
   ```
   Table (everything else → null):
   - START: QUEUED → RUNNING.
   - SUCCEED: RUNNING → DONE.
   - FAIL: RUNNING → QUEUED while `attempts <= MAX_RETRIES`, else FAILED (first try + 3 retries, then "Failed" with "Retry", assumptions).
   - PAUSE: QUEUED or RUNNING → PAUSED.
   - RESUME (the user's Resume/Retry/Download again): PAUSED, FAILED or MISSING → QUEUED.
   - FILE_MISSING: DONE → MISSING.
   - RELAUNCH (app start; the process died mid-download): RUNNING → QUEUED.
2. 30 s trigger:
   ```kotlin
   public const val ARCHIVE_AFTER_MILLIS: Long = 30_000
   private const val MAX_STEP_MILLIS = 5_000L

   /**
    * Accumulates playing time for one item (paused time and seeks do not count) and fires once,
    * the first time it reaches [thresholdMillis] (grill §4). Feed it every engine state with the wall clock.
    */
   public class ArchiveTrigger(private val thresholdMillis: Long = ARCHIVE_AFTER_MILLIS) {
       public val accumulatedMillis: Long
       /** True exactly once. Time between two consecutive playing states counts, capped at 5 s per step (engines tick every 250 ms; a longer gap is a stall or a suspended process). */
       public fun onState(playing: Boolean, nowMillis: Long): Boolean
       /** Next item: zero and re-arm. */
       public fun reset()
   }
   ```
   `onState`: if the previous call was playing and this one is playing, add `(now - lastAt).coerceIn(0, MAX_STEP_MILLIS)`; remember `playing`/`now`; return true once when the total first reaches the threshold.
3. Eviction (grill §6):
   ```kotlin
   /** Archive files that count against the cap: ARCHIVE, not pinned, DONE. Manual and pinned files never count and are never evicted. */
   public fun isEvictable(e: DownloadEntry): Boolean = e.kind == DownloadKind.ARCHIVE && !e.pinned && e.status == DownloadStatus.DONE
   public fun archiveUsedBytes(entries: List<DownloadEntry>): Long = entries.filter(::isEvictable).sumOf { it.sizeBytes }

   /**
    * Which archive files to delete so used + [incomingBytes] <= [capBytes], oldest first.
    * Age = lastWatched[key] (history's lastWatchedAtMillis); never-watched items use completedAtMillis ?: createdAtMillis.
    */
   public fun evictionPlan(entries: List<DownloadEntry>, lastWatched: Map<String, Long>, capBytes: Long, incomingBytes: Long = 0): List<DownloadEntry>
   ```
   Sort evictable entries by age ascending, then take from the front while `used - removed + incomingBytes > capBytes`. Empty when already under the cap.
4. Always archive (grill §5):
   ```kotlin
   /**
    * Feed items to archive for "always archive" subscriptions: published after the flag was set (nothing retroactive),
    * not live, not already in [existing] (download keys). Items without a publish date are skipped.
    */
   public fun alwaysArchiveCandidates(subs: List<Subscription>, items: List<FeedItem>, existing: Set<String>): List<FeedItem>
   ```
   Match an item to its sub by `(source, creatorId)`; keep it when `sub.alwaysArchiveSinceMillis != null && item.publishedAtMillis != null && item.publishedAtMillis > since && item.type != ContentType.LIVE && downloadKey(item.source, item.itemId) !in existing`.
5. `RulesTest.kt`:
   - every row of the transition table, plus: FAIL with attempts 1, 2, 3 → QUEUED, 4 → FAILED; PAUSE on DONE → null; START on PAUSED → null.
   - `retryDelayMillis(1..3)` = 30 000, 60 000, 120 000.
   - trigger: playing states every 1 s from t=0 fire on the state at t=30 s and never again; a 20 s pause in the middle (playing=false states) delays firing by 20 s; a 60 s gap between two playing states adds only 5 s; `reset()` re-arms and zeroes `accumulatedMillis`.
   - eviction: entries = manual 500 B, pinned archive 500 B, archive A (60 B, watched at 100), archive B (60 B, watched at 50), archive C (60 B, never watched, completed at 70), archive D QUEUED (no size); cap 100 → plan `[B, C]`; cap 200 → empty; cap 200 with incoming 50 → `[B]`; `archiveUsedBytes` = 180.
   - always archive: sub flagged since 1000 and an unflagged sub; items: published 999 (no), 1001 (yes), null (no), LIVE at 2000 (no), 2000 but key in `existing` (no), unflagged sub's item at 5000 (no) → exactly the 1001 item.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*RulesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- 003.1 uses these names and semantics as written (`nextStatus`, `retryDelayMillis`, `MAX_RETRIES`, `MAX_PARALLEL_DOWNLOADS`, `ArchiveTrigger`, `isEvictable`, `archiveUsedBytes`, `evictionPlan`, `alwaysArchiveCandidates`); do not rename.
- The trigger counts wall-clock playing time, so at 2× speed 30 s of clock is 60 s of media; that is the intent ("accumulated playback time").
- Items without a publish date are never auto-archived; acceptable for v1 (RSS and PeerTube give dates).
