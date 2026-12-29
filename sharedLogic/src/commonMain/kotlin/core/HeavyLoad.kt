package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Address
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HOUR_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.serialization.Serializable

/** A source with more subscriptions than this is under heavy load from the start of every round. */
public const val HEAVY_SUBSCRIPTIONS: Int = 300

/** Refusals (429/503) in one round from which the Pacer counts as having backed off repeatedly. */
public const val HEAVY_REFUSALS: Int = 3

/** Heavy load: more than [HEAVY_SUBSCRIPTIONS] subscriptions, [HEAVY_REFUSALS] or more refusals in the round, or more than 10% of its calls failed. */
public fun heavyLoad(subscriptions: Int, refusals: Int, attempted: Int, failed: Int): Boolean = subscriptions > HEAVY_SUBSCRIPTIONS || refusals >= HEAVY_REFUSALS || (attempted > 0 && failed * 10 > attempted)

/** One quality lower, never below the lowest. */
public fun ImageQuality.stepDown(): ImageQuality = ImageQuality.entries[(ordinal - 1).coerceAtLeast(0)]

/** Thumbnails one quality step below what applies now (which already holds the Data saver choice, so Data saver stays the ceiling); avatars and banners unchanged. */
public fun ImagePrefs.underHeavyLoad(): ImagePrefs = copy(quality = quality + (ImageKind.THUMBNAIL to this[ImageKind.THUMBNAIL].stepDown()))

/** The calls of one hour to one address ([Address]). */
@Serializable
public data class AddressCount(val host: String, val path: String, val calls: Int, val refusals: Int = 0, val failures: Int = 0, val answerMillis: Long = 0)

/** Calls and refusals counted in one hour, starting at [hour] (epoch millis). */
@Serializable
public data class HourCount(
    val hour: Long,
    val calls: Int,
    val refusals: Int,
    val failures: Int = 0,
    val answerMillis: Long = 0,
    val addresses: List<AddressCount> = emptyList(),
) {
    public fun toCallCount(): CallCount = CallCount(calls, refusals, failures, answerMillis, addresses.associate { Address(it.host, it.path) to CallCount(it.calls, it.refusals, it.failures, it.answerMillis) })
}

/** What did not answer when a round asked a source and heard nothing: the [SOURCE], or either it or the device's own connection ([UNSURE]). */
@Serializable
public enum class Silent { UNSURE, SOURCE }

/**
 * What the device knows about refreshing one source: calls by hour (last 24 h), whether it is under heavy load,
 * the last round (failures, channels skipped by upload cadence), the last round that checked every subscription, when a source limit lets it
 * retry, whether it was [silent] in the last round, and by the hash code of their id its channels that did not answer when last asked
 * ([hanging]) and its RSS feeds that were [large] when last read (null: no round has noted that yet).
 */
@Serializable
public data class SourceStats(
    val hours: List<HourCount> = emptyList(),
    val heavy: Boolean = false,
    val lastRoundMillis: Long? = null,
    val lastFullRefreshMillis: Long? = null,
    val failures: Int = 0,
    val skippedByCadence: Int = 0,
    val retryAtMillis: Long? = null,
    val silent: Silent? = null,
    val hanging: Set<Int> = emptySet(),
    val large: Set<Int>? = null,
)

/** [count] added to the hour of [now]; hours older than 24 h dropped. */
public fun SourceStats.withCalls(count: CallCount, now: Long): SourceStats {
    val hour = now - now % HOUR_MILLIS
    val kept = hours.filter { it.hour > now - DAY_MILLIS }
    if (count == CallCount()) return copy(hours = kept)
    val current = kept.firstOrNull { it.hour == hour } ?: HourCount(hour, 0, 0)
    val sum = current.toCallCount() + count
    val addresses = sum.addresses.map { (a, c) -> AddressCount(a.host, a.path, c.calls, c.refusals, c.failures, c.answerMillis) }
    val merged = HourCount(hour, sum.calls, sum.refusals, sum.failures, sum.answerMillis, addresses)
    return copy(hours = (kept.filter { it.hour != hour } + merged).sortedBy { it.hour })
}

/** Calls and refusals in the 24 h before [now]. */
public fun SourceStats.last24h(now: Long): CallCount = hours.filter { it.hour > now - DAY_MILLIS }.fold(CallCount()) { acc, h -> acc + h.toCallCount() }

// why: stats describe this device's traffic, so they carry the device prefix and backups leave them out
public fun sourceStatsPref(source: String): Pref<SourceStats> = Pref(
    "${DEVICE_PREFIX}updates.stats.$source",
    PrefScope.DEVICE,
    SourceStats(),
    { lenientJson.encodeToString(SourceStats.serializer(), it) },
) { runCatching { lenientJson.decodeFromString(SourceStats.serializer(), it) }.getOrNull() }

/**
 * The thumbnail quality that applies now to [source]'s images: the setting, the Data saver one while metered, one step lower under heavy load
 * (as the fetch does). Read from the settings held in memory, so a list of cards runs no query per card (#434).
 */
public fun PrefStore.thumbnailQuality(source: String, metered: Flow<Boolean>): Flow<ImageQuality> = combine(prefRows.filterNotNull(), metered) { rows, m -> thumbnailQuality(rows, m, source) }.distinctUntilChanged()

/** [thumbnailQuality] without waiting, for a card's first frame: the default until the settings have loaded. */
public fun PrefStore.thumbnailQualityNow(source: String, metered: Boolean): ImageQuality = thumbnailQuality(prefRows.value, metered, source)

private fun thumbnailQuality(rows: Map<String, String>?, metered: Boolean, source: String): ImageQuality {
    val q = (if (metered) rows.read(meteredImagePref(ImageKind.THUMBNAIL)) else null) ?: rows.read(imageQualityPref(ImageKind.THUMBNAIL))
    return if (heavyNow(source, { rows.read(sourceStatsPref(source)) }, { 0 })) q.stepDown() else q
}

// why: the one heavy-load rule between rounds; the lambdas keep RSS and a stored heavy flag from costing a read
internal inline fun heavyNow(source: String, stats: () -> SourceStats, subscriptions: () -> Int): Boolean = source != RSS_SOURCE && (stats().heavy || subscriptions() > HEAVY_SUBSCRIPTIONS)
