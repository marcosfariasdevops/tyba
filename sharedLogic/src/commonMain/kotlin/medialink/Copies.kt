package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.rekeyInbox
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.HistoryWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourceEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.copiesInWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.inOneWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.matchKnown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.newestRelease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.rematchWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workMarks
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlin.concurrent.atomics.AtomicBoolean

/** One media link member with its items, for [copyGroups]; [type] is the member's content type, null to take each item's own. */
public data class MemberItems(val key: MemberKey, val type: ContentType?, val items: List<FeedItem>)

/**
 * The copies among [members]' items (ADR 0006 "Copies"): groups of two or more items that are one thing on several sources, at most one
 * item per source. Channel members on different sources match videos by [matchGroups] (docs/library.md). Series members of the same content type
 * on different sources match entries by section and non-null [io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef.number], from what the feed holds, as the
 * sources of a work do ([matchKnown]): a comic chapter without a section matches the only section that has its number, and an episode without one joins
 * only season 1. A source with
 * two entries of one place gives only its newest. Members on one source, a channel and a series, or two series of different types never match.
 */
public fun copyGroups(members: List<MemberItems>): List<List<FeedItem>> {
    val videos = matchGroups(members.filter { it.key.kind == SubscriptionKind.CHANNEL }.flatMap { it.items }.distinctBy { it.source to it.itemId })
    val entries = members.filter { it.key.kind == SubscriptionKind.SERIES }
        .flatMap { m -> m.items.filter { it.entry?.number != null }.map { (m.type ?: it.type) to it } }
        .groupBy({ it.first }, { it.second })
        .entries.flatMap { (type, own) -> entryCopies(own, video = !type.readable) }
    return videos + entries
}

/** The groups of the numbered entries [items], all of one type. */
private fun entryCopies(items: List<FeedItem>, video: Boolean): List<List<FeedItem>> {
    val byId = items.groupBy { it.source }.mapValues { (_, own) -> own.associateBy { it.itemId } }
    val listed = byId.map { (source, own) -> SourceEntries(source, own.values.map { WorkEntry(it.itemId, it.entry?.section, it.entry?.number) }) }
    return matchKnown(listed, emptyMap(), video).filter { it.items.size >= 2 }
        .map { row -> row.items.map { (source, ids) -> ids.map(byId.getValue(source)::getValue).maxWith(newestRelease) }.sortedBy { it.source } }
}

// why: copies are published within days of each other, so the newest uploads of each member are enough to find one
private const val KNOWN_COPIES = 100

// why: every feed write emits the count; a refresh writes many times, and each emission reruns the pairing
private const val FEED_DEBOUNCE_MILLIS = 3_000L

/** The ones of [members] that are followed: a subscription of their source, id and kind exists. */
private fun followedMembers(members: List<MediaLinkMember>, kinds: Map<SubKey, SubscriptionKind>): List<MediaLinkMember> = members.filter { !it.key.isReference && kinds[SubKey(it.source, it.refId)] == it.kind }

// why: the feed writes, the refresh, device sync and the media link, subscription and history repositories call it, so it is an internal
// collaborator rather than a repository method

/**
 * Shares [entry] with every other copy of its item (ADR 0006): a video copy gets its position and finished mark; an entry copy (matched by
 * section and number) gets only a finished mark, as a row at position 0 when it has none, and [recount] is told its work, or the film a finished video copy may be. An episode on another source of the
 * same work (ADR 0030) is one video, so it gets the position too. What was begun there is finished with it, whether the feed has it or not. The history
 * repository and [Copies] both run it; one that shares many entries in a transaction gives the [history] it writes them through.
 */
internal suspend fun shareHistoryWithCopies(entry: HistoryEntry, db: TybaDatabase, recount: suspend (source: String, seriesId: String) -> Unit, history: HistoryWrites = HistoryWrites(db)) {
    val own = entry.entry
    for (c in db.matches().copiesOf(entry.source, entry.itemId)) {
        val ref = c.entry
        if (ref == null || (own != null && entry.type == ContentType.VIDEO && c.type == ContentType.VIDEO && inOneWork(db, WorkKey(entry.source, own.seriesId), WorkKey(c.source, ref.seriesId)))) {
            history.upsert(entry.forCopy(c))
            // why: a video copy may be a film of the library
            if (entry.finished) recount(c.source, filmId(c.itemId))
            continue
        }
        if (!entry.finished) continue
        val row = db.history().get(c.source, c.itemId)
        if (row?.finished == true) continue
        history.upsert(row?.copy(finished = true) ?: entry.forCopy(c).copy(positionMillis = 0, finished = true))
        recount(c.source, ref.seriesId)
    }
    if (own == null || !entry.finished) return
    for (begun in history.marksOf(entry.source, own.seriesId)?.of(entry.source, entry.itemId, own).orEmpty().filter { !it.finished }) {
        db.history().get(begun.source, begun.itemId)?.let { history.upsert(it.copy(finished = true)) }
    }
}

