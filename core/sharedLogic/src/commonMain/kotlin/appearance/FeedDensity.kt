package io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

/**
 * A screen with a layout of its own: [setting] is its key, [autoCardDp] and [minCardDp] how wide its card is, and [gridColumns] how few and how many of them its grid has;
 * a [rowCard] holds its text beside its picture, so one alone fits a phone.
 */
// why: the `device.` prefix keeps these out of backups, because a phone and a desktop want different layouts
public enum class LayoutScreen(
    public val setting: String,
    public val default: FeedDensity,
    public val autoCardDp: Int = FEED_AUTO_CARD_DP,
    public val minCardDp: Int = FEED_MIN_CARD_DP,
    public val rowCard: Boolean = false,
    public val gridColumns: IntRange = 1..FEED_MAX_GRID,
) {
    FEED("device.feed.density", FeedDensity.AUTO),
    FEED_COMICS("device.feed.comics.density", FeedDensity.AUTO, COMIC_AUTO_CARD_DP, COMIC_MIN_CARD_DP),
    HISTORY("device.history.density", FeedDensity.AUTO),
    DOWNLOADS("device.downloads.density", FeedDensity.LIST),
    BROWSE("device.browse.density", FeedDensity.AUTO),
    CHANNEL("device.channel.density", FeedDensity.AUTO),
    REMOTE_PLAYLIST("device.remotePlaylist.density", FeedDensity.AUTO),
    PLAYLISTS("device.playlists.density", FeedDensity.AUTO, PLAYLIST_AUTO_CARD_DP, PLAYLIST_MIN_CARD_DP),
    PLAYLIST("device.playlist.density", FeedDensity.LIST),
    SUBSCRIPTIONS("device.subscriptions.density", FeedDensity.AUTO, FOLLOW_AUTO_CARD_DP, FOLLOW_MIN_CARD_DP, rowCard = true),
    GROUPS("device.groups.density", FeedDensity.AUTO, PLAYLIST_AUTO_CARD_DP, PLAYLIST_MIN_CARD_DP),
    SERIES("device.series.density", FeedDensity.AUTO),
    SEARCH("device.search.density", FeedDensity.LIST),
    LIBRARY("device.library.density", FeedDensity.AUTO, WORK_AUTO_CARD_DP, WORK_MIN_CARD_DP, gridColumns = 2..WORK_MAX_GRID),
    LIBRARY_VIDEOS("device.library.videos.density", FeedDensity.LIST),
    ;

    // why: grill 1: the existing Browse value is their default until they pick one
    public val fallback: LayoutScreen? get() = when (this) {
        CHANNEL, REMOTE_PLAYLIST -> BROWSE

        // why: these pages had the layout of a playlist's contents before one of their own
        LIBRARY_VIDEOS -> PLAYLIST

        else -> null
    }
}

public const val PLAYLIST_AUTO_CARD_DP: Int = 300
public const val PLAYLIST_MIN_CARD_DP: Int = 240

/** A follow's card has an avatar, a name and two buttons on one line. */
public const val FOLLOW_AUTO_CARD_DP: Int = 304
public const val FOLLOW_MIN_CARD_DP: Int = 260

/** The Comics feed's cover cards are portrait pages, so they fit narrower than a video card: auto width and the narrowest a column is allowed. */
public const val COMIC_AUTO_CARD_DP: Int = 160
public const val COMIC_MIN_CARD_DP: Int = 120

/** A saved work's cover is a poster too, and Library's grid of them is wider than any other, so it can take more of them. */
public const val WORK_AUTO_CARD_DP: Int = 180
public const val WORK_MIN_CARD_DP: Int = 120
public const val WORK_MAX_GRID: Int = 12
public const val FEED_AUTO_CARD_DP: Int = 260

/** The auto card width in a compact window: 360-412dp phones get two columns, a 600dp-wide one three. */
public const val COMPACT_AUTO_CARD_DP: Int = 160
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

