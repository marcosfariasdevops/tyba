---
id: 001.1
title: Source cache as typed entries with one read and one freshness rule
wave: 001
depends_on: []
---

## Goal
`core/.../library/SourceCache.kt` is a bag of generic helpers (`cacheGet`, `cachePut`, `isFresh`, `cachedOrFetch`) and every caller invents its own key, owner and reuse window: `"creator"` in `Channel.kt:54,104,107`, `tab.cacheKey()` in `Channel.kt:41-47,58,70` and `ChannelTabs.kt:188`, `"explore:sections"` and `"explore:feed:$section"` under `SOURCE_OWNER = ""` in `ExploreSession.kt:171,174`. Fresh-then-read is hand-rolled with two DB reads (`Channel.kt:104` calls `isFresh` and then `cachedChannelInfo`; `ChannelTabs.start` calls `cached(tab)` and then `fresh(tab)`, `ChannelTabs.kt:151-152,188`).

Deepen it into typed cache entries (channel header, channel tab, Explore sections, Explore page) that own key, owner, window and decode, read with ONE `channelCache().get` per lookup. One freshness rule (written less than the window ago, and a row from a clock ahead of ours is not fresh, ADR 0062) is shared with `SearchCache.isFresh` (`SearchCache.kt:16-17`, which lacks the future guard today). Unsubscribing deletes that channel's `channel_cache` rows (`ChannelCacheDao.deleteChannel` has no production caller today).

## Scope
In scope:
- `SourceCache.kt`: the entry type, its four factories, one-read lookup, write, fetch-through, the shared `isFresh` rule; the old generic helpers go.
- `Channel.kt`, `ChannelTabs.kt`, `ExploreSession.kt`: use the entries; `ChannelTabs` takes one `cached` lambda that returns the page with its freshness (no separate `fresh` lambda).
- `SearchCache.kt`: `isFresh` uses the shared rule (behaviour fix, grill decision 3).
- `Subscriptions.kt`: `Subscriptions.remove` deletes the channel's cache rows in its transaction (behaviour fix).

Frozen (grill decision 2): the stored key strings and owners must stay byte-identical so existing rows are found: header `(source, creatorId, "creator")`; tab `(source, creatorId, "tab:videos" | "tab:shorts" | "tab:live" | "tab:playlists" | "tab:community")`; Explore sections `(sourceKey, "", "explore:sections")`; Explore page `(sourceKey, "", "explore:feed:<sectionId>")`. JSON encoding stays `lenientJson`. No Room schema change, no new DAO query.

Not in scope (siblings own these files; do not edit them):
- `core/.../library/Library.kt`, `Startup.kt`, `testing/.../TestLibrary.kt` (001.7).
- `core/.../library/Creators.kt` (001.5), `ui/.../ChannelScreen.kt` (keeps calling `cachedChannelInfo`, whose signature stays).
- `pruneCaches`, `ReusePages`/`ReuseHeaders` prefs and their keys, `lruMap`: unchanged (they stay in `SourceCache.kt`).

