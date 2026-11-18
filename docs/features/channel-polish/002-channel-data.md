---
id: 002.1
title: Channel data - tabs, tab pages, remote playlists, persistent cache, members-only mapping
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Grill Q2, Q4, Q6, core side. Everything the channel page (003.1) and the members-only marks (003.2) need from `:core`: which tabs a channel shows, one call that pages any tab, a remote playlist call, a persistent stale-while-revalidate cache of the channel header and each tab's first page, and the `Item.membersOnly` flag carried into feed items and play items.

## Scope
In: `library/Channel.kt`, the `Item` -> `FeedItem` mapping in `Feed.kt`, `Item.toPlayItem` in `Browse.kt`, tests.
Not in: UI, `Library.subscribe` behaviour (unchanged; 002.2 adds the group-aware overload in its own file), the schema (001.2 did it), the extension API (001.1 did it).

## Files
- `core/src/commonMain/kotlin/library/Channel.kt`
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonMain/kotlin/library/Browse.kt`
- `core/src/commonTest/kotlin/library/ChannelTest.kt`

## Steps
Context (merged before this wave): `Api.kt` 1.2.0 (`CreatorTab`, `Item.membersOnly`, `Creator.tabs`, `PlaylistRef`, `Post`, `Poll`, `PollChoice`), `ExtensionRuntime.tabItems/playlists/playlist/posts` (001.1); `FeedItem.membersOnly`, `PlayItem.membersOnly`, `ChannelCacheEntry`, `db.channelCache()` (001.2). Read `AGENTS.md`, `docs/adr/0002-extension-format.md` (API 1.2.0 section), `Channel.kt`, `Feed.kt` (`toFeedItem`), `Browse.kt` (`toPlayItem`, `subscribe`), `extension/Repos.kt` (`openRuntime`), `extension/Signing.kt` (`lenientJson`, internal to `:core`), `ChannelTest.kt` (install pattern). Explicit API mode. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Feed.kt` `Item.toFeedItem`: pass `membersOnly = membersOnly` (named argument, last field). `Browse.kt` `Item.toPlayItem(source)`: pass `membersOnly = membersOnly`.
2. `Channel.kt`, types:
   ```kotlin
   // ChannelInfo gains, as its last field:
   /** Tabs the page shows, in order. A creator that reports none gets [CreatorTab.VIDEOS] when [hasUploads]; local-only channels get none. */
   val tabs: List<CreatorTab> = emptyList(),

   /** One page of a channel tab: [items] for Videos/Shorts/Live, [playlists] for Playlists, [posts] for Community. */
   @Serializable
   public data class TabPage(
       val items: List<Item> = emptyList(),
       val playlists: List<PlaylistRef> = emptyList(),
       val posts: List<Post> = emptyList(),
       val nextCursor: String? = null,
   )
   ```
   (`:core` already applies the serialization plugin.)
3. `Channel.kt`, cache keys: `"creator"` holds the `Creator` JSON; `"tab:" + <serial name>` (`tab:videos`, `tab:shorts`, `tab:live`, `tab:playlists`, `tab:community`) holds a `TabPage` JSON. Encode/decode with `lenientJson`; a row that fails to decode counts as absent. Private helpers `cacheGet`/`cachePut` around `db.channelCache()`, `fetchedAtMillis = clock()`.
4. `Channel.kt`, functions:
   ```kotlin
   /** The cached header, or null. hasUploads = true, tabs from the cached Creator (VIDEOS when it had none). */
   public suspend fun Library.cachedChannelInfo(source: String, creatorId: String): ChannelInfo?
   /** The cached first page of [tab], or null. */
   public suspend fun Library.cachedTab(source: String, creatorId: String, tab: CreatorTab): TabPage?
   /** Fetches one page; VIDEOS -> uploads(), SHORTS/LIVE -> tabItems(), PLAYLISTS -> playlists(), COMMUNITY -> posts(). With cursor == null the result replaces the cached first page. ExtensionRejected when the extension is not installed. */
   public suspend fun Library.channelTab(source: String, creatorId: String, tab: CreatorTab, cursor: String? = null): TabPage
   /** One page of a source playlist (opened from the Playlists tab); not cached. */
   public suspend fun Library.remotePlaylist(source: String, playlistId: String, cursor: String? = null): Page<Item>
   ```
   `channelInfo` changes: on success it writes the `Creator` to the cache and sets `tabs = c.tabs.ifEmpty { listOf(CreatorTab.VIDEOS) }`; on failure it returns `cachedChannelInfo(...)?.copy(error = msg)` when a cached header exists (so a failed refresh keeps the cached header and tabs), else the existing `local.copy(hasUploads = true, tabs = listOf(CreatorTab.VIDEOS), error = msg)`. Local-only channels (no `CREATOR`) are unchanged (`tabs` empty). Keep `channelUploads` as is (callers may still use it).
5. `ChannelTest.kt`: extend the `c.ext` bundle (or add a second extension `t.ext` with `CREATOR`) whose `creator("tabs")` returns `tabs: ["videos","shorts","live","playlists","community"]` and implements `tabItems` (echoes the tab in item ids, one item `membersOnly: true`), `playlists`, `playlist`, `posts` (one page with `nextCursor: "p2"`, one without). Cases:
   - `tabsFromCreator`: `channelInfo(..., "tabs").tabs` is the five tabs; the existing `ch1` (no `tabs` key) gives `[VIDEOS]`; RSS gives `[]`.
   - `channelTabRoutes`: each tab returns the right list (`items` for VIDEOS/SHORTS/LIVE, `playlists`, `posts`) and cursor; `remotePlaylist` pages.
   - `cacheStaleWhileRevalidate`: before any fetch `cachedChannelInfo` and `cachedTab` are null; after `channelInfo` + `channelTab(VIDEOS)` both return the fetched values; a `channelTab(VIDEOS, cursor = "p2")` call does not overwrite the cached first page; `creator("flaky")` succeeds on its first call and throws after (count calls with `store.get`/`store.set`: the store persists across runtimes), so the second `channelInfo(..., "flaky")` returns the cached name and tabs with `error != null`.
   - `membersOnlyMapping`: `subscribe("t.ext", CreatorRef("tabs", "T"))` (its `uploads` returns a members-only item) stores a `FeedItem` with `membersOnly == true`; `Item(...membersOnly = true).toPlayItem("s").membersOnly` is true.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ChannelTest*' --tests '*BrowseTest*' --tests '*FeedTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:compileKotlinJvm
grep -q 'fun Library.channelTab' core/src/commonMain/kotlin/library/Channel.kt
grep -q 'fun Library.cachedChannelInfo' core/src/commonMain/kotlin/library/Channel.kt
grep -q 'fun Library.cachedTab' core/src/commonMain/kotlin/library/Channel.kt
grep -q 'fun Library.remotePlaylist' core/src/commonMain/kotlin/library/Channel.kt
grep -q 'membersOnly = membersOnly' core/src/commonMain/kotlin/library/Feed.kt
grep -q 'membersOnly = membersOnly' core/src/commonMain/kotlin/library/Browse.kt
```

## Risks
- Do not change `Library.subscribe` in `Browse.kt` (002.2 builds on its current behaviour from a new file) or touch any UI file (002.2 edits `ChannelScreen.kt` and `BrowseScreen.kt` in this wave).
- `ChannelInfo` is constructed positionally in `ChannelTest`; `tabs` goes last with a default so existing assertions still compile. The existing `creatorChannel` equality assertion now needs `tabs = listOf(CreatorTab.VIDEOS)`; update it.
- Writing the cache on every successful open is one small upsert per call; no TTL by design (grill assumptions).
