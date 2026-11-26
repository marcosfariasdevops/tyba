---
id: 001.2
title: One write batch for refresh and categorize, with its flush rule and its two invariants written once
wave: 001
depends_on: []
---

## Goal
Two classes in `core/src/commonMain/kotlin/library/` buffer database writes and flush them in batches, and each hand-rolls the same machinery:
- `RefreshWrites` (`Refresh.kt:39-76`): buffers feed items and per-subscription results behind a `Mutex`, flushes when `FlushRule.due(results.size)`, drops the items of subscriptions removed since they were fetched, writes in `storeFeed` (one transaction), then records and announces new uploads; `try { … } finally { items.clear(); results.clear(); rule.flushed() }`.
- `CategoryWrites` (`AutoCategory.kt:88-127`): buffers item categories (a map by item, last one wins, read back by `cached`) and filings, flushes when `FlushRule.due(categories.size + filings.size)`, skips filings of removed subscriptions inside the transaction, counts `filed`; the same `try/finally` emptying.
- `FlushRule` (`FeedStore.kt:17-22`): due after `size` entries or `every` (1 s) since the last flush, on `TimeSource.Monotonic` (cannot be faked).

The same invariant ("a failed batch is never retried by every later write, and a removed subscription would fail a foreign key") was fixed in both (`9ed588ad`, `3992d249`). Deepen this into one **write batch** module (`core/src/commonMain/kotlin/library/WriteBatch.kt`) that owns the buffer, the flush policy (size or time, with an injectable time source), "a failed batch is dropped, never retried", "rows of removed subscriptions are dropped", "always emptied" and the lock. Callers supply only their rows and the write. Test the policy once with a fake time source and in-memory SQLite; the removal tests in `RefreshTest`/`AutoCategoryTest` stay as caller-wiring checks.