## Files
- `core/src/commonMain/kotlin/library/SourceCache.kt`
- `core/src/commonMain/kotlin/library/SearchCache.kt`
- `core/src/commonMain/kotlin/library/Channel.kt`
- `core/src/commonMain/kotlin/library/ChannelTabs.kt`
- `core/src/commonMain/kotlin/library/ExploreSession.kt`
- `core/src/commonMain/kotlin/library/Subscriptions.kt`
- `core/src/commonTest/kotlin/library/SourceCacheTest.kt`
- `core/src/commonTest/kotlin/library/SearchCacheTest.kt`
- `core/src/commonTest/kotlin/library/ChannelTabsTest.kt`
- `core/src/commonTest/kotlin/library/SubscriptionsTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. `SourceCache.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`). Keep lines 1-30 (prefs, `CACHE_KEEP_MILLIS`, `SUBTITLES_DIR`, `TRANSCRIPTS_DIR`), `pruneCaches` and `lruMap`. Replace `pagesFreshMillis`/`headersFreshMillis` (`:20-21`), `SOURCE_OWNER` (`:26-27`), `cacheGet`, `decodeCached`, `cachePut`, `isFresh`, `cachedOrFetch` (`:32-58`) with:
   ```kotlin
   /** The one freshness rule (ADR 0062): written less than [windowMillis] ago; a row from a clock ahead of ours is not fresh. */
   internal fun isFresh(writtenAtMillis: Long, nowMillis: Long, windowMillis: Long): Boolean = nowMillis - writtenAtMillis in 0 until windowMillis

   /** Which reuse setting governs a kind of cached row. */
   internal enum class CacheWindow { HEADERS, PAGES }

   /** A cached value and whether it is still within its reuse window. */
   public data class Cached<T>(val value: T, val fresh: Boolean)

   /**
    * One kind of channel_cache row: where it is stored ([source], [owner], [key], frozen strings that existing rows are found by), which
    * reuse window applies, and how its JSON reads. Made only by the factories below.
    */
   internal class CacheEntry<T> private constructor(
       val source: String, val owner: String, val key: String, val window: CacheWindow, val serializer: KSerializer<T>,
   ) {
       companion object {
           /** A channel page's header (the source's Creator), reused for [ReuseHeadersPref]. */
           fun channelHeader(source: String, creatorId: String): CacheEntry<Creator>
           /** The first page of one channel tab, reused for [ReusePagesPref]. */
           fun channelTab(source: String, creatorId: String, tab: CreatorTab): CacheEntry<TabPage>
           // why: Explore pages belong to the source, not to a channel; they share channel_cache, and with it the feed cache's sync, under the owner ""
           /** A source's Explore sections, reused for [ReuseHeadersPref]. */
           fun exploreSections(sourceKey: String): CacheEntry<List<FeedSection>>
           /** The first page of one Explore section, reused for [ReusePagesPref]. */
           fun explorePage(sourceKey: String, sectionId: String): CacheEntry<Page<Item>>
       }
   }

   /** [entry]'s value with its freshness, in one read; null when there is no row or it no longer decodes (an older JSON shape counts as absent). */
   internal suspend fun <T> Library.read(entry: CacheEntry<T>): Cached<T>?
   /** Stores [value] for [entry], stamped with [Library.clock]. */
   internal suspend fun <T> Library.write(entry: CacheEntry<T>, value: T)
   /** The cached value while it is fresh, else [fetch]'s answer, stored. A failed fetch stores nothing. One read. */
   internal suspend fun <T> Library.cachedOrFetch(entry: CacheEntry<T>, fetch: suspend () -> T): T
   ```
   Rules: the window in millis is `prefValue(ReuseHeadersPref).minutes * 60_000` for HEADERS and `prefValue(ReusePagesPref).minutes * 60_000` for PAGES (OFF gives 0, so nothing is fresh). `read` does exactly one `db.channelCache().get(source, owner, key)`, decodes with `lenientJson.decodeFromString(entry.serializer, row.json)` (catch `Exception` to null, rethrow `CancellationException`), and sets `fresh = isFresh(row.fetchedAtMillis, clock(), windowMillis)`. `write` encodes with `lenientJson.encodeToString(entry.serializer, value)`. Move `CreatorTab.cacheKey()` from `Channel.kt:41-47` here as a private function used only by `channelTab` (same strings). Factories use `serializer<T>()` (kotlinx.serialization) or the types' own `serializer()`; check `FeedSection`, `Page`, `Item`, `Creator` in `extension-api` are `@Serializable` (they are cached today, so they are).
3. `SearchCache.kt:16-17`: `isFresh(query, source)` becomes `entries[query to source]?.let { isFresh(it.fetchedAtMillis, now(), ttlMillis) } == true`.
4. Callers:
   - `Channel.kt`: `cachedChannelInfo` (`:53-54`) = `read(CacheEntry.channelHeader(source, creatorId))?.value?.toInfo(source)?.copy(creatorId = creatorId)`; `cachedTab` (`:57-58`) = `read(CacheEntry.channelTab(...))?.value` (both keep their public signatures). `channelTab` (`:70`) writes with `write(CacheEntry.channelTab(...), page)`. `channelInfo` (`:99-117`): read the header entry ONCE before the fetch; if `cached?.fresh == true` return it as today (`it.copy(avatar = it.avatar ?: local.avatar)`); after a successful fetch `write(...)`; in the `catch` fall back to that same `cached` value (`.copy(error = msg)`), not a second read. Keep the `// why:` comment at `:103`.
   - `ChannelTabs.kt`: the constructor parameter `cached: suspend (CreatorTab) -> TabPage?` becomes `cached: suspend (CreatorTab) -> Cached<TabPage>?` and the `fresh` parameter (`:57-58`) goes. `start` (`:148-159`): `val c = cached(tab)`; `if (c != null && c.fresh) { change(tab) { it.copy(page = c.value, cursor = c.value.nextCursor) }; return@launch }`; then `change(tab) { it.copy(page = c?.value) }` and `load(tab, more = false)`. `Library.channelTabs` (`:185-189`) passes `{ read(CacheEntry.channelTab(source, creatorId, it)) }` and drops `fresh =`.
   - `ExploreSession.kt:171-174`: `cachedOrFetch(CacheEntry.exploreSections(key)) { ... }` and `cachedOrFetch(CacheEntry.explorePage(key, section)) { fetch() }` (still only when `cursor == null`). Keep the `// why:` comment at `:170`.
