package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** One stretch of real playback of an item: from loading it until another item, close or end. [watchedMillis] counts only time the picture moved. */
@Entity(tableName = "watch_sessions", primaryKeys = ["source", "itemId", "startedAtMillis"], indices = [Index("startedAtMillis")])
public data class WatchSession(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val watchedMillis: Long,
    /** The device it played on (docs/sync.md): its sync id and its name then; null for sessions from before database 24. */
    val deviceId: String? = null,
    val deviceName: String? = null,
)

@Dao
public interface WatchSessionDao {
    @Upsert public suspend fun upsert(row: WatchSession)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(rows: List<WatchSession>)

    @Query("SELECT * FROM watch_sessions WHERE startedAtMillis >= :since ORDER BY startedAtMillis")
    public fun observeSince(since: Long): Flow<List<WatchSession>>

    @Query("SELECT * FROM watch_sessions")
    public suspend fun list(): List<WatchSession>

    @Query("SELECT DISTINCT source, itemId, deviceId FROM watch_sessions WHERE deviceId IS NOT NULL")
    public fun observeItemDevices(): Flow<List<ItemDevice>>

    @Query("DELETE FROM watch_sessions WHERE source = :source AND itemId = :itemId")
    public suspend fun deleteForItem(source: String, itemId: String)

    @Query("DELETE FROM watch_sessions")
    public suspend fun deleteAll()

    @Query("DELETE FROM watch_sessions WHERE source = :source")
    public suspend fun deleteForSource(source: String)
}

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

/** Upserts the session of [item] started at [startedAtMillis]; no-op while history is paused, off for the source, or under [WATCH_MIN_MILLIS]. */
public suspend fun Library.recordWatch(item: PlayItem, startedAtMillis: Long, watchedMillis: Long) {
    if (watchedMillis < WATCH_MIN_MILLIS || !recordsHistory(item.source)) return
    val (id, name) = thisDevice()
    db.watchSessions().upsert(
        WatchSession(item.source, item.itemId, item.type, item.title, item.creatorId, item.creatorName, startedAtMillis, clock(), watchedMillis, id, name),
    )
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
 * time then id), so each session counts once and the shares add up to the whole (ADR 0006).
 */
public fun watchStats(sessions: List<WatchSession>, zone: TimeZone, links: MediaLinks = MediaLinks.EMPTY): WatchStats {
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
        )
    }.sortedWith(compareByDescending<ChannelStats> { it.watchedMillis }.thenByDescending { it.lastWatchedAtMillis })
    val days = sessions.groupBy { localDateOf(it.startedAtMillis, zone) }
        .map { (day, rows) -> day to rows.sumOf { it.watchedMillis } }.sortedBy { it.first }
    return WatchStats(sessions.sumOf { it.watchedMillis }, sessions.distinctBy { it.source to it.itemId }.size, channels, days)
}

/** Stats of [period], of the sessions [device] played (docs/sync.md). */
public fun Library.watchStats(period: StatsPeriod, zone: TimeZone = TimeZone.currentSystemDefault(), device: DeviceFilter = DeviceFilter.All): Flow<WatchStats> {
    val since = period.days?.let { clock() - it * 24 * 60 * 60 * 1000 } ?: 0
    return combine(db.watchSessions().observeSince(since), mediaLinkRepository.mediaLinks()) { rows, links -> watchStats(rows.filter { device.takes(it.deviceId) }, zone, links) }
}

/** A media link's own watch total (ADR 0006): over every member, followed or not, each session once. [lastAtMillis] is null when none. */
public data class MediaLinkTotals(val watchedMillis: Long, val items: Int, val lastAtMillis: Long?)

/** [sessions] of [link]'s members, matched by session source and channel id against member source and ref id, each session once. */
internal fun mediaLinkTotals(sessions: List<WatchSession>, link: MediaLinkView?): MediaLinkTotals {
    val keys = link?.keys.orEmpty().mapTo(HashSet()) { it.subKey }
    val rows = sessions.filter { s -> s.creatorId != null && SubKey(s.source, s.creatorId) in keys }
    return MediaLinkTotals(rows.sumOf { it.watchedMillis }, rows.distinctBy { it.source to it.itemId }.size, rows.maxOfOrNull { it.endedAtMillis })
}

/** The watch total of media link [id] over [period], kept up to date; zero once the link is gone. [period] counts back from now, so [zone] changes nothing yet; it matches [watchStats]. */
public fun Library.mediaLinkTotals(id: Long, period: StatsPeriod = StatsPeriod.ALL, zone: TimeZone = TimeZone.currentSystemDefault()): Flow<MediaLinkTotals> {
    val since = period.days?.let { clock() - it * 24 * 60 * 60 * 1000 } ?: 0
    return combine(db.watchSessions().observeSince(since), mediaLinkRepository.mediaLinks()) { rows, links -> mediaLinkTotals(rows, links.byId(id)) }
}