/** The narrowest window, in dp, that still fits two grid columns: every phone, in portrait too. */
public const val FEED_TWO_COLUMN_DP: Int = 300

/** The most columns that stay comfortable in [widthDp]: cards no narrower than ~200dp but two columns from 300dp, within [gridColumns]; list rows no narrower than ~360dp. */
public fun maxColumns(list: Boolean, widthDp: Int, minCardDp: Int = FEED_MIN_CARD_DP, gridColumns: IntRange = 1..FEED_MAX_GRID): Int = if (list) {
    (widthDp / LIST_MIN_COLUMN_DP).coerceIn(1, FEED_MAX_LIST)
} else {
    // why: a phone in portrait is 360-412dp wide; two compact cards fit, so the column slider must not vanish there (#396)
    (widthDp / minCardDp).coerceIn(if (widthDp >= FEED_TWO_COLUMN_DP) 2 else gridColumns.first, gridColumns.last)
}

/**
 * Columns for [widthDp] of available width: auto fits ~260dp cards or ~480dp list columns (at most three); a fixed count never exceeds [maxColumns], and a grid has [gridColumns].
 * In a [compactWindow] (a phone, by the window size class) auto fits cards of at most [COMPACT_AUTO_CARD_DP], so a phone shows two columns (#444).
 */
public fun feedColumns(density: FeedDensity, widthDp: Int, autoCardDp: Int = FEED_AUTO_CARD_DP, minCardDp: Int = FEED_MIN_CARD_DP, compactWindow: Boolean = false, gridColumns: IntRange = 1..FEED_MAX_GRID): Int = density.columns?.coerceIn(if (density.list) 1 else gridColumns.first, maxColumns(density.list, widthDp, minCardDp, gridColumns))
    ?: if (density.list) (widthDp / LIST_AUTO_COLUMN_DP).coerceIn(1, 3) else (widthDp / if (compactWindow) minOf(autoCardDp, COMPACT_AUTO_CARD_DP) else autoCardDp).coerceIn(gridColumns)

public fun LayoutScreen.columnsFor(density: FeedDensity, widthDp: Int, compactWindow: Boolean = false): Int = if (rowCard && !density.list) {
    (density.columns ?: (widthDp / autoCardDp)).coerceIn(1, maxColumnsFor(false, widthDp))
} else {
    feedColumns(density, widthDp, autoCardDp, minCardDp, compactWindow, gridColumns)
}

public fun LayoutScreen.maxColumnsFor(list: Boolean, widthDp: Int): Int = if (rowCard && !list) (widthDp / minCardDp).coerceIn(1, FEED_MAX_GRID) else maxColumns(list, widthDp, minCardDp, gridColumns)

/** The fewest columns to pick from: a list can always be one row across. */
public fun LayoutScreen.minColumnsFor(list: Boolean): Int = if (list) 1 else gridColumns.first

/** Null (the default) so [PrefStore.set] stores every value: a screen with a [LayoutScreen.fallback] follows it only while its own key is unset. */
public val LayoutScreen.pref: Pref<FeedDensity?>
    get() = Pref(setting, PrefScope.DEVICE, null, { checkNotNull(it).encode() }) { parseFeedDensity(it, default) }

public fun PrefStore.density(screen: LayoutScreen): Flow<FeedDensity> {
    val fallback = screen.fallback ?: return pref(screen.pref).map { it ?: screen.default }
    return combine(pref(screen.pref), pref(fallback.pref)) { own, fb -> own ?: fb ?: fallback.default }
}

/**
 * [density] as state whose first value is the stored one, read from the settings [prefState] keeps loaded: a screen lays out its grid once on
 * entry instead of a placeholder frame and then the grid (#433).
 */
public fun PrefStore.densityState(screen: LayoutScreen): StateFlow<FeedDensity> {
    fun read(rows: Map<String, String>?): FeedDensity {
        val own = rows.read(screen.pref)
        val fallback = screen.fallback ?: return own ?: screen.default
        return own ?: rows.read(fallback.pref) ?: fallback.default
    }
    return rowsState(::read)
}
