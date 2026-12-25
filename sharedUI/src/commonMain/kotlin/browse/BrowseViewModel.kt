package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseShelfLabelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseSourcePinsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.movePin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.togglePin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeysUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What Browse's pages read besides the searches (docs/ui.md): the type picked on the home, the pinned shelves with their labels, the pinned sources and whether explore feeds are hidden.
 * Each is the stored value on the first frame, so a page is laid out once. The rest is what the cards and bars show: the installed [sources] (nothing until loaded),
 * the search [keys], the [subs] and the user's [groups] (null until loaded) for Subscribe, the items' [statuses], the Browse and search [density], whether search
 * hides subscribed channels, and the bar's [sfw] switch.
 */
@Immutable
internal data class BrowseUiState(
    val type: ContentType? = null,
    val pins: List<ShelfPin>? = null,
    val labels: List<ShelfLabel> = emptyList(),
    val sourcePins: List<String> = emptyList(),
    val hideFeeds: Boolean = false,
    val sources: InstalledSources = InstalledSources(),
    val keys: SearchKeys = SearchKeys(),
    val subs: List<Subscription> = emptyList(),
    val groups: GroupedSubscriptions? = null,
    val statuses: ItemStatuses = ItemStatuses(),
    val density: FeedDensity = LayoutScreen.BROWSE.default,
    val searchDensity: FeedDensity = LayoutScreen.SEARCH.default,
    val hideSubscribed: Boolean = false,
    val sfw: SfwToggle = SfwToggle(),
)

