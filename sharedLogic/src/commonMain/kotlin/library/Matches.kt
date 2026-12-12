package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * One copy of a video or an entry a media link's followed members have on several sources (ADR 0006 and docs/library.md): its group ([groupKey]), its media
 * link and whether it is the copy shown ([preferred]); [preferredSource]/[preferredItemId] name the shown copy. An item in two media links has
 * a row in each. Derived from the feed on each device.
 */
@Entity(
    tableName = "feed_matches",
    primaryKeys = ["linkId", "source", "itemId"],
    foreignKeys = [
        ForeignKey(FeedItem::class, ["source", "itemId"], ["source", "itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(MediaLink::class, ["id"], ["linkId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("source", "itemId"), Index("groupKey")],
)
public data class FeedMatch(
    val source: String,
    val itemId: String,
    val linkId: Long,
    val groupKey: String,
    val preferred: Boolean,
    val preferredSource: String,
    val preferredItemId: String,
)

/** A matched feed item with its group. */
public data class MatchedItem(@Embedded val item: FeedItem, val groupKey: String, val preferred: Boolean, val preferredSource: String)

@Dao
public interface MatchDao {
    @Query("SELECT f.*, m.groupKey, m.preferred, m.preferredSource FROM feed_matches m JOIN feed_items f ON f.source = m.source AND f.itemId = m.itemId")
    public fun observe(): Flow<List<MatchedItem>>

    @Query(
        "SELECT f.*, m.groupKey, m.preferred, m.preferredSource FROM feed_matches m JOIN feed_items f ON f.source = m.source AND f.itemId = m.itemId " +
            "WHERE m.linkId = :linkId",
    )
    public fun observeFor(linkId: Long): Flow<List<MatchedItem>>

    @Query("SELECT * FROM feed_matches")
    public suspend fun list(): List<FeedMatch>

    @Query(
        "SELECT DISTINCT f.* FROM feed_matches m JOIN feed_matches o ON o.groupKey = m.groupKey JOIN feed_items f ON f.source = o.source AND f.itemId = o.itemId " +
            "WHERE m.source = :source AND m.itemId = :itemId AND NOT (o.source = :source AND o.itemId = :itemId)",
    )
    public suspend fun copiesOf(source: String, itemId: String): List<FeedItem>

    @Insert public suspend fun insertAll(rows: List<FeedMatch>)

    @Query("DELETE FROM feed_matches WHERE linkId = :linkId")
    public suspend fun deleteFor(linkId: Long)

    @Query("DELETE FROM feed_matches")
    public suspend fun deleteAll()
}

/** The other copies of an item over its media links (ADR 0006), for the channel list (docs/library.md). */
public suspend fun Library.channelCopies(source: String, itemId: String): List<FeedItem> = db.matches().copiesOf(source, itemId)

/**
 * Matched items by their key and groups, for the "also on" icons, Play on and one copy per video or entry in a list. Built from every media
 * link's rows (the Feed's view, [matchIndex]) or from one link's ([matchIndex] with a link id); an item may be in several groups.
 */
public class MatchIndex(rows: List<MatchedItem>) {
    private val byKey: Map<ItemKey, List<MatchedItem>> = rows.groupBy { ItemKey(it.item.source, it.item.itemId) }
    private val byGroup: Map<String, List<MatchedItem>> = rows.groupBy { it.groupKey }

    /** The other copies of [key] over all its groups, distinct, the shown ones first; empty for an item that has none. */
    public fun otherCopies(key: ItemKey): List<FeedItem> = byKey[key].orEmpty().flatMap { m -> byGroup[m.groupKey].orEmpty().filter { it !== m } }
        .sortedByDescending { it.preferred }.map { it.item }
        .filter { ItemKey(it.source, it.itemId) != key }.distinctBy { ItemKey(it.source, it.itemId) }

    /** Whether [key] steps aside for a group's shown copy in a list that keeps [sources] (empty: every source); any of its groups decides. */
    public fun yields(key: ItemKey, sources: Set<String> = emptySet()): Boolean = byKey[key].orEmpty().any { m ->
        !m.preferred && (sources.isEmpty() || m.preferredSource in sources) && byGroup[m.groupKey].orEmpty().any { it.preferred }
    }

    public fun isEmpty(): Boolean = byKey.isEmpty()

    public companion object {
        public val EMPTY: MatchIndex = MatchIndex(emptyList())
    }
}

/** [items] with one copy per matched video: a copy that [MatchIndex.yields] to its shown copy is left out. */
public fun oneCopyEach(items: List<FeedItem>, index: MatchIndex, sources: Set<String> = emptySet()): List<FeedItem> = if (index.isEmpty()) items else items.filterNot { index.yields(ItemKey(it.source, it.itemId), sources) }

/** Every media link's matches, as the Feed applies them. */
public fun Library.matchIndex(): Flow<MatchIndex> = db.matches().observe().map(::MatchIndex)

/** Only media link [linkId]'s matches, for its page (ADR 0006). */
public fun Library.matchIndex(linkId: Long): Flow<MatchIndex> = db.matches().observeFor(linkId).map(::MatchIndex)

private val prefJson = Json { ignoreUnknownKeys = true }
private val stringList = ListSerializer(String.serializer())
private val stringSet = SetSerializer(String.serializer())

/** The order copies of one video are picked in (Settings › Extensions › Source order); sources not in it follow ([sourceOrder]). */
public val SourceOrderPref: Pref<List<String>> = Pref(
    "sources.order",
    PrefScope.SYNCED,
    emptyList(),
    { prefJson.encodeToString(stringList, it) },
    { s -> runCatching { prefJson.decodeFromString(stringList, s) }.getOrNull() },
)

/** Suggested links the user dismissed, as [linkPairKey]s; never suggested again. */
public val DismissedLinksPref: Pref<Set<String>> = Pref(
    "creators.dismissedLinks",
    PrefScope.SYNCED,
    emptySet(),
    { prefJson.encodeToString(stringSet, it) },
    { s -> runCatching { prefJson.decodeFromString(stringSet, s) }.getOrNull() },
)

private fun installOrder(extensions: List<InstalledExtension>): List<String> = extensions.sortedWith(compareBy<InstalledExtension>({ it.installedAtMillis }, { it.id })).map { it.id }

/** Every source in the order copies are picked in: the stored order, then RSS and the extensions in install order. */
public fun Library.sourceOrder(): Flow<List<String>> = combine(pref(SourceOrderPref), db.extensions().observeInstalled()) { stored, exts -> sourceOrder(stored, installOrder(exts)) }.distinctUntilChanged()

internal suspend fun Library.sourceOrderNow(): List<String> = sourceOrder(prefValue(SourceOrderPref), db.extensions().idsByInstall())

/** Stores [order] as the source order and picks every media link's copies again. */
public suspend fun Library.setSourceOrder(order: List<String>) {
    set(SourceOrderPref, order.distinct())
    rematchAll()
}

/** Media link [id] plays its copies from [source] when it has one there; null follows the source order. */
public suspend fun Library.setPreferredSource(id: Long, source: String?) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.mediaLinks().setPreferredSource(id, source)
            rematchMediaLinks(listOf(id))
        }
    }
}

