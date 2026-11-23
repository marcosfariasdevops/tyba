package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File

/** How long a cached channel tab or Explore page stands in for the source (ADR 0062); OFF always asks it. */
public enum class ReusePages(public val minutes: Long) { OFF(0), MIN_15(15), MIN_30(30), HOUR_1(60), HOURS_3(180) }

/** How long a cached channel header or list of Explore sections stands in for the source (ADR 0062); OFF always asks it. */
public enum class ReuseHeaders(public val minutes: Long) { OFF(0), HOURS_6(360), DAY_1(1440), WEEK_1(10080) }

/** Synced, like the cache it governs. */
public val ReusePagesPref: Pref<ReusePages> = enumPref("cache.reusePages", PrefScope.SYNCED, ReusePages.MIN_30)
public val ReuseHeadersPref: Pref<ReuseHeaders> = enumPref("cache.reuseHeaders", PrefScope.SYNCED, ReuseHeaders.DAY_1)

internal suspend fun Library.pagesFreshMillis(): Long = prefValue(ReusePagesPref).minutes * 60_000
internal suspend fun Library.headersFreshMillis(): Long = prefValue(ReuseHeadersPref).minutes * 60_000

/** Cache rows and cache files older than this are deleted. */
public const val CACHE_KEEP_MILLIS: Long = 30 * DAY_MILLIS

// why: Explore pages belong to the source, not to a channel; they share channel_cache, and with it the feed cache's sync, under this owner
internal const val SOURCE_OWNER: String = ""

internal const val SUBTITLES_DIR: String = "subtitles"
internal const val TRANSCRIPTS_DIR: String = "transcripts"

// why: a row that fails to decode (older schema of the JSON) counts as absent
internal suspend inline fun <reified T> Library.cacheGet(source: String, owner: String, key: String): T? {
    val row = db.channelCache().get(source, owner, key) ?: return null
    return decodeCached<T>(row.json)
}

internal inline fun <reified T> decodeCached(json: String): T? = try {
    lenientJson.decodeFromString<T>(json)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

internal suspend inline fun <reified T> Library.cachePut(source: String, owner: String, key: String, value: T) =
    db.channelCache().put(ChannelCacheEntry(source, owner, key, lenientJson.encodeToString(value), clock()))

/** True when the row was written less than [freshMillis] ago; a row from a clock ahead of ours is not fresh. */
internal suspend fun Library.isFresh(source: String, owner: String, key: String, freshMillis: Long): Boolean =
    db.channelCache().get(source, owner, key)?.let { clock() - it.fetchedAtMillis in 0 until freshMillis } == true

/** The cached value while it is fresh, else [fetch]'s answer, stored. A failed fetch stores nothing. */
internal suspend inline fun <reified T> Library.cachedOrFetch(source: String, owner: String, key: String, freshMillis: Long, fetch: () -> T): T {
    val row = db.channelCache().get(source, owner, key)
    if (row != null && clock() - row.fetchedAtMillis in 0 until freshMillis) decodeCached<T>(row.json)?.let { return it }
    return fetch().also { cachePut(source, owner, key, it) }
}

/** Deletes cache rows and cache files older than [CACHE_KEEP_MILLIS]. */
public suspend fun Library.pruneCaches(nowMillis: Long = clock()) {
    val before = nowMillis - CACHE_KEEP_MILLIS
    db.channelCache().deleteFetchedBefore(before)
    withContext(Dispatchers.IO) {
        for (dir in listOf(SUBTITLES_DIR, TRANSCRIPTS_DIR)) {
            File(cacheDir, dir).listFiles()?.filter { it.isFile && it.lastModified() < before }?.forEach { it.delete() }
        }
    }
}

/** A map that keeps the [max] entries used last. */
internal fun <K, V> lruMap(max: Int): MutableMap<K, V> = object : LinkedHashMap<K, V>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>) = size > max
}