/**
 * Browse's state (docs/ui.md), owned by App so it outlives the Browse destination: back from a channel, playlist or video shows the same query, results and scroll.
 * The search field's query and the scope it searches live in [field], over the handle, so they survive process death; the searches, the catalog and the
 * suggestions run on [viewModelScope].
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class BrowseViewModel(
    private val browse: BrowseRepository,
    private val prefs: PrefStore,
    handle: SavedStateHandle,
    sources: InstalledSourcesUseCase,
    searchKeys: SearchKeysUseCase,
    layout: LayoutDensityUseCase,
    gate: ContentGateUseCase,
    private val itemStatus: ItemStatusUseCase,
    private val subscriptions: SubscriptionRepository,
    groups: GroupRepository,
    actions: ItemActions,
    private val channels: ChannelRepository,
    inbox: InboxRepository,
    linkTrust: LinkTrustUseCase,
) : ViewModel() {
    /** What the item menu of a card does. */
    val menu = actions.menuEvents()

    /** What a page's frame does besides searching: the menu, Subscribe and the search results' switches and filters. */
    val frame = BrowseFrameEvents(menu, ::subscribe, { setDensity(LayoutScreen.SEARCH, it) }, ::setHideSubscribed, ::turnSfwOff, FacetFilters(handle))

    /** The search field every Browse page shares: its query, scope, results and suggestions. */
    val field = SearchField(browse, handle, viewModelScope)

    /** The search of a "See all N" page: one source's full results, apart from the grouped results. */
    val resultsSearch = browse.searchSession(viewModelScope)

    /** What narrows the results of that page, kept over process death as the page itself is. */
    val resultsFilters = FacetFilters(handle, "results")

    /** The "See all" page [resultsSearch] holds the results of. */
    private var resultsFor: BrowseResultsRoute? = null
    val catalog = browse.catalog(viewModelScope)

    /** The scroll of the list of sources beside the pages, which leaves the screen while a page that is not Browse's shows. */
    val sourcesList = LazyListState()

    private val type = prefs.prefState(BrowseTypePref)
    private val pins = prefs.prefState(BrowseShelvesPref)
    private val labels = prefs.prefState(BrowseShelfLabelsPref)
    private val sourcePins = prefs.prefState(BrowseSourcePinsPref)
    private val hideFeeds = prefs.prefState(HideExploreFeedsPref)

    private val density = layout.density(LayoutScreen.BROWSE)
    private val searchDensity = layout.density(LayoutScreen.SEARCH)
    private val hideSubscribed = prefs.prefState(HideSubscribedInSearchPref)
    private val maxRating = prefs.prefState(MaxContentRatingPref)
    private val sfwMode = prefs.prefState(SfwModePref)

    private val stored = combine(type, pins, labels, sourcePins, hideFeeds) { t, p, l, s, h -> BrowseUiState(t, p, l, s, h) }
    private val around = combine(
        sources.sources().onStart { emit(InstalledSources()) },
        searchKeys.keys().onStart { emit(SearchKeys()) },
        subscriptions.all().onStart { emit(emptyList()) },
        groups.grouped().map<GroupedSubscriptions, GroupedSubscriptions?> { it }.onStart { emit(null) },
        itemStatus.statuses(),
        ::Around,
    )
    private val chrome = combine(density, searchDensity, hideSubscribed, gate.sfw()) { d, s, h, sfw -> Chrome(d, s, h, sfw) }

    val uiState: StateFlow<BrowseUiState> = combine(stored, around, chrome) { base, a, c ->
        base.copy(
            sources = a.sources, keys = a.keys, subs = a.subs, groups = a.groups, statuses = a.statuses,
            density = c.density, searchDensity = c.searchDensity, hideSubscribed = c.hideSubscribed, sfw = c.sfw,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        BrowseUiState(
            type.value, pins.value, labels.value, sourcePins.value, hideFeeds.value,
            statuses = itemStatus.statusesNow(),
            density = density.value, searchDensity = searchDensity.value, hideSubscribed = hideSubscribed.value,
            sfw = SfwToggle(sfwModeOffered(maxRating.value), sfwMode.value),
        ),
    )

    /** The channels chosen in the app's own sources, and whether Browse shows those of one together. */
    val joint: StateFlow<JointUi> = combine(
        prefs.pref(BrowseChannelsPref),
        channels.mediaCreators(),
        // why: they can be on screen without being picked, where there is nothing else to browse
        channels.mediaCreators().map { it.isNotEmpty() }.distinctUntilChanged().flatMapLatest { chosen -> if (!chosen) flowOf(null) else inbox.pendingByFollow().map<_, Map<SubKey, FollowNews>?> { it }.onStart { emit(null) } },
        ::JointUi,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), JointUi(prefs.prefState(BrowseChannelsPref).value))

    private var jointShelves: JointShelves? = null

    /** What is new in the channels chosen in [source]; the same shelves until another source is picked. */
    fun shelvesOf(source: String): JointShelves = jointShelves?.takeIf { it.source == source } ?: JointShelves(viewModelScope, source, channels).also { jointShelves = it }

    /** What a tappable link does. */
    val links = linkTrust.events()

    private class Around(val sources: InstalledSources, val keys: SearchKeys, val subs: List<Subscription>, val groups: GroupedSubscriptions?, val statuses: ItemStatuses)

    private class Chrome(val density: FeedDensity, val searchDensity: FeedDensity, val hideSubscribed: Boolean, val sfw: SfwToggle)

    /** Picks the type the home shows. */
    fun selectType(picked: ContentType) {
        field.widened = false
        viewModelScope.launch {
            prefs.set(BrowseTypePref, picked)
            prefs.set(BrowseChannelsPref, null)
        }
    }

    /** Shows the channels chosen in [source] together, in place of a type. */
    fun selectChannels(source: String) {
        field.widened = false
        viewModelScope.launch { prefs.set(BrowseChannelsPref, source) }
    }

    /** Sets the density of Browse's home and shelves ([LayoutScreen.BROWSE]) or of its search results ([LayoutScreen.SEARCH]). */
    fun setDensity(screen: LayoutScreen, picked: FeedDensity) {
        viewModelScope.launch { prefs.set(screen.pref, picked) }
    }

    /** Hides, or shows again, the channels already subscribed to in search results. */
    fun setHideSubscribed(hide: Boolean) {
        viewModelScope.launch { prefs.set(HideSubscribedInSearchPref, hide) }
    }

    /** Turns SFW mode [on] or off from the bar's switch. */
    fun setSfw(on: Boolean) {
        viewModelScope.launch { prefs.set(SfwModePref, on) }
    }

    /** The empty state's way out when SFW mode hid everything. */
    fun turnSfwOff() = setSfw(false)

    /** Shows the "See all" results page for [route]: the same page again keeps its results, another source or query starts over. */
    fun showResults(route: BrowseResultsRoute) {
        if (resultsFor != route) {
            resultsFor = route
            resultsFilters.over("${route.source}/${route.query}")
            resultsSearch.clear()
            resultsSearch.setScope(listOf(route.source))
            resultsSearch.submit(route.query)
        } else {
            resultsSearch.setScope(listOf(route.source))
        }
    }

    /** Pins or unpins [pin] on the catalog, on the session scope so a pin made as a page closes still lands. */
    fun togglePin(pin: ShelfPin) {
        viewModelScope.launch { catalog.togglePin(pin) }
    }

    /** Moves [pin] by [by] places on the catalog, on the session scope so a move made as a page closes still lands. */
    fun movePin(pin: ShelfPin, by: Int) {
        viewModelScope.launch { catalog.movePin(pin, by) }
    }

    /** Pins the source [key] at the end of the pinned ones, or unpins it. */
    fun toggleSourcePin(key: String) = editSourcePins { it.togglePin(key) }

    /** Moves the pinned source [key] by [by] places among all the stored pins (negative: earlier). */
    fun moveSourcePin(key: String, by: Int) = editSourcePins { it.movePin(key, by) }

    // why: each edit reads what the one before it stored, so two quick moves are two places
    private val sourcePinEdits = Mutex()

    private fun editSourcePins(change: (List<String>) -> List<String>) {
        viewModelScope.launch { sourcePinEdits.withLock { prefs.set(BrowseSourcePinsPref, change(prefs.prefValue(BrowseSourcePinsPref))) } }
    }

    /** Subscribes to [creator] of [source], into the [ticked] groups and the [pending] new ones. */
    suspend fun subscribe(source: String, creator: CreatorRef, ticked: Set<Long>, pending: List<String>) {
        subscriptions.subscribe(source, creator, ticked, pending)
    }

    private companion object {
        // why: the type and the pins keep running through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