/** Rebuilds the match groups of every media link; a change to links, the source order or a sync batch calls it. */
public suspend fun Library.rematchAll() {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.matches().deleteAll()
            rematchMediaLinks(db.mediaLinks().list().map { it.id })
        }
    }
}

/** The tables whose rows decide match groups; a sync batch that touches one rebuilds them. */
internal val MATCH_INPUTS: Set<String> = setOf("feed_items", "media_links", "media_link_members", "subscriptions", "settings", "extensions")

/** Device sync applied a batch that touched [tables]: rebuilds the match groups when it touched their inputs (docs/library.md). */
internal suspend fun Library.rematchAfterSync(tables: Set<String>) {
    if (tables.none { it in MATCH_INPUTS }) return
    try {
        rematchAll()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        CrashReports.error("matches", e)
        // why: stale groups only show a copy twice until the next feed write rebuilds them
    }
}

/** Rebuilds the groups of the media links [items] belong to through a member; runs inside the caller's transaction. */
internal suspend fun Library.rematchFor(items: List<FeedItem>) {
    if (items.isEmpty()) return
    val linksOf = db.mediaLinks().listMembers().groupBy({ it.key.subKey }, { it.linkId })
    if (linksOf.isEmpty()) return
    rematchMediaLinks(items.flatMap { linksOf[SubKey(it.source, it.creatorId)].orEmpty() }.distinct())
}

