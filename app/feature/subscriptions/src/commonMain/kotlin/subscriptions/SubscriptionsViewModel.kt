package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.subscriptionRows
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetRows
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What Subscriptions draws (docs/ui.md). [subscriptions] and [links] are null until loaded, so the first frame is not "no subscriptions"; [rows] is
 * what [filter] and the search leave of them in the order [sort], and [narrowed] whether either of them is on; [news] is what waits in the Inbox of each follow, null
 * until read, [suggestions] the pairs worth linking, null until they are compared, and [twins] the lowercase names that more than one follow has; [groupsFor] (with [groupsLink] for a media link row), [linkFor], [suggesting] and [unsubFor] are the open dialogs.
 */
@Immutable
data class SubscriptionsUiState(
    val subscriptions: List<Subscription>? = null,
    val links: MediaLinks? = null,
    val suggestions: List<LinkSuggestion>? = null,
    val grouped: GroupedSubscriptions? = null,
    val memberships: Map<SubKey, List<Group>> = emptyMap(),
    val categoriesOf: Map<SubKey, Set<String>> = emptyMap(),
    val choices: ScopeChoices? = null,
    val rows: List<SubscriptionRow> = emptyList(),
    val sort: SubscriptionSort = SubscriptionSort.NAME,
    val news: Map<SubKey, FollowNews>? = null,
    val twins: Set<String> = emptySet(),
    val filter: FacetFilterState = FacetFilterState(),
    val narrowed: Boolean = false,
    val groupsFor: List<SubKey>? = null,
    val groupsLink: Long? = null,
    val linkFor: SubKey? = null,
    val suggesting: Boolean = false,
    val unsubFor: Subscription? = null,
    /** The chip whose channels are open, with their auto-categories in [inspectCategories]. */
    val inspecting: ChipInspect? = null,
    val inspectCategories: Map<SubKey, Set<String>> = emptyMap(),
    val density: FeedDensity = LayoutScreen.SUBSCRIPTIONS.default,
    val sources: InstalledSources = InstalledSources(),
    /** A refresh round runs. */
    val refreshing: Boolean = false,
    /** The new-uploads switch is on, so a channel's bell offers its notification mode. */
    val newUploads: Boolean = false,
    /** Which channels notify unless their own bell says otherwise. */
    val notifyFor: NotifyFor = NotifyFor.ALL,
)

