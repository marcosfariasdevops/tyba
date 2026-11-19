---
id: 002.1
title: Background job fetches missing channel icons after an import and once at startup
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Grill item 3 / answer Q3. After importing subscriptions (many of them, mostly without icons), the Subscriptions page should fill in channel icons. A background job fetches missing avatars through the extension's `creator()` call, throttled to about 2 concurrent requests, saves each one in the database as it arrives (so the job is resumable: a later run only looks at rows still missing an avatar), and also runs once at startup for subscriptions still missing an avatar. The existing initial-letter avatar is the placeholder until the icon arrives. A subscription whose `creator()` call fails gets its `lastError` set, so import failures land in the failed-subscriptions list that 003.1 builds on `lastError`.

## Scope
In: two DAO methods, a core job (`Avatars.kt`) with a test, the trigger after `mergeImport`, the startup trigger.
Not in: any UI besides the one startup call (the Subscriptions page already observes `subscriptions` and `Avatar(name, url)` already shows the initial while `url` is null), the failed-subscriptions page (003.1), RSS subscriptions (no `creator()`), extensions without the `creator` capability, the schema (the `avatar` and `lastError` columns exist).

## Files
- `core/src/commonMain/kotlin/library/SubscriptionDao.kt`
- `core/src/commonMain/kotlin/library/Avatars.kt` (new)
- `core/src/commonMain/kotlin/library/Merge.kt`
- `core/src/commonMain/kotlin/library/Library.kt` (only if a field for the running job is needed)
- `core/src/commonTest/kotlin/library/AvatarsTest.kt` (new)
- `ui/src/commonMain/kotlin/FeedScreen.kt` (one call in the start-up block)

## Steps
Context: read `AGENTS.md`, `docs/adr/0003-extension-trust.md`, `core/src/commonMain/kotlin/library/Entities.kt` (`Subscription`), `SubscriptionDao.kt`, `Merge.kt` (`mergeImport`, used by every import incl. OPML), `Imports.kt`, `Channel.kt` (`supportsCreator`, `channelInfo` for how `creator()` is called and errors are messaged), `Feed.kt` (`refresh()` for the per-source runtime pattern and error message style `e.message ?: e::class.simpleName ?: "error"`), `Library.kt` (`scope`), `core/src/commonTest/kotlin/library/FeedTest.kt` (`refreshMixed`: how a signed test extension is installed) and `TestLibrary.kt` (its scope is `Dispatchers.Unconfined`), `ui/src/commonMain/kotlin/FeedScreen.kt` (`refreshedOnStart` block). `:core` uses explicit API mode. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `SubscriptionDao.kt`: add
   - `@Query("SELECT * FROM subscriptions WHERE avatar IS NULL AND source != 'rss' ORDER BY addedAtMillis DESC") public suspend fun missingAvatars(): List<Subscription>` (use the `RSS_SOURCE` value; a Room query cannot reference the constant, so write `'rss'` and add a `// why:` note pointing at `RSS_SOURCE`).
   - `@Query("UPDATE subscriptions SET avatar = :avatar WHERE source = :source AND creatorId = :creatorId") public suspend fun setAvatar(source: String, creatorId: String, avatar: String)`
   - `@Query("UPDATE subscriptions SET lastError = :error WHERE source = :source AND creatorId = :creatorId") public suspend fun setError(source: String, creatorId: String, error: String?)`