5. `Subscriptions.kt` `remove` (`:50-60`): inside the same `immediateTransaction`, after `db.subscriptions().delete(source, creatorId)`, call `db.channelCache().deleteChannel(source, creatorId)`. Update the KDoc at `:50` ("Feed items, memberships and the channel's cached pages go with the row; ...").
6. Tests.
   - `SourceCacheTest.kt`: port the existing cases to entries (`aFreshRowStandsInForTheSourceAndAStaleOneIsFetchedAgain` with `ReusePagesPref` set so the window is known, `aRowFromAClockAheadOfOursIsNotFresh`, `aFailedFetchStoresNothing`, `pruneDropsRowsAndFilesPastTheKeepTime`, `lruMapKeepsTheEntriesUsedLast`, `reuseOffAlwaysAsksTheSource`). New: `entriesKeepTheStoredKeys`: write each of the four entries and assert the raw row is at `db.channelCache().get(...)` with the frozen (source, owner, key) listed in Scope, for all five tabs; `aRowStoredBeforeIsFound`: put a raw `ChannelCacheEntry(source, creatorId, "creator", <Creator json>, now)` through the DAO and read it through `CacheEntry.channelHeader` (fresh, decoded); `aRowThatNoLongerDecodesIsAbsent`: raw row with json `"{not json"` reads as null; `headersAndPagesUseTheirOwnWindow`: `ReuseHeadersPref = HOURS_6`, `ReusePagesPref = MIN_15`, a header and a tab written at t, read at t + 20 min: header fresh, tab stale; `isFreshRule`: `isFresh(1000, 1000, 1)` true, `isFresh(1000, 1001, 1)` false, `isFresh(1000, 999, 10)` false.
   - `SearchCacheTest.kt`: `anEntryStampedInTheFutureIsNotFresh`: `var now = 1_000L; val c = SearchCache({ now }); c.put("q", "a.ext", emptyList(), null); now = 990; assertFalse(c.isFresh("q", "a.ext"))`.
   - `ChannelTabsTest.kt`: `Fixture` passes `{ cache[it]?.let { p -> Cached(p, fresh) } }` and drops `fresh = { fresh }`; existing cases keep their assertions.
   - `SubscriptionsTest.kt`: `unsubscribingDropsTheChannelsCachedPages`: two subscriptions, header and tab rows for both plus an Explore row (owner ""), `subscriptions.remove` one: its rows are gone, the other channel's and the Explore row stay.
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*SourceCacheTest*' --tests '*SearchCacheTest*' --tests '*ChannelTabsTest*' --tests '*ChannelTest*' --tests '*ExploreSessionTest*' --tests '*SubscriptionsTest*' --tests '*DatabaseTest*' --tests '*MigrationTest*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -rnE 'cacheGet|cachePut|headersFreshMillis|pagesFreshMillis|SOURCE_OWNER|decodeCached' core/src
! grep -n 'fresh = ' core/src/commonMain/kotlin/library/ChannelTabs.kt
test "$(grep -c 'channelCache().get(' core/src/commonMain/kotlin/library/SourceCache.kt)" = 1
! grep -rn 'channelCache()' core/src/commonMain/kotlin/library/Channel.kt core/src/commonMain/kotlin/library/ChannelTabs.kt core/src/commonMain/kotlin/library/ExploreSession.kt
grep -q 'deleteChannel(source, creatorId)' core/src/commonMain/kotlin/library/Subscriptions.kt
grep -q 'isFresh(it.fetchedAtMillis' core/src/commonMain/kotlin/library/SearchCache.kt
```

## Risks
- Behaviour changes by design: a search entry stamped in the future is no longer fresh; unsubscribing deletes the channel's `channel_cache` rows, and since `channel_cache` is synced (`Tables.kt:120`, `SyncType.FEED`) the delete travels to the other devices like any row delete. Explore rows (owner `""`) are never touched by an unsubscribe.
- `ChannelTabs` is public; its constructor change is source-breaking only for `ChannelTabsTest` and `Library.channelTabs` (grep shows no other caller). `Cached` must be public because it appears in that constructor.
- A wrong key string silently orphans every stored row; the `entriesKeepTheStoredKeys` and `aRowStoredBeforeIsFound` tests guard it.
- Siblings: 001.2 owns `GroupsScreen.kt` and `GroupDraft*`; 001.3 owns `core/.../player/*` and the player UI; 001.4 owns `AdaptiveLayout.kt`, `LibraryScreen.kt`, `SettingsScreen.kt`, `BookmarkPages.kt`; 001.5 owns `FeedScreen.kt`, `SubscriptionsScreen.kt`, `Creators.kt`, `CreatorsTest.kt`; 001.6 owns `core/.../diagnostics/*`; 001.7 owns `core/.../sync/*`, `Library.kt`, `Startup.kt`, both `OpenLibrary.kt`, `TestLibrary.kt`, the app entry points. Do not edit them.