/**
 * The Subscriptions list's state over the repositories (docs/ui.md): the channels and media links, narrowed by the search and the filters, with what is new in each, and the dialogs on them.
 * The search, the filters, the order and the open dialogs live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModel(
    private val subscriptions: SubscriptionRepository,
    private val groups: GroupRepository,
    private val mediaLinks: MediaLinkRepository,
    private val feed: FeedRepository,
    inbox: InboxRepository,
    private val titles: TitlesReload,
    private val prefs: PrefStore,
    layout: LayoutDensityUseCase,
    installedSources: InstalledSourcesUseCase,
    handle: SavedStateHandle,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for narrowing and sorting the rows in memory. */
    defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    /** What narrows the rows by media, group, source, category, upload frequency and status. */
    val filters = FacetFilters(handle)

    private val queryFlow = handle.getMutableStateFlow(QUERY, "")

    /** The search query. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(queryFlow.value)
        private set

    private val sort = handle.getMutableStateFlow(SORT, SubscriptionSort.NAME.name)
    private val groupsFor = handle.getMutableStateFlow<ArrayList<String>?>(GROUPS_FOR, null)
    private val groupsLink = handle.getMutableStateFlow<Long?>(GROUPS_LINK, null)
    private val linkFor = handle.getMutableStateFlow<String?>(LINK_FOR, null)
    private val suggesting = handle.getMutableStateFlow(SUGGESTING, false)
    private val unsubFor = handle.getMutableStateFlow<String?>(UNSUB_FOR, null)
    private val inspecting = handle.getMutableStateFlow<String?>(INSPECT, null)

    private val choices = groups.scopeChoices()

    private val categoriesOf = choices.map { it.categoryMode }.distinctUntilChanged().flatMapLatest { mode: CategoryMode -> groups.subscriptionCategories(mode) }

    private val data = combine(subscriptions.follows(), mediaLinks.mediaLinks(), groups.grouped(), groups.bySubscription()) { subs, links, grouped, memberships ->
        Data(subs, links, grouped, memberships)
    }

    // why: shared from viewModelScope, so the picks are dropped on Main, where the filters are edited, before the rows are narrowed by them
    private val listed = combine(data, categoriesOf, choices, feed.familiesByFollow()) { d, cats, c, families ->
        Listed(d, cats, c, SubscriptionFacets(d.grouped, cats, c, families))
    }.flowOn(defaultDispatcher).onEach { filters.retain(it.facets::has) }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), replay = 1)

    private val narrowed = combine(listed, filters.state, queryFlow) { l, f, q ->
        val search = TextSearch(q)
        Narrowed(l, l.rows.narrowed(f.picks).filter { it.foundBy(search) }, l.rows.offered(f, l.facets.order), f.picks.activeCount > 0 || !search.isBlank)
    }

    // why: null until the Inbox is read, so a long one never holds the list back; its counts change through a refresh round, so they come after the facets
    private val news = inbox.pendingByFollow().late()

    // why: comparing thousands of names takes longer than the list, which never waits for it
    private val suggestions = mediaLinks.linkSuggestions().late()

    private val ordered = combine(narrowed, news, sort) { n, waiting, by ->
        val order = SubscriptionSort.entries.firstOrNull { it.name == by } ?: SubscriptionSort.NAME
        Ordered(n, n.rows.sortedFor(order, waiting.orEmpty()), order, waiting)
    }

    private val dialogs = combine(groupsFor, groupsLink, linkFor, suggesting) { keys, link, pick, suggest ->
        Dialogs(keys?.map(::decode), link, pick?.let(::decode), suggest)
    }

    // why: the channels' categories are read only while a category's channels dialog is open
    private val inspectCategories = inspecting.flatMapLatest { key -> if (key?.startsWith(CATEGORY_KEY) == true) groups.channelCategories() else flowOf(emptyMap()) }

    private val asked = combine(unsubFor, inspecting, inspectCategories) { unsub, inspect, cats -> Asked(unsub, inspect, cats) }

    private val density = layout.density(LayoutScreen.SUBSCRIPTIONS)

    private val shown = combine(density, installedSources.sources(), feed.updates.map { it.running }.distinctUntilChanged(), prefs.pref(NewUploadsPref), prefs.pref(NotifyForPref)) { d, sources, running, uploads, notifyFor ->
        Shown(d, sources, running, uploads, notifyFor)
    }

    val uiState: StateFlow<SubscriptionsUiState> = combine(ordered, suggestions, dialogs, asked, shown) { o, suggested, dlg, ask, shown ->
        val n = o.narrowed
        val d = n.listed.data
        SubscriptionsUiState(
            d.subscriptions, d.links, suggested, d.grouped, d.memberships, n.listed.categoriesOf, n.listed.choices, o.rows, o.sort, o.news, n.listed.twins, n.filter, n.narrowed,
            dlg.groupsFor, dlg.groupsLink, dlg.linkFor, dlg.suggesting, ask.unsubFor?.let { u -> d.subscriptions.firstOrNull { it.key == decode(u) } },
            inspectOf(ask.inspecting, n.listed.choices), ask.categories, shown.density, shown.sources, shown.refreshing, shown.newUploads, shown.notifyFor,
        )
    }.flowOn(defaultDispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SubscriptionsUiState(density = density.value, filter = filters.now))

    fun search(text: String) {
        query = text
        queryFlow.value = text
    }

    fun sortBy(order: SubscriptionSort) {
        sort.value = order.name
    }

    /** Opens the Groups dialog for [keys], or for media link [link] (ADR 0006: the link itself is ticked in the groups, not its members). */
    fun openGroups(keys: List<SubKey>, link: Long?) {
        groupsLink.value = link
        groupsFor.value = ArrayList(keys.map(::encode))
    }

    fun closeGroups() {
        groupsFor.value = null
        groupsLink.value = null
    }

    fun saveGroups(keys: List<SubKey>, ticked: Set<Long>, link: Long?) {
        closeGroups()
        viewModelScope.launch { groups.setGroupsOfAll(keys, ticked, listOfNotNull(link)) }
    }

    /** Opens the add-to-media-link picker for [key]; null closes it. */
    fun pickLink(key: SubKey?) {
        linkFor.value = key?.let(::encode)
    }

    fun showSuggestions(show: Boolean) {
        suggesting.value = show
    }

    /** Asks to unsubscribe from [sub]; null closes the question. */
    fun askUnsubscribe(sub: Subscription?) {
        unsubFor.value = sub?.let { encode(it.key) }
    }

    fun unsubscribe(sub: Subscription) {
        askUnsubscribe(null)
        viewModelScope.launch { subscriptions.remove(sub.source, sub.creatorId) }
    }

    /** Opens the channels of the chip [target], or closes the list for null. */
    fun inspect(target: ChipInspect?) {
        inspecting.value = when (target) {
            is ChipInspect.UserGroup -> GROUP_KEY + target.group.id
            is ChipInspect.AutoCategory -> CATEGORY_KEY + target.category
            is ChipInspect.Type, ChipInspect.Series, is ChipInspect.Frequency -> null
            null -> null
        }
    }

    /** Stores the View button's pick as the Subscriptions list's layout. */
    fun setDensity(density: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.SUBSCRIPTIONS.pref, density) }
    }

    /** One refresh round, as pulling the list asks for. */
    fun refresh() {
        feed.refreshLater()
    }

    /** Stores [mode] as when [sub]'s new uploads notify. */
    fun setNotify(sub: Subscription, mode: NotifyMode) {
        viewModelScope.launch { subscriptions.setNotify(sub, mode) }
    }

    /** Shows or hides [sub]'s pending entries in the Inbox. */
    fun setShowInInbox(sub: Subscription, shown: Boolean) {
        viewModelScope.launch { subscriptions.setShowInInbox(sub, shown) }
    }

    /** Drops [suggestion] from the suggested links. */
    fun dismissSuggestion(suggestion: LinkSuggestion) {
        viewModelScope.launch { mediaLinks.dismissLinkSuggestion(suggestion) }
    }

    /** The channels on screen now: their avatars load and their titles reload once scrolling settles. */
    fun onScreen(onScreen: List<Subscription>) {
        feed.fetchAvatarsOnScreen(onScreen)
        titles.onScreen(onScreen.map { it.key })
    }

    fun toggleAlwaysArchive(sub: Subscription) {
        viewModelScope.launch { subscriptions.setAlwaysArchive(sub.key, sub.alwaysArchiveSinceMillis == null) }
    }

    /** This flow with null until it answers. */
    private fun <T : Any> Flow<T>.late(): Flow<T?> {
        // why: coming back to the page starts with what it showed last, not with cards that say nothing or a list without its first entry
        val held = MutableStateFlow<T?>(null)
        return onEach { held.value = it }.map<T, T?> { it }.onStart { emit(held.value) }
    }

    private class Data(val subscriptions: List<Subscription>, val links: MediaLinks, val grouped: GroupedSubscriptions, val memberships: Map<SubKey, List<Group>>)

    private fun inspectOf(key: String?, choices: ScopeChoices): ChipInspect? = when {
        key == null -> null
        key.startsWith(GROUP_KEY) -> choices.groups.firstOrNull { it.id == key.removePrefix(GROUP_KEY).toLongOrNull() }?.let { ChipInspect.UserGroup(it) }
        key.startsWith(CATEGORY_KEY) -> ChipInspect.AutoCategory(key.removePrefix(CATEGORY_KEY))
        else -> null
    }

    private class Listed(val data: Data, val categoriesOf: Map<SubKey, Set<String>>, val choices: ScopeChoices, val facets: SubscriptionFacets) {
        val rows = FacetRows(subscriptionRows(data.subscriptions, data.links, unfiltered = true), facets::of)
        val twins: Set<String> = data.subscriptions.groupingBy { it.name.lowercase() }.eachCount().filterValues { it > 1 }.keys
    }

    private class Narrowed(val listed: Listed, val rows: List<SubscriptionRow>, val filter: FacetFilterState, val narrowed: Boolean)

    private class Ordered(val narrowed: Narrowed, val rows: List<SubscriptionRow>, val sort: SubscriptionSort, val news: Map<SubKey, FollowNews>?)

    private class Asked(val unsubFor: String?, val inspecting: String?, val categories: Map<SubKey, Set<String>>)

    private class Shown(val density: FeedDensity, val sources: InstalledSources, val refreshing: Boolean, val newUploads: Boolean, val notifyFor: NotifyFor)

    private class Dialogs(val groupsFor: List<SubKey>?, val groupsLink: Long?, val linkFor: SubKey?, val suggesting: Boolean)

    private companion object {
        const val QUERY = "query"
        const val SORT = "sort"
        const val GROUPS_FOR = "groupsFor"
        const val GROUPS_LINK = "groupsLink"
        const val LINK_FOR = "linkFor"
        const val SUGGESTING = "suggesting"
        const val UNSUB_FOR = "unsubFor"
        const val INSPECT = "inspect"
        const val GROUP_KEY = "g:"
        const val CATEGORY_KEY = "c:"
        const val SEP = '\n'

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state holds strings, not a SubKey
        fun encode(key: SubKey): String = key.source + SEP + key.creatorId

        fun decode(text: String): SubKey = SubKey(text.substringBefore(SEP), text.substringAfter(SEP))
    }
}
