package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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

/**
 * Matched items by their key and groups, for the "also on" icons, Play on and one copy per video or entry in a list. Built from every media
 * link's rows (the Feed's view, [MediaLinkRepository.matchIndex]) or from one link's ([MediaLinkRepository.matchIndex] with a link id); an item may be in several groups.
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

private val prefJson = Json { ignoreUnknownKeys = true }
private val stringList = ListSerializer(String.serializer())
private val stringSet = SetSerializer(String.serializer())

/** The order copies of one video are picked in (Settings › Extensions › Source order); sources not in it follow ([MediaLinkRepository.sourceOrder]). */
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

internal fun installOrder(extensions: List<InstalledExtension>): List<String> = extensions.sortedWith(compareBy<InstalledExtension>({ it.installedAtMillis }, { it.id })).map { it.id }

/** The tables whose rows decide match groups; a sync batch that touches one rebuilds them. */
internal val MATCH_INPUTS: Set<String> = setOf("feed_items", "media_links", "media_link_members", "subscriptions", "settings", "extensions")

// why: a suggestion compares only recent uploads; three matches among them are plenty of evidence
internal const val SUGGEST_ITEMS = 200
