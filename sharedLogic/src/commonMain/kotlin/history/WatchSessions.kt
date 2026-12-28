package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** Sessions shorter than this are not stored: opening an item and leaving it is not watching it. */
public const val WATCH_MIN_MILLIS: Long = 10_000

/** Adds up wall-clock time while playback advances: the time from an advancing tick to the next tick counts, at most [maxStepMillis], so a sleeping device or a stalled engine adds little. */
public class WatchMeter(private val maxStepMillis: Long = 5_000) {
    private var lastTick: Long? = null
    public var watchedMillis: Long = 0
        private set

    public fun tick(now: Long, advancing: Boolean) {
        val last = lastTick
        if (last != null) watchedMillis += (now - last).coerceIn(0, maxStepMillis)
        lastTick = if (advancing) now else null
    }

    public fun reset() {
        lastTick = null
        watchedMillis = 0
    }
}

public enum class StatsPeriod(public val days: Long?) { WEEK(7), MONTH(30), YEAR(365), ALL(null) }

/**
 * A channel's share of a period; [creatorId] null gathers items without a channel. A [mediaLinkId] row gathers every subscription whose oldest
 * media link that is (ADR 0006), with [source] and [creatorId] of its latest session.
 */
public data class ChannelStats(
    val source: String,
    val creatorId: String?,
    val name: String?,
    val watchedMillis: Long,
    val items: Int,
    val lastWatchedAtMillis: Long,
    val mediaLinkId: Long? = null,
    /** The content gate blurs one of its sessions, so its [name] is not to be read. */
    val blurred: Boolean = false,
) {
    /** Tells rows apart in a list: "link/<id>" for a media link row, else "<source>/<creatorId>". */
    val key: String get() = mediaLinkId?.let { "link/$it" } ?: "$source/$creatorId"
}

public data class WatchStats(
    val watchedMillis: Long,
    val items: Int,
    /** Most watched first. */
    val channels: List<ChannelStats>,
    /** Watched time per day a session started on, oldest first; days without watching are left out. */
    val days: List<Pair<LocalDate, Long>>,
)

/**
 * [sessions] summed per channel and per day in [zone]. A subscription in media links counts under the oldest of them ([links], by creation
 * time then id), so each session counts once and the shares add up to the whole (ADR 0006). A channel with a session [blurred] says so.
 */
public fun watchStats(sessions: List<WatchSession>, zone: TimeZone, links: MediaLinks = MediaLinks.EMPTY, blurred: (WatchSession) -> Boolean = { false }): WatchStats {
    // why: MediaLinks keeps its links ordered by creation time then id, so the first one a key is in is its oldest
    fun creatorOf(s: WatchSession) = s.creatorId?.let { links.of(SubKey(s.source, it)).firstOrNull() }
    val channels = sessions.groupBy { s -> creatorOf(s)?.id ?: (s.source to s.creatorId) }.map { (_, rows) ->
        val latest = rows.maxBy { it.startedAtMillis }
        val creator = creatorOf(latest)
        ChannelStats(
            latest.source,
            latest.creatorId,
            creator?.name ?: latest.creatorName,
            rows.sumOf { it.watchedMillis },
            rows.distinctBy { it.source to it.itemId }.size,
            rows.maxOf { it.endedAtMillis },
            creator?.id,
            rows.any(blurred),
        )
    }.sortedWith(compareByDescending<ChannelStats> { it.watchedMillis }.thenByDescending { it.lastWatchedAtMillis })
    val days = sessions.groupBy { localDateOf(it.startedAtMillis, zone) }
        .map { (day, rows) -> day to rows.sumOf { it.watchedMillis } }.sortedBy { it.first }
    return WatchStats(sessions.sumOf { it.watchedMillis }, sessions.distinctBy { it.source to it.itemId }.size, channels, days)
}

/** A media link's own watch total (ADR 0006): over every member, followed or not, each session once. [lastAtMillis] is null when none. */
public data class MediaLinkTotals(val watchedMillis: Long, val items: Int, val lastAtMillis: Long?)

/** [sessions] of [link]'s members, matched by session source and channel id against member source and ref id, each session once. */
internal fun mediaLinkTotals(sessions: List<WatchSession>, link: MediaLinkView?): MediaLinkTotals {
    val keys = link?.keys.orEmpty().mapTo(HashSet()) { it.subKey }
    val rows = sessions.filter { s -> s.creatorId != null && SubKey(s.source, s.creatorId) in keys }
    return MediaLinkTotals(rows.sumOf { it.watchedMillis }, rows.distinctBy { it.source to it.itemId }.size, rows.maxOfOrNull { it.endedAtMillis })
}
