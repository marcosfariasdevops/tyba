package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.Dispatchers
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
 * One copy of a video a media link's channels posted on several sources (ADR 0040, 0071): its group ([groupKey]), its media link and whether
 * it is the copy shown ([preferred]); [preferredSource]/[preferredItemId] name the shown copy. Derived from the feed on each device.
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
    @Query("SELECT * FROM feed_matches") public suspend fun list(): List<FeedMatch>
    @Query(
        "SELECT DISTINCT f.* FROM feed_matches m JOIN feed_matches o ON o.groupKey = m.groupKey JOIN feed_items f ON f.source = o.source AND f.itemId = o.itemId " +
            "WHERE m.source = :source AND m.itemId = :itemId AND NOT (o.source = :source AND o.itemId = :itemId)",
    )
    public suspend fun copiesOf(source: String, itemId: String): List<FeedItem>
    @Insert public suspend fun insertAll(rows: List<FeedMatch>)
    @Query("DELETE FROM feed_matches WHERE linkId = :linkId") public suspend fun deleteFor(linkId: Long)
    @Query("DELETE FROM feed_matches") public suspend fun deleteAll()
}

/** Every matched item by its key and group, for the "also on" icons, Play on and one copy per video in a list. */
public class MatchIndex(rows: List<MatchedItem>) {
    private val byKey: Map<ItemKey, MatchedItem> = rows.associateBy { ItemKey(it.item.source, it.item.itemId) }
    private val byGroup: Map<String, List<MatchedItem>> = rows.groupBy { it.groupKey }

    /** The other copies of [key]'s video, the shown one first; empty for an item that has none. */
    public fun otherCopies(key: ItemKey): List<FeedItem> {
        val m = byKey[key] ?: return emptyList()
        return byGroup[m.groupKey].orEmpty().filter { it !== m }.sortedByDescending { it.preferred }.map { it.item }
    }

    /** Whether [key] steps aside for its group's shown copy in a list that keeps [sources] (empty: every source). */
    public fun yields(key: ItemKey, sources: Set<String> = emptySet()): Boolean {
        val m = byKey[key] ?: return false
        if (m.preferred || (sources.isNotEmpty() && m.preferredSource !in sources)) return false
        return byGroup[m.groupKey].orEmpty().any { it.preferred }
    }

    public fun isEmpty(): Boolean = byKey.isEmpty()

    public companion object {
        public val EMPTY: MatchIndex = MatchIndex(emptyList())
    }
}

/** [items] with one copy per matched video: a copy that [MatchIndex.yields] to its shown copy is left out. */
public fun oneCopyEach(items: List<FeedItem>, index: MatchIndex, sources: Set<String> = emptySet()): List<FeedItem> =
    if (index.isEmpty()) items else items.filterNot { index.yields(ItemKey(it.source, it.itemId), sources) }

public fun Library.matchIndex(): Flow<MatchIndex> = db.matches().observe().map(::MatchIndex)

private val prefJson = Json { ignoreUnknownKeys = true }
private val stringList = ListSerializer(String.serializer())
private val stringSet = SetSerializer(String.serializer())

/** The order copies of one video are picked in (Settings › Extensions › Source order); sources not in it follow ([sourceOrder]). */
public val SourceOrderPref: Pref<List<String>> = Pref(
    "sources.order", PrefScope.SYNCED, emptyList(),
    { prefJson.encodeToString(stringList, it) },
    { s -> runCatching { prefJson.decodeFromString(stringList, s) }.getOrNull() },
)

/** Suggested links the user dismissed, as [linkPairKey]s; never suggested again. */
public val DismissedLinksPref: Pref<Set<String>> = Pref(
    "creators.dismissedLinks", PrefScope.SYNCED, emptySet(),
    { prefJson.encodeToString(stringSet, it) },
    { s -> runCatching { prefJson.decodeFromString(stringSet, s) }.getOrNull() },
)

private fun installOrder(extensions: List<InstalledExtension>): List<String> =
    extensions.sortedWith(compareBy<InstalledExtension>({ it.installedAtMillis }, { it.id })).map { it.id }

/** Every source in the order copies are picked in: the stored order, then RSS and the extensions in install order. */
public fun Library.sourceOrder(): Flow<List<String>> =
    combine(pref(SourceOrderPref), db.extensions().observeInstalled()) { stored, exts -> sourceOrder(stored, installOrder(exts)) }.distinctUntilChanged()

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
            rematchCreators(listOf(id))
        }
    }
}

/** Rebuilds the match groups of every media link; a change to links, the source order or a sync batch calls it. */
public suspend fun Library.rematchAll() {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.matches().deleteAll()
            rematchCreators(db.mediaLinks().list().map { it.id })
        }
    }
}

/** The tables whose rows decide match groups; a sync batch that touches one rebuilds them. */
internal val MATCH_INPUTS: Set<String> = setOf("feed_items", "media_links", "media_link_members", "subscriptions", "settings", "extensions")