/** Rebuilds the groups of media links [ids] from their followed members' feed items ([copyGroups]); runs inside the caller's transaction. */
internal suspend fun Library.rematchMediaLinks(ids: Collection<Long>) {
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

/** The ones of [members] that are followed: a subscription of their source, id and kind exists. */
private fun followedMembers(members: List<MediaLinkMember>, kinds: Map<SubKey, SubscriptionKind>): List<MediaLinkMember> = members.filter { !it.key.isReference && kinds[SubKey(it.source, it.refId)] == it.kind }

// why: one read of the subscriptions per rebuild, not one lookup per member of each link inside the writer transaction
private suspend fun Library.subscriptionKinds(): Map<SubKey, SubscriptionKind> = db.subscriptions().list().associate { it.key to it.kind }

/**
 * Shares [entry] with every other copy of its item (ADR 0006): a video copy gets its position and finished mark; an entry copy (matched by
 * number) gets only a finished mark, as a row at position 0 when it has none.
 */
internal suspend fun Library.shareWithCopies(entry: HistoryEntry) {
    for (c in db.matches().copiesOf(entry.source, entry.itemId)) {
        val ref = c.entry
        if (ref == null) {
            db.history().upsert(entry.forCopy(c))
            continue
        }
        if (!entry.finished) continue
        val row = db.history().get(c.source, c.itemId)
        if (row?.finished == true) continue
        db.history().upsert(row?.copy(finished = true) ?: entry.forCopy(c).copy(positionMillis = 0, finished = true))
        recountTracked(c.source, ref.seriesId)
    }
}

// why: copies are published within days of each other, so the newest uploads of each member are enough to find one
private const val KNOWN_COPIES = 100

/**
 * Of [fresh] news, the first copies: an item that [copyGroups] matches with an item the feed already has (or an earlier kept one of [fresh])
 * from another followed member of one of its media links is not news (ADR 0006).
 */
internal suspend fun Library.onlyFirstCopies(fresh: List<FeedItem>): List<FeedItem> {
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

// why: a suggestion compares only recent uploads; three matches among them are plenty of evidence
private const val SUGGEST_ITEMS = 200

/**
 * Pairs of subscriptions that look like one channel or one work (ADR 0006 and docs/library.md): channel pairs with matching videos and series pairs
 * with similar titles, the most evidence first, then by the first one's name.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
public fun Library.linkSuggestions(): Flow<List<LinkSuggestion>> = combine(db.subscriptions().observe(), linkRows(), pref(DismissedLinksPref), feedChanges()) { subs, (c, m), dismissed, _ ->
    Triple(subs, mediaLinks(c, m, subs), dismissed)
}.mapLatest { (subs, links, dismissed) ->
    val cache = HashMap<SubKey, List<FeedItem>>()
    suspend fun items(s: Subscription) = cache.getOrPut(s.key) { db.feed().recent(s.source, s.creatorId, SUGGEST_ITEMS) }
    val channels = nameCandidates(subs, links, dismissed).mapNotNull { p -> suggestion(p, items(p.first), items(p.second)) }
    val types = HashMap<SubKey, ContentType?>()
    suspend fun type(s: Subscription) = types.getOrPut(s.key) { seriesType(s, items(s), links) }
    val series = seriesCandidates(subs, links, dismissed).mapNotNull { p ->
        seriesSuggestion(p, items(p.first), items(p.second), type(p.first), type(p.second))
    }
    (channels + series).sortedWith(compareByDescending<LinkSuggestion> { it.weight }.thenBy { it.a.name.lowercase() })
}.flowOn(defaultDispatcher)

// why: every feed write emits the count; a refresh writes many times, and each emission reruns the pairing
private const val FEED_DEBOUNCE_MILLIS = 3_000L

@OptIn(FlowPreview::class)
private fun Library.feedChanges(): Flow<Int> = flow {
    var first = true
    emitAll(db.feed().observeCount().debounce { if (first) 0L else FEED_DEBOUNCE_MILLIS }.onEach { first = false })
}

/**
 * Series [key]'s content type, as [seriesType] reads it: the most common type of its stored feed items, else the type cached on its
 * member rows; null for a channel, a reference member, or a series nothing is known of.
 */
public suspend fun Library.seriesTypeOf(key: MemberKey): ContentType? {
    if (key.kind != SubscriptionKind.SERIES || key.isReference) return null
    return db.feed().recent(key.source, key.refId, SUGGEST_ITEMS).groupingBy { it.type }.eachCount().maxByOrNull { it.value }?.key
        ?: db.mediaLinks().membersFor(key.source, key.refId).firstNotNullOfOrNull { m -> m.type.takeIf { m.kind == key.kind } }
}

/** Never suggests [s]'s pair again. */
public suspend fun Library.dismissLinkSuggestion(s: LinkSuggestion) {
    set(DismissedLinksPref, prefValue(DismissedLinksPref) + s.key)
}
