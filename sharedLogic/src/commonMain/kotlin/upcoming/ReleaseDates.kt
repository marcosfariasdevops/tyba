package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReleaseDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS

/** How many days with a release a follow keeps: two years of a monthly series, a month of a daily channel. */
internal const val KEPT_RELEASES: Int = 24

/** How many announced dates a follow keeps. */
internal const val KEPT_SCHEDULED: Int = 12

internal val ReleaseDate.follow: SubKey get() = SubKey(source, creatorId)

/** Which release of a day stands for it: the furthest entry of the series, else the newest. */
private val furthest: Comparator<ReleaseDate> = compareBy({ it.section ?: Int.MIN_VALUE }, { it.number ?: Double.NEGATIVE_INFINITY }, { it.publishedAtMillis }, { it.itemId })

/**
 * The release dates a follow keeps at [now] of the [stored] ones and the [fetched] ones, whose dates win for an item in both: one for each of the newest
 * [KEPT_RELEASES] UTC days with a release, and the next [KEPT_SCHEDULED] announced ones. [complete]: the source listed all it has now, so an announced date
 * that is not among [fetched] was called off.
 */
internal fun keptReleases(stored: List<ReleaseDate>, fetched: List<ReleaseDate>, now: Long, complete: Boolean = false): List<ReleaseDate> {
    val before = stored.associateBy { it.itemId }
    val listed = fetched.distinctBy { it.itemId }.map { it.copy(number = it.number ?: before[it.itemId]?.number, section = it.section ?: before[it.itemId]?.section) }
    val known = stored.filterNot { complete && it.publishedAtMillis > now } + listed
    val (out, announced) = known.associateBy { it.itemId }.values.partition { it.publishedAtMillis <= now }
    val days = out.groupBy { it.publishedAtMillis.floorDiv(DAY_MILLIS) }.entries.sortedByDescending { it.key }.take(KEPT_RELEASES)
    return days.map { (_, releases) -> releases.maxWith(furthest) } + announced.sortedWith(compareBy({ it.publishedAtMillis }, { it.itemId })).take(KEPT_SCHEDULED)
}

/** The release date of this feed item, null when its source gave none. */
internal fun FeedItem.releaseDate(): ReleaseDate? = publishedAtMillis?.let { ReleaseDate(source, creatorId, itemId, it, entry?.number, entry?.section) }

/** The release dates of these entries of the series [follow], the ones that cannot be opened included; [section] is the number of the section that lists them. */
internal fun List<Item>.releaseDates(follow: SubKey, section: Int?): List<ReleaseDate> = mapNotNull { item ->
    item.publishedAtMillis?.let { ReleaseDate(follow.source, follow.creatorId, item.id, it, item.entry?.number, item.entry?.section ?: section) }
}

/** Keeps `release_dates` for the forecast of Upcoming (docs/library.md). [FeedWrites][io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites] calls it. */
internal class ReleaseDates(private val db: TybaDatabase) {
    /** Call inside a transaction. Adds [releases] at [now]; the lists of [complete] are all their source has. */
    suspend fun record(releases: List<ReleaseDate>, now: Long, complete: Set<SubKey> = emptySet()) {
        for ((follow, fetched) in releases.groupBy { it.follow }) {
            // why: an unfollow may come between the read of a page and this write
            if (db.subscriptions().get(follow.source, follow.creatorId) == null) continue
            keep(db.releaseDates().of(follow.source, follow.creatorId), fetched, now, follow in complete)
        }
    }

    /** Takes in what the feed holds, also what device sync brought, so the dates outlive the prune of the feed. */
    suspend fun recordFeed(now: Long) {
        val stored = db.releaseDates().list().groupBy { it.follow }
        val changed = db.releaseDates().inFeed(now).groupBy { it.follow }.filter { (follow, releases) -> stored[follow].orEmpty().let { keptReleases(it, releases, now).toSet() != it.toSet() } }
        if (changed.isEmpty()) return
        db.useWriterConnection { tx -> tx.immediateTransaction { record(changed.values.flatten(), now) } }
    }

    // why: a refresh lists the same releases again and again, and a write would make every open reader read them all once more
    private suspend fun keep(stored: List<ReleaseDate>, fetched: List<ReleaseDate>, now: Long, complete: Boolean) {
        val kept = keptReleases(stored, fetched, now, complete)
        val ids = kept.mapTo(HashSet()) { it.itemId }
        val gone = stored.filter { it.itemId !in ids }
        if (gone.isNotEmpty()) db.releaseDates().deleteAll(gone)
        for (chunk in (kept - stored.toSet()).chunked(SAVEPOINT_ROWS)) db.releaseDates().upsertAll(chunk)
    }
}
