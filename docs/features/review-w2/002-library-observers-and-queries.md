---
id: 002.1
title: "Library performance: narrow observers, an index the feed order can use, no N+1 in downloads and rematch"
wave: 002
depends_on: [001.1, 001.5]
---

## Goal
Fix the rest of Forgejo issue #373 (end the last commit message with `Closes #373`; the backup decode part landed in plan 001.9). It sits in wave 002 because plan 001.5 edits `DownloadManager.kt`, `DownloadDao.kt` and `Library.kt`, and plan 001.1 takes database version 39; this plan adds version 40 on top. All in `sharedLogic/src/commonMain/kotlin/`:
1. Whole-table `SELECT *` observers rebuild on every playback-progress or download-progress write: `library/Library.kt` `itemStatuses` (about lines 65-72: `history().observe()` and `downloads().observe()`), `library/History.kt` `watched()` (about line 157), `library/NewUploads.kt` `hasFrequentChannels()` (about line 79, all of history for `watchTiers`), `download/DownloadManager.kt` `pending()` (about line 98).
2. `library/FeedDao.kt`: `NEWEST_FIRST` orders by `f.publishedAtMillis IS NULL, f.publishedAtMillis DESC, f.fetchedAtMillis DESC, f.source, f.itemId` (about line 9) and `FEED_WHERE` matches group members with `(f.source || char(31) || f.creatorId) IN (:members)` (about lines 16-19); neither can use an index (`feed_items` has `Index("source", "creatorId")` and `Index("publishedAtMillis")`, `library/Entities.kt` about line 115), so every page sorts the whole filtered table.
3. `DownloadManager.kt`: `evictArchive` (about lines 325-328) loads all history and all downloads, and runs twice per archive download (before and after, about lines 337 and 381); `downloadSection`/`downloadChapters` (about lines 128-160) call `dao.get` per chapter; `deleteAll` (about lines 176-178) rewrites `RemovedDownloadsPref` once per row through `remove`.
4. `library/Matches.kt` `rematchAll` -> `rematchMediaLinks` -> `followedMembers` (about lines 200-219) looks up `db.subscriptions().get` per member, per link, inside the writer transaction.

## Scope
In scope: the four items, with the before/after stated as tests (grill.md). Not in scope: backups (001.9), cancellation and the pause race (001.5, merged before this starts). SQLite note: in a `DESC` order NULLs already sort last, so the `IS NULL` term only blocks the index; dropping it keeps the order.

## Files
- `sharedLogic/src/commonMain/kotlin/library/Library.kt`
- `sharedLogic/src/commonMain/kotlin/library/History.kt`
- `sharedLogic/src/commonMain/kotlin/library/HistoryDao.kt`
- `sharedLogic/src/commonMain/kotlin/library/NewUploads.kt`
- `sharedLogic/src/commonMain/kotlin/library/FeedDao.kt`
- `sharedLogic/src/commonMain/kotlin/library/Entities.kt`
- `sharedLogic/src/commonMain/kotlin/library/Database.kt`
- `sharedLogic/src/commonMain/kotlin/library/DownloadDao.kt`
- `sharedLogic/src/commonMain/kotlin/library/Matches.kt`
- `sharedLogic/src/commonMain/kotlin/download/DownloadManager.kt`
- `new: sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/40.json`
- `sharedLogic/src/commonTest/kotlin/library/MigrationTest.kt`
- `new: sharedLogic/src/commonTest/kotlin/library/FeedQueryPlanTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/ItemStatusTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/MatchesTest.kt`
- `sharedLogic/src/commonTest/kotlin/download/ManagerTest.kt`

