package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.feedKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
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
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

// why: FeedRepository.items and ContentGatekeeper.hiddenBy read the same rows, the second one without the gate
internal class FeedReads(
    private val db: TybaDatabase,
    private val groupRepository: GroupRepository,
    private val channelRepository: ChannelRepository,
    private val prefs: PrefStore,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for matching the rows in memory. */
    private val defaultDispatcher: CoroutineDispatcher,
) {
    /** The rows [FeedRepository.items] would list if the content gate dropped none. */
    fun beforeGate(filter: FeedFilter, limit: Int, text: String): Flow<List<FeedItem>> = page(filter, limit, text, flowOf(ContentGate()))

    /** The newest [limit] rows that pass [filter], [text], the distraction rules and [gate]; fewer only when there are no more. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun page(filter: FeedFilter, limit: Int, text: String, gate: Flow<ContentGate>): Flow<List<FeedItem>> {
        val scope = db.groups().observe().map { gs ->
            val g = filter.groupId?.let { id -> gs.firstOrNull { it.id == id } }
            g to filter.excludedGroups.mapNotNull { id -> gs.firstOrNull { it.id == id } }
        }.distinctUntilChanged().flatMapLatest { (g, excluded) ->
            if ((g != null && !g.allChannels) || excluded.isNotEmpty()) {
                groupRepository.grouped().map { s ->
                    GroupScope(
                        g,
                        if (g != null && !g.allChannels) s.membersOf(g.id).map { it.key.feedKey() } else emptyList(),
                        excluded.flatMap { eg -> s.membersOf(eg.id).flatMap { eg.leftOutKeys(it.key) } }.distinct(),
                    )
                }
            } else {
                flowOf(GroupScope(g, emptyList(), emptyList()))
            }
        }.map { it.within(filter.channel) }
        val mode = if (filter.categories.isEmpty() && filter.excludedCategories.isEmpty()) flowOf(CategoryMode.OFF) else groupRepository.categoryMode()
        val search = TextSearch(text)
        return combine(scope, mode, channelRepository.distractions(), prefs.pref(HideWatchedPref), gate) { g, m, d, w, shown -> FeedInputs(g, m, d, filter.hideFinished ?: w, shown) }.distinctUntilChanged()
            .flatMapLatest { (g, m, d, w, shown) ->
                filled(limit, { rows -> withContext(defaultDispatcher) { rows.filter { it.passes(d, shown) } } }) { n -> query(filter, search, g, m, d, w, n) }
            }
    }

    // why: by channel an item takes its subscription's category, by video (or a stale filter with the mode off) its own
    private fun query(filter: FeedFilter, text: TextSearch, scope: GroupScope, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = rows(filter, text, scope, mode, d, hideWatched, limit).settled()

    private fun rows(filter: FeedFilter, text: TextSearch, scope: GroupScope, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = with(FeedArgs(filter, text, scope, d, hideWatched)) {
        val dao = db.feed()
        val since = filter.recentSinceMillis
        val now = filter.recentNowMillis
        when {
            categories.isEmpty() && excludedCategories.isEmpty() -> if (since != null && now != null) {
                dao.observeFilteredRecent(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, noExcludedGroup, excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, excludedSources.isEmpty(), excludedSources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, since, now, limit,
                )
            } else {
                dao.observeFiltered(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, noExcludedGroup, excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, excludedSources.isEmpty(), excludedSources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, limit,
                )
            }

            mode == CategoryMode.CHANNEL -> if (since != null && now != null) {
                dao.observeFilteredByChannelCategoryRecent(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, noExcludedGroup, excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, excludedSources.isEmpty(), excludedSources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, since, now, limit,
                )
            } else {
                dao.observeFilteredByChannelCategory(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, noExcludedGroup, excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, excludedSources.isEmpty(), excludedSources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, limit,
                )
            }

            else -> if (since != null && now != null) {
                dao.observeFilteredByItemCategoryRecent(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, noExcludedGroup, excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, excludedSources.isEmpty(), excludedSources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, since, now, limit,
                )
            } else {
                dao.observeFilteredByItemCategory(
                    noGroup, allChannels, members, memberSources, memberCreators, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes, noExcludedGroup, excludedGroupMembers,
                    anyType, types, series, anyExcludedType, excludedTypes, excludedSeries, sources.isEmpty(), sources, excludedSources.isEmpty(), excludedSources, showShorts, showLives, showMembersOnly, showWatched, frequencies.isEmpty(), frequencies, excludedFrequencies.isEmpty(), excludedFrequencies, anyText, textPattern, categories.isEmpty(), categories, excludedCategories.isEmpty(), excludedCategories, limit,
                )
            }
        }
    }
}

/**
 * What the picked group and channel leave: the selected [group] and, unless it holds all channels, the [feedKey]s of the subscriptions it holds
 * (docs/library.md), or the picked channel's alone while it is among them. [picked] says that a channel is picked.
 */
private data class GroupScope(val group: Group?, val members: List<String>, val excludedMembers: List<String>, val picked: Boolean = false) {
    fun within(channel: SubKey?): GroupScope {
        val key = channel?.feedKey() ?: return this
        return copy(members = listOf(key).filter { group == null || group.allChannels || it in members }, picked = true)
    }
}

/** How FEED_WHERE's excluded members name [member] of this group: every item of it, or the ones of the group's types when it has some. */
private fun Group.leftOutKeys(member: SubKey): List<String> = if (types.isEmpty()) listOf(member.feedKey()) else types.map { member.feedKey() + Char(31) + it.name }

private fun FeedItem.passes(d: Distractions, gate: ContentGate): Boolean = gate.visibility(this) != ContentVisibility.HIDE && !d.hides(Surface.FEED, candidate())

/**
 * Hidden words and the content gate match in memory, not in SQL, so the page is kept full by reading more rows: [limit], then double that,
 * and so on until [limit] items are [kept] or SQL has no more rows. Nothing is emitted for a read that came up short, so a page under
 * [limit] always means the end of the list.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun filled(limit: Int, kept: suspend (List<FeedItem>) -> List<FeedItem>, query: (Int) -> Flow<List<FeedItem>>): Flow<List<FeedItem>> = flow {
    val fetch = MutableStateFlow(limit)
    emitAll(
        fetch.flatMapLatest { n ->
            query(n).transform { rows ->
                val found = kept(rows)
                if (found.size >= limit || rows.size < n) emit(found.take(limit)) else fetch.value = n * 2
            }
        },
    )
}

private data class FeedInputs(val scope: GroupScope, val mode: CategoryMode, val distractions: Distractions, val hideWatched: Boolean, val gate: ContentGate)

private fun List<String>.toJsonArray(): String = Json.encodeToString(ListSerializer(String.serializer()), this)

// why: the DAO takes a flag per set, because an empty set means "any" and not "none"; this maps the filter to them once
private class FeedArgs(filter: FeedFilter, text: TextSearch, scope: GroupScope, d: Distractions, hideWatched: Boolean) {
    private val group = scope.group

    val noGroup = group == null && !scope.picked
    val allChannels = !scope.picked && (group?.allChannels ?: true)
    val members = scope.members.toJsonArray()
    val memberSources = scope.members.map { it.substringBefore(Char(31)) }.distinct()
    val memberCreators = scope.members.map { it.substringAfter(Char(31)) }.distinct().toJsonArray()
    val groupSources = group?.sources.orEmpty().toList()
    val groupTypes = group?.types.orEmpty().map { it.name }
    val noExcludedGroup = scope.excludedMembers.isEmpty()
    val excludedGroupMembers = scope.excludedMembers.toJsonArray()
    val types = filter.types.map { it.name }
    val series = filter.series
    val anyType = types.isEmpty() && !series
    val excludedTypes = filter.excludedTypes.map { it.name }
    val excludedSeries = filter.excludedSeries
    val anyExcludedType = excludedTypes.isEmpty() && !excludedSeries
    val sources = filter.sources.toList()
    val excludedSources = filter.excludedSources.toList()
    val showShorts = !d.hideShorts
    val showLives = !d.hideLives
    val showMembersOnly = !d.hideMembersOnly
    val showWatched = !hideWatched
    val frequencies = filter.frequencies.map { it.name }
    val excludedFrequencies = filter.excludedFrequencies.map { it.name }
    val categories = filter.categories.toList()
    val excludedCategories = filter.excludedCategories.toList()
    val anyText = text.isBlank
    val textPattern = text.globs()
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
