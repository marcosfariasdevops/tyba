package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import okio.Path

/** How long a cached channel tab or Explore page stands in for the source (docs/network.md); OFF always asks it. */
public enum class ReusePages(public val minutes: Long) { OFF(0), MIN_15(15), MIN_30(30), HOUR_1(60), HOURS_3(180) }

/** How long a cached channel header or list of Explore sections stands in for the source (docs/network.md); OFF always asks it. */
public enum class ReuseHeaders(public val minutes: Long) { OFF(0), HOURS_6(360), DAY_1(1440), WEEK_1(10080) }

/** Synced, like the cache it governs. */
public val ReusePagesPref: Pref<ReusePages> = enumPref("cache.reusePages", PrefScope.SYNCED, ReusePages.MIN_30)
public val ReuseHeadersPref: Pref<ReuseHeaders> = enumPref("cache.reuseHeaders", PrefScope.SYNCED, ReuseHeaders.DAY_1)

/** Cache rows and cache files older than this are deleted. */
public const val CACHE_KEEP_MILLIS: Long = 30 * DAY_MILLIS

internal const val SUBTITLES_DIR: String = "subtitles"
internal const val TRANSCRIPTS_DIR: String = "transcripts"

/** The one freshness rule (docs/network.md): written less than [windowMillis] ago; a row from a clock ahead of ours is not fresh. */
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
    val source: String,
    val owner: String,
    val key: String,
    val window: CacheWindow,
    val serializer: KSerializer<T>,
) {
    companion object {
        /** A channel page's header (the source's Creator), reused for [ReuseHeadersPref]. */
        fun channelHeader(source: String, creatorId: String): CacheEntry<Creator> = CacheEntry(source, creatorId, "creator", CacheWindow.HEADERS, Creator.serializer())

        /** The first page of one channel tab, reused for [ReusePagesPref]. */
        fun channelTab(source: String, creatorId: String, tab: CreatorTab): CacheEntry<TabPage> = CacheEntry(source, creatorId, tabKey(tab), CacheWindow.PAGES, TabPage.serializer())

        // why: a series id is stored as the owner, so unsubscribing (which clears the owner's rows) clears its cache too, except the series of a saved work

        /** A series' header with its sections, reused for [ReuseHeadersPref]. */
        fun series(source: String, seriesId: String): CacheEntry<Series> = CacheEntry(source, seriesId, "series", CacheWindow.HEADERS, Series.serializer())

        /** The first page of one section's entries, reused for [ReusePagesPref]. */
        fun section(source: String, seriesId: String, sectionId: String): CacheEntry<Page<Item>> = CacheEntry(source, seriesId, "season:$sectionId", CacheWindow.PAGES, Page.serializer(Item.serializer()))

        // why: the item id is the owner like a series' rows are; page URLs of some sources expire, so the short [ReusePagesPref] window governs them

        /** A comic chapter's page images (API 1.26.0), reused for [ReusePagesPref]. */
        fun pages(source: String, itemId: String): CacheEntry<Pages> = CacheEntry(source, itemId, "pages", CacheWindow.PAGES, Pages.serializer())

        // why: Explore pages belong to the source, not to a channel; they share channel_cache, and with it the feed cache's sync, under the owner ""

        /** A source's Explore sections, reused for [ReuseHeadersPref]. */
        fun exploreSections(sourceKey: String): CacheEntry<List<FeedSection>> = CacheEntry(sourceKey, "", "explore:sections", CacheWindow.HEADERS, ListSerializer(FeedSection.serializer()))

        /** The first page of one Explore section, reused for [ReusePagesPref]. */
        fun explorePage(sourceKey: String, sectionId: String): CacheEntry<Page<Item>> = CacheEntry(sourceKey, "", "explore:feed:$sectionId", CacheWindow.PAGES, Page.serializer(Item.serializer()))

        private fun tabKey(tab: CreatorTab) = "tab:" + when (tab) {
            CreatorTab.VIDEOS -> "videos"
            CreatorTab.SHORTS -> "shorts"
            CreatorTab.LIVE -> "live"
            CreatorTab.PLAYLISTS -> "playlists"
            CreatorTab.COMMUNITY -> "community"
        }
    }
}

/** Deletes cache rows and cache files older than [CACHE_KEEP_MILLIS], including cached text variants. */
public suspend fun pruneCaches(cache: ChannelCacheDao, variants: TextVariantDao, cacheDir: Path, ioDispatcher: CoroutineDispatcher, nowMillis: Long) {
    val before = nowMillis - CACHE_KEEP_MILLIS
    cache.deleteFetchedBefore(before)
    variants.deleteFetchedBefore(before)
    pruneCacheFiles(cacheDir, ioDispatcher, before)
}

private suspend fun pruneCacheFiles(cacheDir: Path, ioDispatcher: CoroutineDispatcher, before: Long) {
    withContext(ioDispatcher) {
        for (dir in listOf(SUBTITLES_DIR, TRANSCRIPTS_DIR)) {
            val fs = systemFileSystem()
            fs.listOrNull(cacheDir / dir)?.forEach { f ->
                val meta = fs.metadataOrNull(f)
                if (meta?.isRegularFile == true && (meta.lastModifiedAtMillis ?: 0L) < before) {
                    val _ = runCatching { fs.delete(f, mustExist = false) }
                }
            }
        }
    }
}

/** A map that keeps the [max] entries used last. */
internal fun <K, V> lruMap(max: Int): MutableMap<K, V> = LruMap(max)

// why: the common LinkedHashMap has no access order, so a read moves its entry to the end and a write drops the first one past [max]
private class LruMap<K, V>(private val max: Int, private val map: LinkedHashMap<K, V> = LinkedHashMap()) : MutableMap<K, V> by map {
    override fun get(key: K): V? {
        if (key !in map) return null
        val value = map.getValue(key)
        map.remove(key)
        map[key] = value
        return value
    }

    override fun put(key: K, value: V): V? {
        val previous = map.remove(key)
        map[key] = value
        if (map.size > max) map.remove(map.keys.first())
        return previous
    }

    override fun putAll(from: Map<out K, V>) = from.forEach { (key, value) -> put(key, value) }
}
