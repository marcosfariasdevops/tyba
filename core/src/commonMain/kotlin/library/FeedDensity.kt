package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** How the feed lays out its items. [columns] is null for the two that are not a fixed grid. */
public enum class FeedDensity(public val columns: Int?) { AUTO(null), ONE(1), TWO(2), THREE(3), FOUR(4), LIST(null) }

/** Device-only (the `device.` prefix keeps it out of backups): a phone and a desktop want different layouts. */
public const val FEED_DENSITY_SETTING: String = "device.feed.density"
public const val FEED_AUTO_CARD_DP: Int = 260
public const val FEED_MIN_CARD_DP: Int = 150

public fun parseFeedDensity(value: String?): FeedDensity = FeedDensity.entries.firstOrNull { it.name == value } ?: FeedDensity.AUTO

/** Grid columns for [widthDp] of available width: AUTO fits ~260dp cards, a fixed count never makes a card narrower than ~150dp, LIST is one. */
public fun feedColumns(density: FeedDensity, widthDp: Int): Int = when (density) {
    FeedDensity.LIST -> 1
    FeedDensity.AUTO -> (widthDp / FEED_AUTO_CARD_DP).coerceAtLeast(1)
    else -> density.columns!!.coerceAtMost((widthDp / FEED_MIN_CARD_DP).coerceAtLeast(1))
}

public fun Library.feedDensity(): Flow<FeedDensity> = db.settings().observe(FEED_DENSITY_SETTING).map(::parseFeedDensity)

public suspend fun Library.setFeedDensity(density: FeedDensity): Unit = db.settings().put(Setting(FEED_DENSITY_SETTING, density.name))
