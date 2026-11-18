---
id: 002.3
title: Queue core - add, play next, reorder, remove, clear, take next
wave: 002
depends_on: [001.1]
---

## Goal
One persisted queue of upcoming items (grill §4): "Add to queue" appends, "Play next" puts an item first, the queue panel reorders, removes and clears, and auto-advance takes the head.

## Scope
In: `Queue.kt` and its test.
Not in: the previous-item stack and auto-advance wiring (controller, 003.1), UI, named playlists, backup of the queue (assumption: the queue is device state, not backed up).

## Files
- `core/src/commonMain/kotlin/library/Queue.kt`
- `core/src/commonTest/kotlin/library/QueueTest.kt`

## Steps
Context from 001.1: `QueueEntry(id, position, source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds)`, `library.db.queue()` (`observe()`, `list()` ordered by position then id, `insert`, `update(List)`, `delete(id)`, `deleteAll()`), `PlayItem`, `PlayItem.toQueueEntry(position)`, `QueueEntry.toPlayItem()`. Transactions: `db.useWriterConnection { it.immediateTransaction { … } }` (see `Merge.kt`). Package `io.gitlab.marcosfariasdev.tyba.core.library`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. The queue holds only upcoming items; the item playing is not in it. An item is in the queue at most once (key `source` + `itemId`).
   ```kotlin
   public fun Library.queue(): Flow<List<QueueEntry>>
   /** Appends; no-op if already queued. */
   public suspend fun Library.enqueue(item: PlayItem)
   /** Puts [item] first, moving it if already queued. */
   public suspend fun Library.playNext(item: PlayItem)
   public suspend fun Library.removeFromQueue(id: Long)
   /** Moves entry [id] to index [to] (clamped) and renumbers positions 0..n-1. */
   public suspend fun Library.moveInQueue(id: Long, to: Int)
   public suspend fun Library.clearQueue()
   /** Removes and returns the head, or null when empty. */
   public suspend fun Library.takeNext(): PlayItem?
   ```
   Each write runs in one immediate transaction. Positions are always renumbered 0..n-1 after a change (simple and keeps `ORDER BY position` exact).
2. `QueueTest.kt` (`runTest`, `testLibrary()`): enqueue order and dedupe; playNext of a new and of an already-queued item; move first→last and last→first, out-of-range clamps; remove; clear; takeNext drains in order and returns null when empty.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*QueueTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Do not touch `Entities.kt`/`QueueDao.kt` (001.1 owns them); if a query is missing, build it from `list()` + `update()` inside the transaction.
