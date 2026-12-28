package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCover
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlacedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.coverRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
import kotlinx.coroutines.flow.Flow

/** A series or comic of a source, with what the source says of it, to join to a work. */
public data class WorkSourceInfo(val key: WorkKey, val name: String, val url: String, val poster: String?, val type: ContentType)

private val WorkSource.key get() = WorkKey(source, seriesId)
private val WorkSource.home get() = WorkKey(homeSource, homeSeriesId)

// why: past the time stored, so a device whose clock is behind still wins over the home it saw
private fun WorkSource.withHome(home: WorkKey, now: Long) = copy(homeSource = home.source, homeSeriesId = home.seriesId, updatedAtMillis = now, homeAtMillis = maxOf(now, homeAtMillis + 1))

/** The sources of each work and where the user put their entries (ADR 0030). Any source's key names its work. */
public interface WorkSourceRepository {
    /** The sources of [work], preferred first; empty when it was never joined with another. */
    public fun sources(work: WorkKey): Flow<List<WorkSource>>

    /**
     * Joins the work of [other], with all its sources, into the work of [into], after its own. The row of [into] in the lists wins: its empty
     * fields fill from the one of [other], the tags are united, the notes appended and the earliest start date kept, and the progress is counted
     * over all the sources. The grouping with the own volumes, the cover, and each tracker's id and record come from [other] where [into] has
     * none. What [other] had saved also stays under its own key, out of sight, so [removeSource] gives it back.
     * False, with nothing written, when the two are not of one content type, or when one is a film, which is one video and has no entries to match.
     */
    public suspend fun join(into: WorkSourceInfo, other: WorkSourceInfo): Boolean

    /** Joins [source] alone to the work of [home], as [join] does, and takes it out of the work it was in. */
    public suspend fun addSource(home: WorkSourceInfo, source: WorkSourceInfo): Boolean

    /**
     * Takes [source] out of the work of [home]; nothing happens when it is not of that work or is its only source. When it is the home, what is
     * saved of the work moves to the next source: status, score, dates, notes, tags and progress, grouping and own volumes, cover, tracker records and
     * tracker ids. The chapters moved by hand into an own volume keep the ids of [source], which the next source does not know. History, imported
     * progress waiting for its chapters, and the follow stay with [source]; the work goes on being followed, on another source when [source] was the only
     * one followed. The entries finished on [source] alone stay finished in the work, as marks that wait for the entries of the home it is left with.
     */
    public suspend fun removeSource(home: WorkKey, source: WorkKey)

    /** Puts the sources of the work of [home] in [order], the first being the preferred one; those left out go last, in the order they had. */
    public suspend fun reorder(home: WorkKey, order: List<WorkKey>)

    /** Puts [entry] of the series [seriesId] at [place] in its work, or apart from every other entry when the place has no number. */
    public suspend fun placeEntry(entry: EntryKey, seriesId: String, place: EntryPlace)

    /** Puts [entry] back where its source says. */
    public suspend fun clearPlace(entry: EntryKey)
}