/**
 * The match groups and what reads or shares through them. Koin builds it in `repositoryModule`; [RoomMediaLinkRepository] rebuilds the groups through it
 * rather than the other way round, so the two do not need each other.
 */
internal class Copies(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val tracking: TrackingRepository,
) {
    private suspend fun sourceOrderNow(): List<String> = sourceOrder(prefs.prefValue(SourceOrderPref), db.extensions().idsByInstall())

    // why: a run that ended between two pages of a batch stored rows and left the groups as they were, and what still comes may hold no input of them, or no row at all
    private val rebuiltAfterSync = AtomicBoolean(false)

    /** Device sync applied a batch that touched [tables]: rebuilds the match groups when it touched their inputs, or is the first of this run (docs/library.md). */
    suspend fun rematchAfterSync(tables: Set<String>) {
        if (rebuiltAfterSync.load() && tables.none { it in MATCH_INPUTS }) return
        runCatchingContained {
            rebuild(worksToo = tables.any { it in WORK_INPUTS })
        }.onFailure { e ->
            CrashReports.error("matches", e)
            // why: stale groups only show a copy twice until the next feed write rebuilds them; the rows come from a peer through sync (a content type from a newer app that Room's reader throws for), and a failure here that left would end the session before its cursor moves, so that peer's changes would never arrive
        }
        // why: after a failure too, or groups that cannot be built would be tried, and reported, at every change a peer sends
        rebuiltAfterSync.store(true)
    }

    /** Rebuilds the groups of every work and media link from scratch; a change to links, the source order or a sync batch calls it. */
    suspend fun rematchAll(): Unit = rebuild(worksToo = false)

    /** Rebuilds every group after a restore that brought works, and keys the Inbox events of their sources again. */
    suspend fun rematchRestored() {
        // why: the backup is restored already, and stale groups only show a copy twice until the next feed write rebuilds them
        runCatchingContained { rebuild(worksToo = true) }.onFailure { CrashReports.error("matches", it) }
    }

    /** [worksToo]: the works or the places of their entries may have changed, so the Inbox events of their sources get the keys their copies give now. */
    private suspend fun rebuild(worksToo: Boolean) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.matches().deleteAll()
                for ((home, sources) in db.workSources().links().groupBy { WorkKey(it.homeSource, it.homeSeriesId) }) rematchWork(db, home, preferredFirst(sources))
                rematchMediaLinks(db.mediaLinks().list().map { it.id })
                if (worksToo) rekeyWorks(db.workSources().links().map { SubKey(it.source, it.seriesId) })
            }
        }
    }

    /** Rebuilds the groups of the works and media links that [items] belong to; runs inside the caller's transaction. */
    suspend fun rematchFor(items: List<FeedItem>) {
        if (items.isNotEmpty()) rematchFollows(items.mapTo(HashSet()) { SubKey(it.source, it.creatorId) })
    }

    /** Rebuilds the groups of the works that [keys] are sources of, and of the media links with one of them or of their works' other sources; runs inside the caller's transaction. */
    suspend fun rematchFollows(keys: Set<SubKey>) {
        val works = db.workSources().links().groupBy { WorkKey(it.homeSource, it.homeSeriesId) }.filterValues { sources -> sources.any { SubKey(it.source, it.seriesId) in keys } }
        for ((home, sources) in works) rematchWork(db, home, preferredFirst(sources))
        // why: a copy that steps aside in its work is not matched in a media link, so the two never hide each other's shown one
        val touched = keys + works.values.flatten().map { SubKey(it.source, it.seriesId) }
        rematchMediaLinks(db.mediaLinks().listMembers().filter { it.key.subKey in touched }.map { it.linkId })
    }

    /** After the works of [keys] changed, some of which can be in none any more: rebuilds the groups and keys the Inbox events again; runs inside the caller's transaction. */
    suspend fun worksChanged(keys: Set<SubKey>) {
        for (key in keys) db.matches().deleteInWork(key.source, key.creatorId)
        rematchFollows(keys)
        rekeyWorks(keys)
    }

    private suspend fun rekeyWorks(keys: Collection<SubKey>) {
        for (key in keys) rekeyInbox(db, key.source, key.creatorId)
    }

    private fun preferredFirst(sources: List<WorkSourceLink>) = sources.sortedWith(compareBy({ it.position }, { it.source }, { it.seriesId }))

    /** Rebuilds the groups of media links [ids] from their followed members' feed items ([copyGroups]); runs inside the caller's transaction. */
    suspend fun rematchMediaLinks(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val order = sourceOrderNow()
        val kinds = subscriptionKinds()
        val aside = db.matches().asideInWorks().toSet()
        for (id in ids.distinct()) {
            db.matches().deleteFor(id)
            val link = db.mediaLinks().get(id) ?: continue
            val bySub = db.mediaLinks().followedUploads(id).filter { ItemKey(it.source, it.itemId) !in aside }.groupBy { SubKey(it.source, it.creatorId) }
            val members = followedMembers(db.mediaLinks().members(id), kinds).map { MemberItems(it.key, it.type, bySub[it.key.subKey].orEmpty()) }
            val rows = copyGroups(members).flatMap { g ->
                val shown = preferredCopy(g, order, link.preferredSource)
                val group = "$id:" + g[0].source + Char(31) + g[0].itemId
                g.map { FeedMatch(it.source, it.itemId, id, group, it === shown, shown.source, shown.itemId) }
            }.distinctBy { it.source to it.itemId }
            if (rows.isNotEmpty()) db.matches().insertAll(rows)
        }
    }

    // why: one read of the subscriptions per rebuild, not one lookup per member of each link inside the writer transaction
    private suspend fun subscriptionKinds(): Map<SubKey, SubscriptionKind> = db.subscriptions().list().associate { it.key to it.kind }

    /**
     * Shares [entry] with every other copy of its item (ADR 0006): a video copy gets its position and finished mark; an entry copy (matched by
     * section and number) gets only a finished mark, as a row at position 0 when it has none.
     */
    suspend fun shareWithCopies(entry: HistoryEntry): Unit = shareHistoryWithCopies(entry, db, tracking::recountTracked)

    /**
     * Of [fresh] news, the first copies: an item that [copyGroups] matches with an item the feed already has (or an earlier kept one of [fresh])
     * from another followed member of one of its media links is not news (ADR 0006), and neither is an entry that another source of its work has in the
     * feed or was finished on (ADR 0030).
     */
    suspend fun onlyFirstCopies(fresh: List<FeedItem>): List<FeedItem> = firstOfLinks(firstOfWorks(fresh))

    private suspend fun firstOfWorks(fresh: List<FeedItem>): List<FeedItem> {
        val kept = mutableListOf<FeedItem>()
        for (item in fresh) {
            val entry = item.entry
            val old = entry != null && (
                copiesInWork(db, item.source, item.itemId, entry) { source, creatorId, number ->
                    db.feed().entriesOfNumber(source, creatorId, number) + kept.filter { it.source == source && it.creatorId == creatorId && it.entry?.number == number }.map { FeedEntry(it.source, it.itemId, it.entry) }
                }.isNotEmpty() || workMarks(db, item.source, entry.seriesId)?.finished(item.source, item.itemId, entry) == true
                )
            if (!old) kept += item
        }
        return kept
    }

    private suspend fun firstOfLinks(fresh: List<FeedItem>): List<FeedItem> {
        if (fresh.isEmpty()) return fresh
        val all = db.mediaLinks().listMembers()
        val linksOf = all.groupBy({ it.key.subKey }, { it.linkId })
        val links = fresh.flatMap { linksOf[SubKey(it.source, it.creatorId)].orEmpty() }.toSet()
        if (links.isEmpty()) return fresh
        val recent = HashMap<SubKey, List<FeedItem>>()
        val kinds = subscriptionKinds()
        val known: Map<Long, List<Pair<MediaLinkMember, MutableList<FeedItem>>>> = links.associateWith { id ->
            followedMembers(all.filter { it.linkId == id }, kinds).map { m ->
                m to recent.getOrPut(m.key.subKey) { db.feed().recent(m.source, m.refId, KNOWN_COPIES) }.toMutableList()
            }
        }
        return fresh.filter { f ->
            val key = SubKey(f.source, f.creatorId)
            val mine = linksOf[key].orEmpty().mapNotNull { known[it] }
            val copy = mine.any { ms ->
                val input = ms.map { (m, items) -> MemberItems(m.key, m.type, if (m.key.subKey == key) listOf(f) else items) }
                copyGroups(input).any { g -> g.any { it.source == f.source && it.itemId == f.itemId } }
            }
            if (!copy) for (ms in mine) for ((m, items) in ms) if (m.key.subKey == key) items += f
            !copy
        }
    }

    /** The feed's item count, debounced after the first emission; the link suggestions rerun on it. */
    @OptIn(FlowPreview::class)
    fun feedChanges(): Flow<Int> = flow {
        var first = true
        emitAll(db.feed().observeCount().debounce { if (first) 0L else FEED_DEBOUNCE_MILLIS }.onEach { first = false })
    }
}