## Steps
1. Tests first (red); they are the before/after measurement:
   - `FeedQueryPlanTest`: run `EXPLAIN QUERY PLAN` (through `db.useReaderConnection { it.usePrepared(...) }`) on the `FEED_WHERE + NEWEST_FIRST` SQL with the no-filter arguments, and on the group-members variant; assert the plan has no `USE TEMP B-TREE FOR ORDER BY` and, for members, that it searches `feed_items` with an index (`USING INDEX` on `source`). Make the SQL constants `internal` if the test needs to read them. Also assert the order is unchanged on a seeded mix: items with and without `publishedAtMillis`, equal times, several sources (compare with the old ORDER BY run on the same rows).
   - `ItemStatusTest`: with Turbine on `itemStatuses`, a playback-progress write that does not change finished/fraction buckets, and a `downloads.setProgress` write, emit nothing new (`expectNoEvents()`); a download turning DONE or an item finishing emits once. Same for `DownloadManager.pending()` on a progress write.
   - `ManagerTest`: `deleteAll` of 3 rows writes `RemovedDownloadsPref` once (count writes through the setting's flow or a counting store) with the three entries, newest first, capped at `REMOVED_KEPT`; `downloadChapters` of N chapters issues one key lookup (assert behaviour: already-queued chapters are skipped, others queued, as now).
   - `MatchesTest`: existing tests pass; add one with several links and members that checks the groups are the same as before.
   - `MigrationTest.v39To40KeepsTheFeed`: a v39 file (`fileAt(39)`) with feed rows opens at 40 and lists the same rows in the same order.
2. Feed index: in `Entities.kt` add to `feed_items` `Index(value = ["publishedAtMillis", "fetchedAtMillis", "source", "itemId"], orders = [Index.Order.DESC, Index.Order.DESC, Index.Order.ASC, Index.Order.ASC])` (check the Room version supports `orders`; if not, two DESC columns and drop the tie-break direction mismatch by ordering `f.source DESC, f.itemId DESC`, which only needs to be stable). Change `NEWEST_FIRST` and `FeedDao.observe()` to drop `publishedAtMillis IS NULL`. Keep the `why:` comment about ties, add one about NULLs sorting last in DESC. Bump `DB_VERSION` to 40, `AutoMigration(from = 39, to = 40)`, build once to export `40.json`, commit it. The old `Index("publishedAtMillis")` stays unless the plan test shows it is unused.
3. Members: add `memberSources: List<String>` and `memberCreators: List<String>` to `observeFiltered` and its siblings that use `FEED_WHERE`, and match with `f.source IN (:memberSources) AND f.creatorId IN (:memberCreators) AND (f.source || char(31) || f.creatorId) IN (:members)`: the first two use `Index("source", "creatorId")`, the third keeps the exact pairs. Fill them in `Library.feed` (where `members` is built from `SubKey.feedKey()`). Room expands empty lists to `IN ()`; the `:allChannels` flag already short-circuits, keep it.
4. Narrow observers: add DAO queries that return only what each consumer reads, each followed by `.distinctUntilChanged()`:
   - `HistoryDao.observeStatus()`: `source, itemId, finished, positionMillis, durationMillis` (whatever `progress.fraction` needs; read `HistoryEntry`), `DownloadDao.observeDoneKeys()`: `source, itemId` of `status = 'DONE'`. Rebuild `itemStatuses` from them. If `fraction` changes on every progress write, round it the way the cards draw it (check `ItemStatus` users) before `distinctUntilChanged`, so a tick that does not change the drawn bar emits nothing.
   - `watched()`: check its callers (`grep -rn "watched()"` in sharedLogic and sharedUI) and return only the fields they use, or keep the map but add `distinctUntilChanged()` on a narrow query.
   - `hasFrequentChannels()`: a query for `source, creatorId, MAX(lastWatchedAtMillis)` grouped by channel, fed to a small variant of the tier rule (or `watchTiers` on rows built from it), then `distinctUntilChanged()`.
   - `pending()`: a `COUNT`/`EXISTS` query over the statuses and fields `pending` reads, then `distinctUntilChanged()`.
5. Downloads N+1: `evictArchive` reads history once per call through a narrow query (keys and `lastWatchedAtMillis` of downloaded items only) and the download rows once; call it once per archive download (after the write; the pre-check only needs it when the cap is already exceeded, decide by a cheap count). `downloadSection`/`downloadChapters` read `dao.keys()` once into a set before the loop. `deleteAll` removes the rows and files, then writes `RemovedDownloadsPref` once with all removed entries (factor the pref update out of `remove`).
6. `Matches.kt`: in `rematchMediaLinks`, load subscriptions once (`db.subscriptions().list()` into a map by `(source, creatorId)` to kind) before the loop and pass it to `followedMembers`.
7. Put the measured numbers from one local run (feed page query time and recompositions or emissions on a seeded large library, before and after) in the last commit message; nothing goes in the tree. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*library.FeedQueryPlanTest' --tests '*library.ItemStatusTest' --tests '*library.MatchesTest' --tests '*library.MigrationTest' --tests '*library.FeedTest' --tests '*library.FeedPagerTest' --tests '*library.NewUploadsTest' --tests '*library.SmartUpdatesTest' --tests '*download.ManagerTest' --tests '*download.SeriesManagerTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
test -f sharedLogic/schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase/40.json
grep -q 'DB_VERSION: Int = 40' sharedLogic/src/commonMain/kotlin/library/Database.kt
```

## Risks
- `feed_items` is a synced table (ADR 0028); adding an index does not change its columns, so the sync triggers stay; the version bump means peers sync only once both run version 40, as with any schema change.
- Room validates indices on open; the migration test catches a mismatch between the entity and `40.json`.
- A narrow projection data class must not be a Room `@Entity`; use a plain data class with the column names.
- If `sharedUI` reads one of the changed flows' types, keep the public signature (`watched(): Flow<Map<String, HistoryEntry>>`) unless every caller is updated in this plan; prefer keeping signatures and narrowing inside.
