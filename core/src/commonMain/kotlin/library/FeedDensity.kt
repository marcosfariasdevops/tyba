package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** How a media list lays out: cards in a grid or rows in a [list], in [columns] columns, or as many as fit the window when null. */
public data class FeedDensity(val list: Boolean = false, val columns: Int? = null) {
    public companion object {
        public val AUTO: FeedDensity = FeedDensity()
        public val LIST: FeedDensity = FeedDensity(list = true)
    }

    /** The stored form: `GRID:AUTO`, `LIST:3`. */
    public fun encode(): String = (if (list) "LIST" else "GRID") + ":" + (columns?.toString() ?: "AUTO")
}

// why: the `device.` prefix keeps these out of backups, because a phone and a desktop want different layouts
public enum class LayoutScreen(public val setting: String, public val default: FeedDensity) {
    FEED("device.feed.density", FeedDensity.AUTO),
    HISTORY("device.history.density", FeedDensity.AUTO),
    DOWNLOADS("device.downloads.density", FeedDensity.AUTO),
    BROWSE("device.browse.density", FeedDensity.AUTO),
}

public const val FEED_AUTO_CARD_DP: Int = 260
public const val FEED_MIN_CARD_DP: Int = 200
public const val FEED_MAX_GRID: Int = 8
public const val LIST_AUTO_COLUMN_DP: Int = 480
public const val LIST_MIN_COLUMN_DP: Int = 360
public const val FEED_MAX_LIST: Int = 4

// why: the names before the grid/list split (AUTO, ONE..FOUR, LIST) still sit in existing settings
private val legacy = mapOf("AUTO" to FeedDensity.AUTO, "ONE" to FeedDensity(columns = 1), "TWO" to FeedDensity(columns = 2), "THREE" to FeedDensity(columns = 3), "FOUR" to FeedDensity(columns = 4), "LIST" to FeedDensity.LIST)

public fun parseFeedDensity(value: String?, default: FeedDensity = FeedDensity.AUTO): FeedDensity {
    if (value == null) return default
    legacy[value]?.let { return it }
    val mode = value.substringBefore(':')
    val count = value.substringAfter(':', "")
    if (mode != "GRID" && mode != "LIST") return default
    val columns = if (count == "AUTO") null else count.toIntOrNull()?.takeIf { it >= 1 } ?: return default
    return FeedDensity(mode == "LIST", columns)
}

/** The most columns that stay comfortable in [widthDp]: cards no narrower than ~200dp, list rows no narrower than ~360dp. */
public fun maxColumns(list: Boolean, widthDp: Int): Int =
    if (list) (widthDp / LIST_MIN_COLUMN_DP).coerceIn(1, FEED_MAX_LIST) else (widthDp / FEED_MIN_CARD_DP).coerceIn(1, FEED_MAX_GRID)

/** Columns for [widthDp] of available width: auto fits ~260dp cards or ~480dp list columns (at most three); a fixed count never exceeds [maxColumns]. */
public fun feedColumns(density: FeedDensity, widthDp: Int): Int = density.columns?.coerceIn(1, maxColumns(density.list, widthDp))
    ?: if (density.list) (widthDp / LIST_AUTO_COLUMN_DP).coerceIn(1, 3) else (widthDp / FEED_AUTO_CARD_DP).coerceIn(1, FEED_MAX_GRID)

public fun Library.density(screen: LayoutScreen): Flow<FeedDensity> = db.settings().observe(screen.setting).map { parseFeedDensity(it, screen.default) }

public suspend fun Library.setDensity(screen: LayoutScreen, density: FeedDensity): Unit = db.settings().put(Setting(screen.setting, density.encode()))