## Scope
In scope:
- New `WriteBatch.kt`: `WriteBatch<R>` and `FlushRule` (moved from `FeedStore.kt`, with a `TimeSource` parameter). `WRITE_BATCH` stays in `FeedStore.kt` (tests import it from the package; moving it is fine too since it is the same package, but keep its name and value).
- `Refresh.kt`: `RefreshWrites` becomes a thin owner of a `WriteBatch<RefreshRow>`; its public-to-the-file API (`add`, `flush`) keeps its shape.
- `AutoCategory.kt`: `CategoryWrites` becomes a thin owner of a `WriteBatch<CategoryRow>`; `put`, `file`, `flush`, `cached`, `filed` keep their shape (`cached` becomes `suspend`; its one caller, `categoryOf`, is already `suspend`).
- `FeedStore.kt`: only the `FlushRule` class leaves (and the imports it alone used).
- Tests: new `core/src/commonTest/kotlin/library/WriteBatchTest.kt`; `RefreshTest.aSubscriptionRemovedBeforeTheFlushNeverPoisonsTheBuffer` and `AutoCategoryTest.aSubscriptionRemovedBeforeTheFlushIsNotFiled` stay (they check the callers' wiring); trim only assertions that now test the batch itself, if any are duplicated word for word.

Behaviour to preserve (read from the current code; every item stays true):
1. Refresh: one row per subscription result (`add(sub, fetched, error)`, also with no items for a failure or a source limit); due when the number of buffered results reaches `WRITE_BATCH` (50) or 1 s passed since the last flush with at least one buffered; `flush()` writes whatever is buffered; nothing is written with nothing buffered.
2. Refresh write, in this order: the news and notifying channel sets are computed once per `RefreshWrites` (first write) from the subscriptions list; the items of subscriptions that no longer exist are dropped; `fresh` = first copies of the new uploads among the kept items, only when some channel is a news channel; `storeFeed(kept) { setRefreshed(...) for every buffered result }`; then `recordUpdates(fresh, roundAt)` and `announce(fresh ∩ notifying)`.
3. Refresh: concurrent `add`/`flush` calls are serialised (the round's jobs call `add` in parallel).
4. Categorize: item categories are keyed by `(source, itemId)`, the last put wins, and `cached(item)` returns the buffered category of an item not written yet; due when categories + filings reach 50 or after 1 s; `flush()` writes `itemCategories().putAll(categories)` and then, for each filing whose subscription still exists, `fileNow(sub, category)`, counting `filed` for each that returned true, all in one transaction.
5. Both: whatever happens in the write (an exception included), the buffer is empty afterwards and the timer restarts (`rule.flushed()`); the exception propagates to the caller; the rows of a failed write are never written by a later flush.
6. `categorizePending` flushes in a `finally` under `NonCancellable`; `Round` flushes after `awaitAll` the same way (unchanged call sites).

Behaviour changes (list them in the commit body):
1. Categorize checks which subscriptions still exist once per flush, just before its transaction, instead of per filing inside it (the same rule refresh already follows). A subscription removed in that gap now fails the batch's foreign key: the batch is dropped (not retried) and the next categorize run files those channels again; before, that filing was skipped and the rest written.
2. Categorize writes are serialised by the batch's lock (before: no lock; `categorizePending` runs under `categorizing.withLock`, so no caller sees a difference).
3. `FlushRule`'s 1 s timer reads an injectable `TimeSource` (default `TimeSource.Monotonic`): no production difference.

Not in scope (siblings own these in wave 001; do not edit them): `storeFeed` and everything else in `FeedStore.kt` except `FlushRule`; `Round`, `Refresh` (the class), `planRound`; `categorizePending` beyond the `writes` calls; `FeedTest.kt`; `GLOSSARY.md`; `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/library/WriteBatch.kt`
- `core/src/commonMain/kotlin/library/FeedStore.kt`
- `core/src/commonMain/kotlin/library/Refresh.kt`
- `core/src/commonMain/kotlin/library/AutoCategory.kt`
- `core/src/commonTest/kotlin/library/WriteBatchTest.kt`
- `core/src/commonTest/kotlin/library/RefreshTest.kt`
- `core/src/commonTest/kotlin/library/AutoCategoryTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #202` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read `FeedStore.kt:1-50`, `Refresh.kt:39-76,155-175,215-300`, `AutoCategory.kt:85-190` first.

2. `WriteBatch.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`):
   ```kotlin
   // why: a buffer of writes is due after [size] entries or [every] since the last flush, so a slow source still shows its results
   internal class FlushRule(private val size: Int = WRITE_BATCH, private val every: Duration = 1.seconds, private val time: TimeSource = TimeSource.Monotonic) {
       fun due(pending: Int): Boolean
       fun flushed()
   }

   /**
    * Writes buffered in batches (refresh, categorize): rows wait until [rule] says the batch is due or [flush] is called, then [write] gets them in
    * one call. A row whose [subscriptionOf] no longer exists is dropped before the write (it would fail a foreign key). Whatever the write does, the
    * buffer is emptied and the timer restarts: a failed batch is never retried by a later flush, and its exception reaches the caller. Safe to call
    * from several coroutines at once.
    */
   internal class WriteBatch<R>(
       private val lib: Library,
       private val rule: FlushRule = FlushRule(),
       /** The subscription a row needs to exist; null for a row that needs none. */
       private val subscriptionOf: (R) -> SubKey?,
       private val write: suspend (List<R>) -> Unit,
   ) {
       suspend fun add(row: R)
       /** The newest buffered row matching [match], for a value read back before it is written. */
       suspend fun lastPending(match: (R) -> Boolean): R?
       suspend fun flush()
   }
   ```
   Rules: one `Mutex`; `add` appends then, if `rule.due(buffer.size)`, writes; `flush` writes if the buffer is not empty. The private write: `try { val existing = lib.db.subscriptions().list().mapTo(HashSet()) { it.key }` (only when some buffered row has a non-null key) `; val kept = buffer.filter { r -> subscriptionOf(r)?.let { it in existing } ?: true }; write(kept) } finally { buffer.clear(); rule.flushed() }`. Call `write` also when `kept` is empty but the buffer was not (one rule, no special case; both callers' writes are harmless with no rows); the KDoc says so. Check `Subscription.key` exists (`Refresh.kt:49` uses `sub.key`); `SubKey(source, creatorId)` otherwise. Keep the `// why:` of `Refresh.kt:60` on the `try`. Commit.

3. `FeedStore.kt`: delete `FlushRule` and the `Duration`, `seconds`, `TimeSource` imports if nothing else uses them; keep `WRITE_BATCH` and its `// why:`.

4. `Refresh.kt`: in `RefreshWrites`:
   ```kotlin
   private class RefreshRow(val sub: SubKey, val atMillis: Long, val error: String?, val items: List<FeedItem>)
   private val batch = WriteBatch<RefreshRow>(lib, subscriptionOf = { it.sub }) { rows -> write(rows) }
   suspend fun add(sub: Subscription, fetched: List<FeedItem>, error: String?) = batch.add(RefreshRow(sub.key, lib.clock(), error, fetched))
   suspend fun flush() = batch.flush()
   ```
   `write(rows)`: the news/notifying caching as today; `kept = rows.flatMap { it.items }` (the batch already dropped the rows of removed subscriptions; every item of a row belongs to that row's subscription, see `toFeedItem(sub, …)` in `FeedStore.kt:10` and `seriesFeed` in `Series.kt:84-92`); `fresh` as today; `lib.storeFeed(kept) { for (r in rows) lib.db.subscriptions().setRefreshed(r.sub.source, r.sub.creatorId, r.atMillis, r.error) }`; `recordUpdates`; `announce`. Drop the `Mutex`, `items`, `results`, `rule` fields and the old `try/finally`. Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*RefreshTest*' --tests '*FeedTest*'`; commit.

5. `AutoCategory.kt`: in `CategoryWrites`:
   ```kotlin
   private sealed interface CategoryRow {
       data class Category(val entry: ItemCategory) : CategoryRow
       data class Filing(val sub: Subscription, val category: String) : CategoryRow
   }
   private val batch = WriteBatch<CategoryRow>(lib, subscriptionOf = { (it as? CategoryRow.Filing)?.sub?.key }) { rows -> write(rows) }
   suspend fun cached(item: FeedItem): String? = (batch.lastPending { it is CategoryRow.Category && it.entry.source == item.source && it.entry.itemId == item.itemId } as CategoryRow.Category?)?.entry?.category
   suspend fun put(entry: ItemCategory) = batch.add(CategoryRow.Category(entry))
   suspend fun file(sub: Subscription, category: String) = batch.add(CategoryRow.Filing(sub, category))
   suspend fun flush() = batch.flush()
   ```
   `write(rows)`: one `useWriterConnection { immediateTransaction { … } }` that puts `rows.filterIsInstance<Category>().map { it.entry }.associateBy { it.source to it.itemId }.values.toList()` (last one wins, as the map did) and, for every `Filing` in order, `if (lib.fileNow(sub, category)) filed++`. Remove the per-filing `subscriptions().get(...) == null` check (the batch dropped them) and its `// why:` (the batch's KDoc says it). Keep the class's `// why:` comment (update its wording to the batch). Note: the due count is now rows buffered, where a repeated put of the same item counts twice; categorize puts each item once per run, so the batches are the same size. Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*AutoCategoryTest*'`; commit.

6. `WriteBatchTest.kt` in `core/src/commonTest/kotlin/library/`. Library: `testLibrary()` (from `:testing`, in-memory SQLite) with subscriptions inserted through `db.subscriptions().upsert(Subscription(SRC, "a", "A"))`. Time: `kotlin.time.TestTimeSource()` passed to `FlushRule(size = 3, every = 1.seconds, time = t)`; move it with `t += 1.seconds`. Rows: a small `data class Row(val sub: SubKey?, val n: Int)`; `write` appends the batch to a `MutableList<List<Row>>` (and throws when a test sets a flag). `runBlocking`. Cases:
   - `dueAtTheSize`: three `add`s write one batch of three; a fourth waits.
   - `dueAfterTheTimeWithSomethingBuffered`: one `add`, `t += 999.milliseconds`, `add` -> nothing written; `t += 1.milliseconds`, `add` -> one batch of three. With nothing buffered, time alone writes nothing (`flush` on empty never calls `write`).
   - `flushWritesWhatIsBuffered`: two rows, `flush()` -> one batch of two; a second `flush()` writes nothing.
   - `aFailedBatchIsDroppedNotRetried`: write throws on the first call; `add`, `add`, `flush()` throws (`assertFailsWith`); then `add(row3)`, `flush()` -> the only batch written holds `row3`.
   - `theTimerRestartsAfterAFailedWriteToo`: after the failed flush, `t += 500.milliseconds`, one `add` -> nothing written.
   - `rowsOfRemovedSubscriptionsAreDropped`: rows for `a`, `b` and one with `sub = null`; delete `b` from `subscriptions`; `flush()` -> the batch holds `a` and the null row.
   - `lastPendingReadsTheNewestBufferedRow`: two rows for `a` with `n = 1`, `n = 2`: `lastPending { it.sub?.creatorId == "a" }?.n == 2`; after `flush()` it is null.
   - `concurrentAddsAreAllWritten`: 100 `add`s from `launch(Dispatchers.Default)` jobs, then `flush()`: every row written exactly once (size rule 50, so the sum of batch sizes is 100 and no row repeats).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*WriteBatchTest*'`; commit.

7. `RefreshTest`/`AutoCategoryTest`: keep both removal tests as they are (they now check that the callers map a row to its subscription). Do not delete other tests. Run the acceptance commands; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*WriteBatchTest*' --tests '*RefreshTest*' --tests '*AutoCategoryTest*' --tests '*FeedTest*' --tests '*HeavyLoadTest*' --tests '*NewUploadsTest*' --tests '*CategorySplitTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -n 'class FlushRule' core/src/commonMain/kotlin/library/FeedStore.kt
test "$(grep -c 'rule.flushed()\|FlushRule()' core/src/commonMain/kotlin/library/Refresh.kt core/src/commonMain/kotlin/library/AutoCategory.kt | awk -F: '{s+=$2} END {print s}')" = 0
grep -q 'internal class WriteBatch<R>' core/src/commonMain/kotlin/library/WriteBatch.kt
```

## Risks
- `storeFeed` opens its own transaction, so the batch cannot wrap the existence check and the write in one transaction; the check runs just before, as refresh did. The behaviour change for categorize is listed above.
- `cached` becoming `suspend` takes the batch's lock on every `categoryOf` call; it is uncontended (categorize runs one at a time) and cheap.
- `RefreshTest`'s other tests use real time and the default `FlushRule`; keep the default parameters exactly (`WRITE_BATCH`, 1 s, `TimeSource.Monotonic`).
