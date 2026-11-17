---
id: 003.1
title: Feed refresh and the merged, filtered feed
wave: 003
depends_on: [002.1, 002.5]
---

## Goal
Refresh every subscription (extension `uploads` via `ExtensionRuntime`, RSS via `fetchFeed`) into the cached feed, and expose the merged chronological feed filtered by group (grill §1) and by type/source chips (AND).

## Scope
In: `Feed.kt` and `FeedTest.kt` in `:core`.
Not in: background refresh (grill §6: app start + pull-to-refresh only, triggered by the UI in 004.1), paging past the first `uploads` page, cache pruning, UI.

## Files
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonTest/kotlin/library/FeedTest.kt`

## Steps
Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. Available: from 001.1 `Library`, `FeedItem`, `Group(types, sources)`, `GroupMember`, `SubKey`, `Subscription.key`, `RSS_SOURCE`, `db.feed().observe()` (deduped by `(source, itemId)`, ordered newest first, undated last), `db.feed().upsertAll`, `db.subscriptions().list()` / `setRefreshed(source, creatorId, at, error)`, `db.groups().observe()` / `observeMembers()`; from 002.1 `Library.fetchFeed(feedUrl): ParsedFeed` (`.items` are ready `FeedItem`s); from 002.5 (package `...core.extension`) `Library.openRuntime(extensionId): ExtensionRuntime?` (null = not installed; caller closes), `ExtensionRuntime.uploads(creatorId): Page<Item>`. Tests: `testLibrary(http = HttpClient(MockEngine {…}) { expectSuccess = true }, now = …)`; `Keys`/`manifest(...)` from `core/src/commonTest/kotlin/extension/Fixtures.kt` (package `...core.extension`, internal, usable from this module's tests). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. Filtering, pure and public:
   ```kotlin
   public data class FeedFilter(val groupId: Long? = null, val types: Set<ContentType> = emptySet(), val sources: Set<String> = emptySet())
   public fun filterFeed(items: List<FeedItem>, group: Group?, members: Set<SubKey>, filter: FeedFilter): List<FeedItem>
   ```
   An item passes when: (`group == null`) or ((`group.allChannels` or its `SubKey(source, creatorId)` in `members`) and (`group.types` empty or contains `type`) and (`group.sources` empty or contains `source`)); and then (`filter.types` empty or contains `type`) and (`filter.sources` empty or contains `source`). Keep input order (already chronological).
2. `public fun Library.feed(filter: FeedFilter): Flow<List<FeedItem>>` = `combine(db.feed().observe(), db.groups().observe(), db.groups().observeMembers())`; resolve the group by `filter.groupId` (a deleted group -> treat as `null`), members of that group as a `Set<SubKey>`, then `filterFeed`. `// shortcut: filters in memory over the whole cache; move to SQL if the cache grows past a few thousand rows`.
3. Refresh:
   ```kotlin
   public data class RefreshResult(val refreshed: Int, val failed: Map<SubKey, String>, val noExtension: Int)
   public suspend fun Library.refresh(): RefreshResult
   ```
   - Load `db.subscriptions().list()`, split into `rss` and per-extension-source groups. Run in `coroutineScope`: RSS subscriptions concurrently, at most 4 at a time (`Semaphore(4)` from `kotlinx.coroutines.sync`); each extension source in its own coroutine.
   - RSS: `fetchFeed(sub.creatorId).items` -> `upsertAll`; `setRefreshed(…, clock(), null)`.
   - Extension source: `openRuntime(source)`; null -> count each sub in `noExtension` and leave it untouched (UI shows "no extension installed", grill §4). Otherwise, sequentially (one QuickJS runtime is single-threaded) per sub: `uploads(creatorId).items` mapped to `FeedItem(source, itemId = item.id, creatorId, creatorName = item.creator?.name ?: sub.name, type = item.type, title, url, thumbnail, durationSeconds, publishedAtMillis, fetchedAtMillis = clock())` -> `upsertAll`, `setRefreshed`. Close the runtime in `finally`. A failure loading the runtime counts all its subs as failed.
   - Per-sub errors: catch `Exception` (rethrow `CancellationException`), `setRefreshed(…, clock(), message)`, add to `failed`. One bad feed never stops the rest.
4. `FeedTest.kt`:
   - `filterFeed`: no group -> all; channel-list group; `allChannels = true` group with `types = {PODCAST}` = only podcasts from any channel; explicit-list group with zero members = empty result (grill §1); group with `sources`; chips narrow a group further (AND); empty chips = any.
   - `feed(filter)` over an in-memory DB returns items newest first, undated last, and updates when an item is upserted (`first()` before/after).
   - `refresh()`: a `MockEngine` serving one valid RSS feed and a 500 for another; one `youtube` subscription with no extension installed; one subscription of an installed extension (insert `Repo` + `InstalledExtension` directly: manifest JSON from `manifest(...)` with id `test.ext`, a bundle whose `uploads` returns two items, signed with `Keys().sign(manifestBytes, bundleBytes)`, `publicKey = Base64.encode(keys.public)`). Assert counts, items stored, `lastError` set only on the failing RSS sub.
5. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.library.FeedTest'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- A group whose channels were all unsubscribed shows nothing (not every channel): only `allChannels` groups ignore membership (grill §1).
- Cached items are never pruned (`// shortcut:` comment in `refresh`).
- Do not edit DAO files (not owned in this wave); everything needed exists.
