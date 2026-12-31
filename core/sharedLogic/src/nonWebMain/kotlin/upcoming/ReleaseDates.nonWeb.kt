package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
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
 * What an answer of a follow's source says of the dates it lacks: it has every date from [from] on, of the section [sectionId], numbered [section], alone when
 * [oneSection]. An announced date among those that is not in the answer was called off.
 */
internal data class Listed(val from: Long = Long.MIN_VALUE, val section: Int? = null, val sectionId: String? = null, val oneSection: Boolean = false) {
    fun has(date: ReleaseDate): Boolean = date.publishedAtMillis >= from && (!oneSection || date.section == section)

    fun has(item: FeedItem): Boolean {
        val at = item.publishedAtMillis ?: return false
        // why: a feed row always has its section's id, while its number is only there when the source gave it
        return at >= from && (!oneSection || item.entry?.sectionId == sectionId)
    }
}

/** What this first page of a source's list says of the dates it lacks, null when they may be on a later page. */
internal fun Page<Item>.listed(): Listed? {
    if (nextCursor == null) return Listed()
    val dates = items.mapNotNull { it.publishedAtMillis }
    // why: a list with the newest first has only older ones on its later pages
    val newestFirst = dates.size > 1 && dates.first() > dates.last() && dates.zipWithNext().all { (a, b) -> a >= b }
    return if (newestFirst) Listed(from = dates.last() + 1) else null
}

/**
 * The release dates a follow keeps at [now] of the [stored] ones and the [fetched] ones, whose dates win for an item in both: one for each of the newest
 * [KEPT_RELEASES] UTC days with a release, and the next [KEPT_SCHEDULED] announced ones, without those that were called off by what [listed] says.
 */
internal fun keptReleases(stored: List<ReleaseDate>, fetched: List<ReleaseDate>, now: Long, listed: Listed? = null): List<ReleaseDate> {
    val before = stored.associateBy { it.itemId }
    val dated = fetched.distinctBy { it.itemId }.map { it.copy(number = it.number ?: before[it.itemId]?.number, section = it.section ?: before[it.itemId]?.section) }
    val known = stored.filterNot { it.publishedAtMillis > now && listed?.has(it) == true } + dated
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
    /** Call inside a transaction. Adds [releases] at [now], and drops the announced dates that [listed] tells were called off. */
    suspend fun record(releases: List<ReleaseDate>, now: Long, listed: Map<SubKey, Listed> = emptyMap()) {
        val fetched = releases.groupBy { it.follow }
        // why: an answer without a date calls off the last announced one as well
        for (follow in fetched.keys + listed.keys) {
            // why: an unfollow may come between the read of a page and this write
            if (db.subscriptions().get(follow.source, follow.creatorId) == null) continue
            keep(db.releaseDates().of(follow.source, follow.creatorId), fetched[follow].orEmpty(), now, listed[follow])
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
    private suspend fun keep(stored: List<ReleaseDate>, fetched: List<ReleaseDate>, now: Long, listed: Listed?) {
        val kept = keptReleases(stored, fetched, now, listed)
        val ids = kept.mapTo(HashSet()) { it.itemId }
        val gone = stored.filter { it.itemId !in ids }
        if (gone.isNotEmpty()) db.releaseDates().deleteAll(gone)
        for (chunk in (kept - stored.toSet()).chunked(SAVEPOINT_ROWS)) db.releaseDates().upsertAll(chunk)
    }
}