/** Device sync applied a batch that touched [tables]: rebuilds the match groups when it touched their inputs (ADR 0040). */
internal suspend fun Library.rematchAfterSync(tables: Set<String>) {
    if (tables.none { it in MATCH_INPUTS }) return
    try {
        rematchAll()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        // why: stale groups only show a copy twice until the next feed write rebuilds them
    }
}

/** Rebuilds the groups of the media links [items] belong to through a channel member; runs inside the caller's transaction. */
internal suspend fun Library.rematchFor(items: List<FeedItem>) {
    if (items.isEmpty()) return
    val linksOf = db.mediaLinks().listMembers().filter { it.kind == SubscriptionKind.CHANNEL }.groupBy({ it.key.subKey }, { it.linkId })
    if (linksOf.isEmpty()) return
    rematchCreators(items.flatMap { linksOf[SubKey(it.source, it.creatorId)].orEmpty() }.distinct())
}

/** Rebuilds the groups of media links [ids] from their followed channels' feed items; runs inside the caller's transaction. */
internal suspend fun Library.rematchCreators(ids: Collection<Long>) {
    if (ids.isEmpty()) return
    val order = sourceOrderNow()
    for (id in ids) {
        db.matches().deleteFor(id)
        val link = db.mediaLinks().get(id) ?: continue
        val rows = matchGroups(db.mediaLinks().channelUploads(id)).flatMap { g ->
            val shown = preferredCopy(g, order, link.preferredSource)
            val group = "$id:" + g[0].source + Char(31) + g[0].itemId
            g.map { FeedMatch(it.source, it.itemId, id, group, it === shown, shown.source, shown.itemId) }
        }
        if (rows.isNotEmpty()) db.matches().insertAll(rows)
    }
}

/** Writes [entry]'s position and finished mark to every other copy of its video. */
internal suspend fun Library.shareWithCopies(entry: HistoryEntry) {
    for (c in db.matches().copiesOf(entry.source, entry.itemId)) db.history().upsert(entry.forCopy(c))
}

// why: copies are published within days of each other, so the newest uploads of each member are enough to find one
private const val KNOWN_COPIES = 100

/** Of [fresh] news, the [firstCopies]: a copy of a video the feed already has from the same media link is not news. */
internal suspend fun Library.onlyFirstCopies(fresh: List<FeedItem>): List<FeedItem> {
    if (fresh.isEmpty()) return fresh
    // why: matching joins channels only (ADR 0071); a channel in several media links counts under its first one until step 3 of #149
    val members = db.mediaLinks().listMembers().filter { it.kind == SubscriptionKind.CHANNEL }
    val linkOf = members.groupBy({ it.key.subKey }, { it.linkId }).mapValues { (_, ids) -> ids.first() }
    val links = fresh.mapNotNull { linkOf[SubKey(it.source, it.creatorId)] }.toSet()
    if (links.isEmpty()) return fresh
    val known = members.filter { it.linkId in links }.map { it.key.subKey }.distinct().flatMap { db.feed().recent(it.source, it.creatorId, KNOWN_COPIES) }
    return firstCopies(fresh, known) { linkOf[it] }
}

// why: a suggestion compares only recent uploads; three matches among them are plenty of evidence
private const val SUGGEST_ITEMS = 200

/** Pairs of subscriptions that look like one creator on two sources (ADR 0040), the most matches first. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
public fun Library.linkSuggestions(): Flow<List<LinkSuggestion>> =
    combine(db.subscriptions().observe(), linkRows(), pref(DismissedLinksPref), feedChanges()) { subs, (c, m), dismissed, _ ->
        Triple(subs, mediaLinks(c, m, subs), dismissed)
    }.mapLatest { (subs, links, dismissed) ->
        val cache = HashMap<SubKey, List<FeedItem>>()
        suspend fun items(s: Subscription) = cache.getOrPut(s.key) { db.feed().recent(s.source, s.creatorId, SUGGEST_ITEMS) }
        nameCandidates(subs, links, dismissed).mapNotNull { p -> suggestion(p, items(p.first), items(p.second)) }
            .sortedWith(compareByDescending<LinkSuggestion> { it.matches.size }.thenBy { it.a.name.lowercase() })
    }.flowOn(Dispatchers.Default)

// why: every feed write emits the count; a refresh writes many times, and each emission reruns the pairing
private const val FEED_DEBOUNCE_MILLIS = 3_000L

private fun Library.feedChanges(): Flow<Int> = flow {
    var first = true
    emitAll(db.feed().observeCount().debounce { if (first) 0L else FEED_DEBOUNCE_MILLIS }.onEach { first = false })
}

/** Never suggests [s]'s pair again. */
public suspend fun Library.dismissLinkSuggestion(s: LinkSuggestion) {
    set(DismissedLinksPref, prefValue(DismissedLinksPref) + s.key)
}
