---
id: 001.5
title: Channel core - creator info, uploads, local fallback, unsubscribe
wave: 001
depends_on: []
---

## Goal
Grill Q7, data side: what the channel page (002.1) needs. Creator info and paged uploads from extensions that declare `CREATOR` (`creator()` + `uploads()`); sources without it (RSS, extensions lacking the capability) fall back to the subscription row and that channel's local feed items.

## Scope
In: new `library/Channel.kt`, one query in `FeedDao.kt`, tests.
Not in: UI, the extension API (no change), `Browse.kt` (001.4 owns it; use `openRuntime` directly).

## Files
- `core/src/commonMain/kotlin/library/Channel.kt` (new)
- `core/src/commonMain/kotlin/library/FeedDao.kt`
- `core/src/commonTest/kotlin/library/ChannelTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `Browse.kt` (`subscribe`), `extension/Repos.kt` (`openRuntime`, `InstalledExtension.parsedManifest()`), `extension/Runtime.kt` (`creator`, `uploads`), `extension-api/.../Api.kt` (`Creator`, `Capability.CREATOR`), `FeedDao.kt`, `SubscriptionDao.kt`, `BrowseTest.kt` (test-extension install pattern) and `extension/Fixtures.kt`. Explicit API mode. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `FeedDao.kt`: `observeByCreator(source, creatorId): Flow<List<FeedItem>>` with the same `ORDER BY` as `observe()`.
2. `Channel.kt`:
   ```kotlin
   /** [hasUploads]: the source can page this channel's uploads ([channelUploads]); otherwise show [localChannelItems]. [error]: creator() failed and the rest is from the subscription. */
   public data class ChannelInfo(
       val source: String, val creatorId: String, val name: String,
       val url: String? = null, val avatar: String? = null, val banner: String? = null,
       val description: String? = null, val subscribers: Long? = null,
       val hasUploads: Boolean = false, val error: String? = null,
   )

   public suspend fun Library.supportsCreator(source: String): Boolean   // false for RSS_SOURCE, missing extensions, unreadable manifests
   public suspend fun Library.channelInfo(source: String, creatorId: String, fallbackName: String? = null): ChannelInfo
   public suspend fun Library.channelUploads(source: String, creatorId: String, cursor: String? = null): Page<Item>   // ExtensionRejected when not installed
   public fun Library.localChannelItems(source: String, creatorId: String): Flow<List<FeedItem>>
   public fun Library.subscription(source: String, creatorId: String): Flow<Subscription?>   // from subscriptions().observe()
   public suspend fun Library.unsubscribe(source: String, creatorId: String)   // feed items and group memberships cascade
   ```
   `channelInfo`: start from the subscription row (`name`, `url`, `avatar`) or `fallbackName ?: creatorId`. When `supportsCreator`, call `openRuntime(source)!!.use { it.creator(creatorId) }` and fill every field from `Creator` (keep the subscription's avatar if the creator has none), `hasUploads = true`; on failure (rethrow `CancellationException`) keep the local values with `hasUploads = true` and `error` set.
3. `ChannelTest.kt` (install like `BrowseTest`):
   - `c.ext` with `capabilities = setOf(Capability.CREATOR)` and a bundle whose `creator(id)` returns `{ id, name: "Chan", url: "https://e/c", avatar: "a", banner: "b", description: "d", subscribers: 1200 }` (throws for id `"dead"`) and whose `uploads(id, cursor)` returns one item and `nextCursor: "p2"` without a cursor, one other item and none with it.
   - `creatorChannel`: `channelInfo("c.ext", "ch1")` has every field and `hasUploads`; `channelUploads` pages twice.
   - `creatorFails`: `channelInfo("c.ext", "dead", "Fallback")` → name `Fallback`, `hasUploads`, `error != null`.
   - `noCreatorCapability`: `s.ext` with `SEARCH` only plus a subscription row → name/avatar from the row, `hasUploads == false`; `RSS_SOURCE` likewise.
   - `localItemsAndUnsubscribe`: two subscriptions with feed items; `localChannelItems` returns one channel's only; `subscription()` emits the row, `unsubscribe` removes it and its feed items.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ChannelTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:compileKotlinJvm
grep -q 'fun Library.channelInfo' core/src/commonMain/kotlin/library/Channel.kt
```

## Risks
- `openRuntime` returns null for a missing extension or repo: map that to `hasUploads = false` in `channelInfo` and to `ExtensionRejected` in `channelUploads`.
- Do not edit `Browse.kt`, `BrowseTest.kt` (001.4) or `SubscriptionDao.kt`.
