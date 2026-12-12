package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transform

public data class FeedFilter(
    val groupId: Long? = null,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    /** Source categories (API 1.6.0) to keep, matched per item or per channel by the [CategoryMode]; an item whose category is not known yet is left out. */
    val categories: Set<String> = emptySet(),
    /** Upload frequencies to keep, by the channel's stored gap ([uploadFrequency]). */
    val frequencies: Set<UploadFrequency> = emptySet(),
)

public fun Group.includes(source: String, member: Boolean): Boolean = (allChannels || member) && (sources.isEmpty() || source in sources)

/** How many items the feed shows at first; the screen asks for this many more each time it scrolls near the end. */
public const val FEED_PAGE: Int = 200

/**
 * The newest [limit] feed items that pass [filter], newest first, updated on every write. A [FeedFilter.groupId]
 * that no longer exists acts as no group. Filtering and the limit run in SQL, so a write re-reads at most [limit] rows;
 * with hidden words set it reads more as needed to fill the page.
 */
public fun Library.feed(filter: FeedFilter, limit: Int = FEED_PAGE, text: String = ""): Flow<List<FeedItem>> = gated(feedBeforeGate(filter, limit, text))

/** The rows [feed] reads, before the content gate drops any. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Library.feedBeforeGate(filter: FeedFilter, limit: Int, text: String): Flow<List<FeedItem>> {
    val group = filter.groupId?.let { id -> db.groups().observe().map { gs -> gs.firstOrNull { it.id == id } } } ?: flowOf(null)
    val scope = group.distinctUntilChanged().flatMapLatest { g ->
        if (g != null && !g.allChannels) {
            groupedSubscriptions().map { s -> GroupScope(g, s.membersOf(g.id).map { it.key.feedKey() }) }
        } else {
            flowOf(GroupScope(g, emptyList()))
        }
    }
    val mode = if (filter.categories.isEmpty()) flowOf(CategoryMode.OFF) else categoryMode()
    return combine(scope, mode, distractions(), pref(HideWatchedPref)) { g, m, d, w -> FeedInputs(g, m, d, w) }.distinctUntilChanged()
        .flatMapLatest { (g, m, d, w) -> if (d.filtersAfterSql(Surface.FEED)) withoutHiddenWords(d, limit) { n -> feedQuery(filter, text, g, m, d, w, n) } else feedQuery(filter, text, g, m, d, w, limit) }
}

/** The selected group and, unless it holds all channels, the [feedKey]s of the subscriptions it holds (docs/library.md). */
private data class GroupScope(val group: Group?, val members: List<String>)

/** The most rows read from SQL, as a multiple of the page, to fill a page that hidden words thin out (docs/library.md). */
private const val OVERFETCH_MAX: Int = 32

/**
 * Hidden words match in memory, not in SQL, so the page is kept full by reading more rows: [limit], then double that, and so on until
 * [limit] items survive, SQL has no more rows, or [OVERFETCH_MAX] pages were read. Nothing is emitted for a read that came up short.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun withoutHiddenWords(d: Distractions, limit: Int, query: (Int) -> Flow<List<FeedItem>>): Flow<List<FeedItem>> = flow {
    val fetch = MutableStateFlow(limit)
    emitAll(
        fetch.flatMapLatest { n ->
            query(n).transform { rows ->
                val kept = rows.filterNot { d.hides(Surface.FEED, it.candidate()) }
                if (kept.size >= limit || rows.size < n || n >= limit * OVERFETCH_MAX) emit(kept.take(limit)) else fetch.value = n * 2
            }
        },
    )
}

/** Feed › Hide watched: leaves out items whose history says finished. */
public val HideWatchedPref: Pref<Boolean> = boolPref("feed.hideWatched", PrefScope.SYNCED, false)

private data class FeedInputs(val scope: GroupScope, val mode: CategoryMode, val distractions: Distractions, val hideWatched: Boolean)

// why: the DAO takes a flag per set, because an empty set means "any" and not "none"; this maps the filter to them once
private class FeedArgs(filter: FeedFilter, text: String, scope: GroupScope, d: Distractions, hideWatched: Boolean) {
    private val group = scope.group
    val noGroup = group == null
    val allChannels = group?.allChannels ?: true
    val members = scope.members
    val memberSources = members.map { it.substringBefore(Char(31)) }.distinct()
    val memberCreators = members.map { it.substringAfter(Char(31)) }.distinct()
    val groupSources = group?.sources.orEmpty().toList()
    val groupTypes = group?.types.orEmpty().map { it.name }
    val types = filter.types.map { it.name }
    val sources = filter.sources.toList()
    val showShorts = !d.hideShorts
    val showLives = !d.hideLives
    val showMembersOnly = !d.hideMembersOnly
    val showWatched = !hideWatched
    val frequencies = filter.frequencies.map { it.name }
    val categories = filter.categories.toList()
    val anyText = text.isBlank()
    val textPattern = "%" + text.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
}

// why: by channel an item takes its subscription's category, by video (or a stale filter with the mode off) its own
private fun Library.feedQuery(filter: FeedFilter, text: String, scope: GroupScope, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = feedRows(filter, text, scope, mode, d, hideWatched, limit).settled()

// why: a refresh and every applied sync batch write feed_items many times; each write re-reads the page and recomposes the grid.
// The first read of a query (a new filter or setting) stays immediate.
private const val FEED_DEBOUNCE_MILLIS = 1_000L

@OptIn(FlowPreview::class)
private fun Flow<List<FeedItem>>.settled(): Flow<List<FeedItem>> = flow {
    var first = true
    emitAll(debounce { if (first) 0L else FEED_DEBOUNCE_MILLIS }.onEach { first = false })
}

private fun Library.feedRows(filter: FeedFilter, text: String, scope: GroupScope, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = with(FeedArgs(filter, text, scope, d, hideWatched)) {
    val dao = db.feed()
    when {
        categories.isEmpty() -> dao.observeFiltered(
            noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, anyText, textPattern, limit,
        )

        mode == CategoryMode.CHANNEL -> dao.observeFilteredByChannelCategory(
            noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, anyText, textPattern, categories, limit,
        )

        else -> dao.observeFilteredByItemCategory(
            noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, anyText, textPattern, categories, limit,
        )
    }
}