2. `Avatars.kt` (new, package `...core.library`):
   ```kotlin
   public const val AVATAR_CONCURRENCY: Int = 2
   /** Fetches creator() for every subscription without an avatar whose source supports it, at most [AVATAR_CONCURRENCY] at a time; saves each avatar as it arrives. A failing call sets that subscription's lastError. Returns how many avatars were saved. */
   public suspend fun Library.fetchMissingAvatars(): Int
   /** Starts [fetchMissingAvatars] in [Library.scope] unless a run is already going; returns that run. */
   public fun Library.fetchMissingAvatarsLater(): Job
   ```
   - Group `missingAvatars()` by source; skip sources where `supportsCreator(source)` is false. One global `Semaphore(AVATAR_CONCURRENCY)`. Per source, start up to `AVATAR_CONCURRENCY` workers that each open their own runtime (`openRuntime(source)`; null or throwing -> stop that worker quietly; QuickJS runtimes are not shared between coroutines) and pull subscriptions from a shared queue (`Channel` or a synchronized iterator), calling `rt.creator(sub.creatorId)` under the semaphore. Close runtimes in `finally` / `use`.
   - On success with a non-blank `avatar`: `setAvatar(...)`. A null avatar: do nothing. On exception (not `CancellationException`, rethrow that): `setError(source, creatorId, msg)`. Never touch `lastRefreshMillis`, and never clear an existing error on success (a later feed refresh clears it).
   - `fetchMissingAvatarsLater`: keep the running `Job` in a field so concurrent calls return the same job while it is active (an `AtomicReference<Job?>`/`@Volatile` field on `Library`, or a private top-level `WeakHashMap<Library, Job>` guarded by `synchronized`; prefer a small `internal` field in `Library.kt` next to `categorizing`). Catch and drop any exception inside the launched job so a failed sweep never crashes the scope.
3. `Merge.kt`: after the transaction in `mergeImport` returns, call `fetchMissingAvatarsLater()` when `added > 0`, then return the result (the import's own result and timing are unchanged).
4. `FeedScreen.kt`: in the `if (!refreshedOnStart) { ... }` block, also call `library.fetchMissingAvatarsLater()` (once per process, same as the start-up refresh). Touch nothing else in the file.
5. `AvatarsTest.kt` (new): install a signed test extension as `FeedTest.refreshMixed` does, with `manifest().copy(capabilities = setOf(Capability.CREATOR))` and a bundle whose `creator(id)` returns `{ id, name: "N", url: "https://example.org/c", avatar: "https://img/" + id }`, except id `"bad"` which throws. Insert subscriptions for source `test.ext`: `a` and `b` without avatar, `c` with avatar `"keep"`, `bad` without avatar, and an RSS one without avatar.
   - `fetchMissingAvatars()` returns 2; `a`/`b` get `https://img/a`/`https://img/b`; `c` stays `keep`; `bad` keeps a null avatar and gets a non-null `lastError`; the RSS row is untouched (null avatar, null error).
   - A second `fetchMissingAvatars()` only retries `bad` (assert the bundle saw just one call, e.g. count calls in a JS global and expose it through `bad`'s error message, or simply assert the return value is 0 and `a`'s avatar unchanged).
   - `mergeImport(listOf(Subscription("test.ext", "d", "D")))` starts the job: poll with `withTimeout(10_000) { while (db.subscriptions().get("test.ext", "d")?.avatar == null) delay(50) }` and assert `https://img/d`.
   - No concurrency assertion: the cap is enforced by the semaphore in code, and a timing test would be flaky.
6. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*AvatarsTest*' --tests '*ImportsTest*' --tests '*MergeTest*' --tests '*OpmlTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:jvmTest :desktop:compileKotlinJvm
grep -q 'fun Library.fetchMissingAvatars' core/src/commonMain/kotlin/library/Avatars.kt
grep -q 'fetchMissingAvatarsLater' core/src/commonMain/kotlin/library/Merge.kt
grep -q 'fetchMissingAvatarsLater' ui/src/commonMain/kotlin/FeedScreen.kt
```

## Risks
- Tests run the library scope on `Dispatchers.Unconfined`; existing import tests (`ImportsTest`, `MergeTest`, `OpmlTest`) now also start the job. They install no extension for `youtube`, so the job finds no runtime and ends; make sure it never throws into the test or leaves `lastError` on those rows (no runtime = skip, not an error).
- Hundreds of imported subscriptions: the job is throttled to 2 and the extension's own rate limiter (`RateLimitedHttp`/`pacers`) still applies; do not add delays of your own.
- 003.1 builds the failed list on `lastError` and adds DAO methods to `SubscriptionDao.kt` after this merges; keep the new methods grouped at the end of the interface.
- With 001.2 merged, `creator()` results already carry the avatar picked by the user's image quality.
