---
id: 001.3
title: Skip always-archive work when unused; prune old feed items
wave: 001
depends_on: []
---

## Goal
1. `DownloadManager.start()` collects `db.feed().observe()` and calls `queueAlwaysArchive` on every feed write, which reads all subscriptions and all downloads even when no subscription has "always archive" on. Return early in that case.
2. The `feed_items` table is never pruned. At the end of `Library.refresh()`, delete feed items fetched more than 90 days ago.

## Scope
In scope: an early return in `queueAlwaysArchive`, a DAO delete query, the prune call in `refresh()`, removing the stale `shortcut:` comment, tests.

Not in scope: schema changes (none needed: a new `@Query` is not a schema change), pruning in `refreshSubscription`, history/playlists/downloads (separate tables, untouched), `Rules.kt` (no change needed there), `Fetch.kt`/`Artifact.kt`/`Store.kt` (another sibling).

## Files
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonMain/kotlin/library/FeedDao.kt`
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonTest/kotlin/download/ManagerTest.kt`
- `core/src/commonTest/kotlin/library/FeedTest.kt`

## Steps
1. `Manager.kt` `queueAlwaysArchive(feed)` (near the end of the file): read `val subs = library.db.subscriptions().list()` first; `if (subs.none { it.alwaysArchiveSinceMillis != null }) return` before `defaultHeight()` and `dao.list()`. Then call `alwaysArchiveCandidates(subs, feed, ...)` as today.
2. `FeedDao.kt`: add `@Query("DELETE FROM feed_items WHERE fetchedAtMillis < :before") public suspend fun deleteFetchedBefore(before: Long)`.
3. `Feed.kt`: add `internal const val FEED_KEEP_MILLIS: Long = 90L * 24 * 60 * 60 * 1000` with a `// why:` line (a refresh rewrites `fetchedAtMillis` of items still in a channel's upload list, so only items that fell out of every refresh for 90 days go; history, playlists and downloads are other tables). At the end of `refresh()`, after `jobs.awaitAll()` and before `categorizeLater()`, call `db.feed().deleteFetchedBefore(clock() - FEED_KEEP_MILLIS)`.
4. Remove the comment `// shortcut: cached items are never pruned; add pruning if the cache grows unbounded` (above `RefreshProgress`).
5. Tests:
   - `FeedTest` new `refreshPrunesOldItems`: `val day = 86_400_000L; val l = testLibrary(now = 200 * day)`; upsert `Subscription("a", "c1", "c1")` (feed_items has a FK to subscriptions); upsert `item("old").copy(fetchedAtMillis = 200 * day - 91 * day)` and `item("fresh").copy(fetchedAtMillis = 200 * day - 1 * day)`; `l.refresh()` (source `a` has no extension installed, so it is just counted as `noExtension`); assert the feed holds only `fresh`.
   - `ManagerTest` new `alwaysArchiveIgnoredWithoutOptIn`, next to `alwaysArchive`: a subscription without `alwaysArchiveSinceMillis`, feed items newer than any date; `queueAlwaysArchive(...)` leaves `t.dao.list()` empty. The existing `alwaysArchive` test must stay green.
6. Commit after each of the two changes.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*FeedTest*' --tests '*ManagerTest*' --tests '*RulesTest*' --offline -q
```
`FeedTest.refreshPrunesOldItems` proves the prune; `ManagerTest.alwaysArchiveIgnoredWithoutOptIn` guards the early return (and `alwaysArchive` that the opted-in path still works).

## Risks
- `item_categories` rows for pruned items stay (they are keyed by source/itemId, no FK); harmless and small. Do not add a cascade.
- `FeedItem.fetchedAtMillis` defaults to 0: items written by old code paths with 0 are pruned on the next refresh, which is intended (they are stale).
- Pruning runs only after a full refresh, never while one subscription refreshes.
