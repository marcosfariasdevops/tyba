package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.feedKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transform

// why: FeedRepository.items and ContentGatekeeper.hiddenBy read the same rows before the gate
internal class FeedReads(
    private val db: TybaDatabase,
    private val groupRepository: GroupRepository,
    private val channelRepository: ChannelRepository,
    private val prefs: PrefStore,
) {
    /** The rows [FeedRepository.items] reads, before the content gate drops any. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun beforeGate(filter: FeedFilter, limit: Int, text: String): Flow<List<FeedItem>> {
        val scope = db.groups().observe().map { gs ->
            val g = filter.groupId?.let { id -> gs.firstOrNull { it.id == id } }
            g to filter.excludedGroups.mapNotNull { id -> gs.firstOrNull { it.id == id } }
        }.distinctUntilChanged().flatMapLatest { (g, excluded) ->
            if ((g != null && !g.allChannels) || excluded.isNotEmpty()) {
                groupRepository.grouped().map { s ->
                    GroupScope(
                        g,
                        if (g != null && !g.allChannels) s.membersOf(g.id).map { it.key.feedKey() } else emptyList(),
                        excluded.flatMap { eg -> s.membersOf(eg.id).map { it.key.feedKey() } }.distinct(),
                    )
                }
            } else {
                flowOf(GroupScope(g, emptyList(), emptyList()))
            }
        }
        val mode = if (filter.categories.isEmpty() && filter.excludedCategories.isEmpty()) flowOf(CategoryMode.OFF) else groupRepository.categoryMode()
        return combine(scope, mode, channelRepository.distractions(), prefs.pref(HideWatchedPref)) { g, m, d, w -> FeedInputs(g, m, d, w) }.distinctUntilChanged()
            .flatMapLatest { (g, m, d, w) -> if (d.filtersAfterSql(Surface.FEED)) withoutHiddenWords(d, limit) { n -> query(filter, text, g, m, d, w, n) } else query(filter, text, g, m, d, w, limit) }
    }

    // why: by channel an item takes its subscription's category, by video (or a stale filter with the mode off) its own
    private fun query(filter: FeedFilter, text: String, scope: GroupScope, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = rows(filter, text, scope, mode, d, hideWatched, limit).settled()

    private fun rows(filter: FeedFilter, text: String, scope: GroupScope, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = with(FeedArgs(filter, text, scope, d, hideWatched)) {
        val dao = db.feed()
        val since = filter.recentSinceMillis
        val now = filter.recentNowMillis
        when {
            categories.isEmpty() && excludedCategories.isEmpty() -> if (since != null && now != null) {
                dao.observeFilteredRecent(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, excludedGroupMembers.isEmpty(), excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, since, now, limit,
                )
            } else {
                dao.observeFiltered(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, excludedGroupMembers.isEmpty(), excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, limit,
                )
            }

            mode == CategoryMode.CHANNEL -> if (since != null && now != null) {
                dao.observeFilteredByChannelCategoryRecent(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, excludedGroupMembers.isEmpty(), excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, since, now, limit,
                )
            } else {
                dao.observeFilteredByChannelCategory(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, excludedGroupMembers.isEmpty(), excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, limit,
                )
            }

            else -> if (since != null && now != null) {
                dao.observeFilteredByItemCategoryRecent(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, excludedGroupMembers.isEmpty(), excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, since, now, limit,
                )
            } else {
                dao.observeFilteredByItemCategory(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, excludedGroupMembers.isEmpty(), excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, limit,
                )
            }
        }
    }
}

/** The selected group and, unless it holds all channels, the [feedKey]s of the subscriptions it holds (docs/library.md). */
private data class GroupScope(val group: Group?, val members: List<String>, val excludedMembers: List<String>)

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
    val excludedGroupMembers = scope.excludedMembers
    val types = filter.types.map { it.name }
    val series = filter.series
    val anyType = types.isEmpty() && !series
    val excludedTypes = filter.excludedTypes.map { it.name }
    val excludedSeries = filter.excludedSeries
    val anyExcludedType = excludedTypes.isEmpty() && !excludedSeries
    val sources = filter.sources.toList()
    val showShorts = !d.hideShorts
    val showLives = !d.hideLives
    val showMembersOnly = !d.hideMembersOnly
    val showWatched = !hideWatched
    val frequencies = filter.frequencies.map { it.name }
    val excludedFrequencies = filter.excludedFrequencies.map { it.name }
    val categories = filter.categories.toList()
    val excludedCategories = filter.excludedCategories.toList()
    val anyText = text.isBlank()
    val textPattern = "%" + text.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
}

// why: a refresh and every applied sync batch write feed_items many times; each write re-reads the page and recomposes the grid.
// The first read of a query (a new filter or setting) stays immediate.
private const val FEED_DEBOUNCE_MILLIS = 1_000L

@OptIn(FlowPreview::class)
internal fun <T> Flow<T>.settled(): Flow<T> = flow {
    var first = true
    emitAll(debounce { if (first) 0L else FEED_DEBOUNCE_MILLIS }.onEach { first = false })
}

// why: the counts go through every feed row, so the writes settle before the read and not after it

/** [FeedDao.typeCounts][io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedDao.typeCounts] again once the feed's or the subscriptions' writes settle. */
internal fun TybaDatabase.settledTypeCounts(): Flow<List<SubscriptionTypeCount>> = invalidationTracker.createFlow("feed_items", "subscriptions").settled().conflate().map { feed().typeCounts() }
