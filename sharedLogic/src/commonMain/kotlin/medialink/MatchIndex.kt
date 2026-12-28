package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MatchedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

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

    override fun equals(other: Any?): Boolean = this === other || (other is MatchIndex && byKey == other.byKey && byGroup == other.byGroup)

    override fun hashCode(): Int = 31 * byKey.hashCode() + byGroup.hashCode()

    public companion object {
        public val EMPTY: MatchIndex = MatchIndex(emptyList())
    }
}

/** [items] with one copy per matched video: a copy that [MatchIndex.yields] to its shown copy is left out. */
public fun oneCopyEach(items: List<FeedItem>, index: MatchIndex, sources: Set<String> = emptySet()): List<FeedItem> = if (index.isEmpty()) items else items.filterNot { index.yields(ItemKey(it.source, it.itemId), sources) }

private val prefJson = Json { ignoreUnknownKeys = true }
private val stringList = ListSerializer(String.serializer())
private val stringSet = SetSerializer(String.serializer())

/** The order copies of one video are picked in (Settings › Sources & extensions › Source order); sources not in it follow ([MediaLinkRepository.sourceOrder]). */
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
internal val MATCH_INPUTS: Set<String> = setOf("feed_items", "media_links", "media_link_members", "subscriptions", "settings", "extensions") + WORK_INPUTS

/** The tables that say which entries of a work's sources are one (ADR 0030). */
internal val WORK_INPUTS: Set<String> get() = setOf("work_sources", "entry_places")

// why: a suggestion compares only recent uploads; three matches among them are plenty of evidence
internal const val SUGGEST_ITEMS = 200
