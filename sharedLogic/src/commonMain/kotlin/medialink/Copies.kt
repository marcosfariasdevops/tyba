package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MatchDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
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
 * on different sources match entries by their non-null [io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef.number], sections ignored; a
 * source with two entries of one number gives only its newest. Members on one source, a channel and a series, or two series of different
 * types never match.
 */
public fun copyGroups(members: List<MemberItems>): List<List<FeedItem>> {
    val videos = matchGroups(members.filter { it.key.kind == SubscriptionKind.CHANNEL }.flatMap { it.items }.distinctBy { it.source to it.itemId })
    val newest = compareBy<FeedItem>({ it.publishedAtMillis ?: Long.MIN_VALUE }, { it.fetchedAtMillis }, { it.itemId })
    val entries = members.filter { it.key.kind == SubscriptionKind.SERIES }
        .flatMap { m -> m.items.mapNotNull { i -> i.entry?.number?.let { n -> Triple(m.type ?: i.type, n, i) } } }
        .groupBy({ it.first to it.second }, { it.third })
        .values.mapNotNull { same ->
            val one = same.distinctBy { it.source to it.itemId }.groupBy { it.source }.values.map { it.maxWith(newest) }
            if (one.size >= 2) one.sortedWith(compareBy({ it.source }, { it.itemId })) else null
        }
    return videos + entries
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
 * number) gets only a finished mark, as a row at position 0 when it has none, and [recount] is told its work, or the film a finished video copy may be. The history repository and [Copies] both run it.
 */
internal suspend fun shareHistoryWithCopies(entry: HistoryEntry, history: HistoryDao, matches: MatchDao, recount: suspend (source: String, seriesId: String) -> Unit) {
    for (c in matches.copiesOf(entry.source, entry.itemId)) {
        val ref = c.entry
        if (ref == null) {
            history.upsert(entry.forCopy(c))
            // why: a video copy may be a film of the library
            if (entry.finished) recount(c.source, filmId(c.itemId))
            continue
        }
        if (!entry.finished) continue
        val row = history.get(c.source, c.itemId)
        if (row?.finished == true) continue
        history.upsert(row?.copy(finished = true) ?: entry.forCopy(c).copy(positionMillis = 0, finished = true))
        recount(c.source, ref.seriesId)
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
            rematchAll()
        }.onFailure { e ->
            CrashReports.error("matches", e)
            // why: stale groups only show a copy twice until the next feed write rebuilds them; the rows come from a peer through sync (a content type from a newer app that Room's reader throws for), and a failure here that left would end the session before its cursor moves, so that peer's changes would never arrive
        }
        // why: after a failure too, or groups that cannot be built would be tried, and reported, at every change a peer sends
        rebuiltAfterSync.store(true)
    }

    /** Rebuilds the groups of every media link from scratch; a change to links, the source order or a sync batch calls it. */
    suspend fun rematchAll() {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.matches().deleteAll()
                rematchMediaLinks(db.mediaLinks().list().map { it.id })
            }
        }
    }

    /** Rebuilds the groups of the media links [items] belong to through a member; runs inside the caller's transaction. */
    suspend fun rematchFor(items: List<FeedItem>) {
        if (items.isEmpty()) return
        val linksOf = db.mediaLinks().listMembers().groupBy({ it.key.subKey }, { it.linkId })
        if (linksOf.isEmpty()) return
        rematchMediaLinks(items.flatMap { linksOf[SubKey(it.source, it.creatorId)].orEmpty() }.distinct())
    }

    /** Rebuilds the groups of media links [ids] from their followed members' feed items ([copyGroups]); runs inside the caller's transaction. */
    suspend fun rematchMediaLinks(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val order = sourceOrderNow()
        val kinds = subscriptionKinds()
        for (id in ids.distinct()) {
            db.matches().deleteFor(id)
            val link = db.mediaLinks().get(id) ?: continue
            val bySub = db.mediaLinks().followedUploads(id).groupBy { SubKey(it.source, it.creatorId) }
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
     * number) gets only a finished mark, as a row at position 0 when it has none.
     */
    suspend fun shareWithCopies(entry: HistoryEntry): Unit = shareHistoryWithCopies(entry, db.history(), db.matches(), tracking::recountTracked)

    /**
     * Of [fresh] news, the first copies: an item that [copyGroups] matches with an item the feed already has (or an earlier kept one of [fresh])
     * from another followed member of one of its media links is not news (ADR 0006).
     */
    suspend fun onlyFirstCopies(fresh: List<FeedItem>): List<FeedItem> {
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