/** [WorkSourceRepository] over the Room tables of [db]. */
internal class RoomWorkSourceRepository(
    private val db: TybaDatabase,
    private val copies: Copies,
    /** [io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : WorkSourceRepository {
    private val dao = db.workSources()

    override fun sources(work: WorkKey): Flow<List<WorkSource>> = dao.observe(work.source, work.seriesId)

    override suspend fun join(into: WorkSourceInfo, other: WorkSourceInfo): Boolean {
        if (into.type != other.type || into.key.isFilm || other.key.isFilm) return false
        write(setOf(into.key, other.key)) { attach(into, other) }
        return true
    }

    override suspend fun addSource(home: WorkSourceInfo, source: WorkSourceInfo): Boolean {
        if (home.type != source.type || home.key.isFilm || source.key.isFilm) return false
        write(setOf(home.key, source.key)) {
            val old = dao.list(source.key.source, source.key.seriesId)
            if (old.any { it.key == home.key }) return@write
            if (old.size > 1) detach(old, source.key)
            attach(home, source)
        }
        return true
    }

    override suspend fun removeSource(home: WorkKey, source: WorkKey): Unit = write(setOf(home, source)) {
        val sources = dao.list(home.source, home.seriesId)
        if (sources.size > 1 && sources.any { it.key == source }) detach(sources, source)
    }

    override suspend fun reorder(home: WorkKey, order: List<WorkKey>): Unit = write(setOf(home)) {
        val now = clock()
        val sorted = dao.list(home.source, home.seriesId).sortedBy { s -> order.indexOf(s.key).let { if (it < 0) Int.MAX_VALUE else it } }
        dao.upsertAll(sorted.mapIndexed { i, s -> if (s.position == i) s else s.copy(position = i, updatedAtMillis = now) })
    }

    override suspend fun placeEntry(entry: EntryKey, seriesId: String, place: EntryPlace): Unit = write(setOf(WorkKey(entry.source, seriesId))) {
        db.entryPlaces().upsertAll(listOf(PlacedEntry(entry.source, entry.itemId, seriesId, place.section, place.number, clock())))
        recount(WorkKey(entry.source, seriesId))
    }

    override suspend fun clearPlace(entry: EntryKey) {
        val placed = db.entryPlaces().among(entry.source, listOf(entry.itemId)).map { WorkKey(it.source, it.seriesId) }.toSet()
        write(placed) {
            db.entryPlaces().delete(entry.source, entry.itemId)
            placed.forEach { recount(it) }
        }
    }

    /** Counts the work of [source] again, down too, after its entries match otherwise; a work with one source has nothing to match. */
    private suspend fun recount(source: WorkKey) {
        val home = dao.homeKey(source.source, source.seriesId)
        if (dao.linksOf(home.source, home.seriesId).size < 2) return
        val row = db.tracked().get(home.source, home.seriesId) ?: return
        val progress = finishedEntries(db, home)
        if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress, updatedAtMillis = clock()))
    }

    // why: flat first, since a pull that was cut short can leave a home that is not here, and every write below reads its work through the home

    /** Runs [block] on the works of [touched], then matches their entries again in the Feed and the Inbox. */
    private suspend fun write(touched: Set<WorkKey>, block: suspend () -> Unit): Unit = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            flattenWorks(db)
            val before = sourcesOfWorks(touched)
            block()
            copies.worksChanged(before + sourcesOfWorks(touched))
        }
    }

    private suspend fun sourcesOfWorks(works: Set<WorkKey>): Set<SubKey> = works.flatMapTo(HashSet()) { work ->
        val home = dao.homeKey(work.source, work.seriesId)
        dao.linksOf(home.source, home.seriesId).map { SubKey(it.source, it.seriesId) } + SubKey(work.source, work.seriesId)
    }

    private suspend fun attach(into: WorkSourceInfo, other: WorkSourceInfo) {
        val now = clock()
        val sources = sourcesOf(into, now)
        val moving = sourcesOf(other, now)
        val home = sources.first { it.key == it.home }
        if (moving.first().home == home.key) return
        // why: the home first, so of two devices that join the same two works in opposite directions at once one always moves the other's home; the
        // other order could leave each home its own, with neither joined
        dao.upsertAll(sources + moving.mapIndexed { i, s -> s.withHome(home.key, now).copy(position = sources.last().position + 1 + i) })
        shareSaved(db, moving.first().home, home, now)
        countAgain(home.key, now)
    }

    /** The sources of the work of [info], or [info] alone as a work not stored yet. */
    private suspend fun sourcesOf(info: WorkSourceInfo, now: Long): List<WorkSource> = with(info) {
        dao.list(key.source, key.seriesId).ifEmpty { listOf(WorkSource(key.source, key.seriesId, key.source, key.seriesId, 0, name, url, poster, type, now, now)) }
    }

    /** Takes [source] out of the work of [sources], which has another. */
    private suspend fun detach(sources: List<WorkSource>, source: WorkKey) {
        val left = sources.filter { it.key != source }
        val home = sources.first().home
        val now = clock()
        val next = if (home == source) left.first() else left.first { it.key == home }
        keepFollowed(db, source, listOf(next) + (left - next), now)
        handOnMarks(db, home, source, next.key, now)
        if (home == source) {
            dao.upsertAll(left.map { it.withHome(next.key, now) })
            moveSaved(source, next, now)
        }
        dao.delete(source.source, source.seriesId)
        countAgain(source, now)
    }

    // why: never less than the row says, since a restored row can come without its history
    private suspend fun countAgain(work: WorkKey, now: Long) {
        val row = db.tracked().get(work.source, work.seriesId) ?: return
        val progress = finishedEntries(db, work)
        if (progress > row.progress) db.tracked().upsert(row.copy(progress = progress, updatedAtMillis = now))
    }

    private suspend fun moveSaved(from: WorkKey, to: WorkSource, now: Long) {
        val (source, seriesId) = from
        db.tracked().get(source, seriesId)?.let {
            db.tracked().upsert(it.movedTo(to).copy(updatedAtMillis = now))
            db.tracked().delete(source, seriesId)
        }
        moveGroups(from, to, now)
        db.customCovers().image(source, seriesId)?.let {
            // why: the frame of a torrent's video is no choice of the person, and stays with the torrent
            if (isFrame(db, source, seriesId, it)) return@let
            db.customCovers().upsert(CustomCover(to.source, to.seriesId, it, now))
            db.customCovers().delete(source, seriesId)
        }
        db.trackerRecords().upsertAll(db.trackerRecords().forWork(source, seriesId).map { it.copy(source = to.source, seriesId = to.seriesId, updatedAtMillis = now) })
        db.trackerRecords().deleteForWork(source, seriesId)
        for (id in db.externalIds().of(LocalKeys.tracked(source, seriesId))) {
            db.externalIds().put(id.copy(localKey = LocalKeys.tracked(to.source, to.seriesId), updatedAtMillis = now))
            db.externalIds().delete(id.localKey, id.scheme)
        }
    }

    // why: the two together, since own volumes win over a block size: one of the next source left behind would hide the work's
    private suspend fun moveGroups(from: WorkKey, to: WorkSource, now: Long) {
        val (source, seriesId) = from
        if (db.seriesGrouping().among(source, listOf(seriesId)).isEmpty() && db.customVolumes().list(source, seriesId).isEmpty()) return
        deleteGroups(to.key)
        copyGroups(db, from, to, now)
        deleteGroups(from)
    }

    private suspend fun deleteGroups(work: WorkKey) {
        val (source, seriesId) = work
        db.seriesGrouping().delete(source, seriesId)
        for (volume in db.customVolumes().list(source, seriesId)) db.customCovers().delete(source, volume.coverRef)
        db.customVolumes().deleteSeries(source, seriesId)
    }
}
