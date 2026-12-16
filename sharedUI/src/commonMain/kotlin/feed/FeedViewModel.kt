package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.offeredKinds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MatchIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/** The feed's one-time archive offer (docs/ui.md): shown until it is accepted or declined. */
internal interface ArchiveOffer {
    fun shown(): Flow<Boolean>

    suspend fun accept()

    suspend fun decline()
}

/** Starts a refresh round and reports what it found as startup notices. */
internal fun interface FeedRefresher {
    fun refresh(mode: RefreshMode)
}

/** Tells the titles reload which channels' items came on screen (docs/library.md). */
internal fun interface TitlesOnScreen {
    fun onScreen(keys: List<SubKey>)
}

/**
 * What the Feed draws (docs/ui.md). [items] is null until the first query answers, so the first frame is a skeleton; [subscriptions] likewise;
 * [selection] is the scope's picks, kept within [choices] once those load; [channel] is the strip's channel and [inspecting] the chip whose channels are open.
 */
internal data class FeedUiState(
    val items: List<FeedItem>? = null,
    val end: ListEnd = ListEnd.NONE,
    val more: Boolean = false,
    val limit: Int = 0,
    val subscriptions: List<Subscription>? = null,
    val installed: List<InstalledExtension> = emptyList(),
    val selection: FeedFilter = FeedFilter(),
    val choices: ScopeChoices? = null,
    val hideWatched: Boolean = false,
    val archiveOffer: Boolean = false,
    val running: Boolean = false,
    val imports: Int = 0,
    val channel: String? = null,
    val inspecting: ChipInspect? = null,
    /** The groups and categories, for the open chip's channels. */
    val grouped: GroupedSubscriptions? = null,
    /** Each channel's auto-categories, read only while an auto-category chip is open. */
    val categoriesOf: Map<SubKey, Set<String>> = emptyMap(),
    val density: FeedDensity = LayoutScreen.FEED.default,
    val sfw: SfwToggle = SfwToggle(),
    val matches: MatchIndex = MatchIndex.EMPTY,
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    val sources: InstalledSources = InstalledSources(),
    /** The kinds the switcher offers; empty hides it, because the feed holds fewer than two families. */
    val kinds: List<FeedKind> = emptyList(),
    /** The picked kind; one the offer no longer holds reads as [FeedKind.AUTOMATIC]. */
    val kind: FeedKind = FeedKind.AUTOMATIC,
    /** The highlights row's groups; empty hides the row, which only the Automatic and Dynamic kinds show. */
    val highlights: List<HighlightGroup> = emptyList(),
    /** The picked highlight group, which limits the list to its subscriptions; null when none is picked or the row is hidden. */
    val highlight: HighlightKind? = null,
) {
    /** Whether a pick narrows the list; a type feed hides the saved type picks, so they do not count while it shows. */
    val narrowed: Boolean get() = highlight != null || (if (kind.types.isEmpty()) selection else selection.copy(types = emptySet())) != FeedFilter()

    /** The selection within [choices], with its chips and toggles. */
    val scope: LibraryScope get() = selection.within(choices)
}

/**
 * The Feed's state over its repositories (docs/ui.md): the list as a pager the ViewModel owns, the scope bar's picks, the search query, the strip's channel
 * and the open chip's channels. The query, picks, channel, open chip and the pager's limit live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class FeedViewModel(
    private val feed: FeedRepository,
    groups: GroupRepository,
    subscriptions: SubscriptionRepository,
    mediaLinks: MediaLinkRepository,
    highlights: FeedHighlights,
    private val prefs: PrefStore,
    private val archive: ArchiveOffer,
    private val refresher: FeedRefresher,
    private val titles: TitlesOnScreen,
    status: ItemStatusUseCase,
    itemActions: ItemActions,
    private val gate: ContentGateUseCase,
    layout: LayoutDensityUseCase,
    installedSources: InstalledSourcesUseCase,
    private val clock: () -> Long,
    private val handle: SavedStateHandle,
) : ViewModel() {
    /** The search query. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(handle.get<String>(QUERY).orEmpty())
        private set

    private val selection = MutableStateFlow(readSelection())
    private val channel = MutableStateFlow(handle.get<String>(CHANNEL))
    private val inspecting = MutableStateFlow(handle.get<String>(INSPECT))
    private val offered = MutableStateFlow<ScopeChoices?>(null)

    // why: the picked group, by kind, since its subscriptions change with the highlights; it is the effective pick (picked in highlighted) that narrows the list
    private val picked = MutableStateFlow(handle.get<String>(HIGHLIGHT)?.let { n -> HighlightKind.entries.firstOrNull { it.name == n } })
    private var highlightKeys: Set<SubKey> = emptySet()

    // why: the pager lives as long as this ViewModel, so a return to the Feed shows its last page in the first frame (#433); after process death the saved limit makes the new one
    private val pager = handle.get<Int>(LIMIT)?.let { feed.pager(viewModelScope, it) } ?: feed.pager(viewModelScope)

    // why: the offer and the pick are read together, so a kind the feed no longer holds falls back to Automatic without overwriting the pref
    // why: it starts from the stored kind, read from the rows prefState keeps loaded, so a Feed saved on Videos filters its first page and does not open unfiltered for a frame
    private val feedKinds = combine(prefs.pref(FeedKindPref), feed.followedTypes()) { saved, followed ->
        val kinds = offeredKinds(followed)
        FeedKinds(kinds, saved.takeIf { it in kinds } ?: FeedKind.AUTOMATIC)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FeedKinds(emptyList(), prefs.prefState(FeedKindPref).value))

    // why: only the Automatic and Dynamic kinds show highlights, so a type feed neither reads them nor narrows by a pick; the empty start keeps the Feed
    // from waiting on them, since the shares hold back while a refresh round runs
    private val highlighted = feedKinds.map { it.kind in HIGHLIGHT_KINDS }.distinctUntilChanged()
        .flatMapLatest { on -> if (on) highlights.highlights().onStart { emit(emptyList()) } else flowOf(emptyList()) }
        .combine(picked) { groups, pick -> Highlighted(groups, pick?.takeIf { k -> groups.any { it.kind == k } }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), Highlighted())

    // why: read only while a group is picked, so the highlights are not watched for the list alone
    private val pickedKeys = picked.flatMapLatest { pick -> if (pick == null) flowOf(emptySet()) else highlighted.map { it.keys } }.distinctUntilChanged()

    init {
        pager.setFilter(narrowed(selection.value), query.trim())
        // why: a new kind or highlight pick refilters the pager while the user's own type picks stay untouched in the selection
        viewModelScope.launch {
            combine(feedKinds.map { it.kind }.distinctUntilChanged(), pickedKeys) { _, keys -> keys }.collect { keys ->
                highlightKeys = keys
                pager.setFilter(narrowed(selection.value), query.trim())
            }
        }
    }

    /** The list's paging, for the grid's tail. */
    val list: PagedList get() = pager

    /** The refresh round's progress, apart from [uiState] so a tick does not draw the whole screen again. */
    val updates: StateFlow<UpdatesState> get() = feed.updates

    private val hidden = prefs.prefState(HideWatchedPref)

    private val listPart = combine(pager.items, pager.end, pager.more, feedKinds) { items, end, more, kinds ->
        // why: saved with each page so a restored process asks for as many items as were shown
        handle[LIMIT] = pager.limit
        ListPart(items, end, more, pager.limit, kinds.kinds, kinds.kind)
    }

    private val sourcePart = combine(groups.grouped(), groups.scopeChoices().onEach(::offer), selection) { grouped, choices, picked ->
        SourcePart(grouped.subscriptions, grouped.extensions, choices, picked, grouped)
    }

    private val flagsPart = combine(hidden, archive.shown(), feed.updates.map { it.running }.distinctUntilChanged(), subscriptions.imports) { hide, offer, running, imports ->
        FlagsPart(hide, offer, running, imports)
    }

    // why: the channels' categories are read only while an auto-category chip is open
    private val categories = inspecting.flatMapLatest { key -> if (key?.startsWith(CATEGORY_KEY) == true) groups.channelCategories() else flowOf(emptyMap()) }

    private val viewPart = combine(channel, inspecting, categories, highlighted) { c, i, cats, h -> ViewPart(c, i, cats, h) }

    private val density = layout.density(LayoutScreen.FEED)

    private val shownPart = combine(density, gate.sfw(), mediaLinks.matchIndex(), status.statuses(), installedSources.sources()) { d, sfw, matches, statuses, sources ->
        ShownPart(d, sfw, matches, statuses, sources)
    }

    val uiState: StateFlow<FeedUiState> = combine(listPart, sourcePart, flagsPart, viewPart, shownPart) { l, s, f, v, shown ->
        FeedUiState(
            l.items, l.end, l.more, l.limit, s.subscriptions, s.installed, s.selection, s.choices, f.hideWatched, f.archiveOffer, f.running, f.imports, v.channel,
            inspectOf(v.inspecting, s.choices), s.grouped, v.categoriesOf, shown.density, shown.sfw, shown.matches, shown.statuses, shown.sources, l.kinds, l.kind,
            v.highlighted.groups, v.highlighted.kind,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        FeedUiState(
            selection = selection.value,
            hideWatched = hidden.value,
            density = density.value,
            statuses = status.statusesNow(),
            kind = feedKinds.value.kind,
        ),
    )

    /** What the item menu does on a feed item (docs/ui.md). */
    val menu: ItemMenuEvents = itemActions.menuEvents()

    /** Reads the Feed again while it is on screen; [pause] stops its query when it is not. */
    fun resume() = pager.resume()

    fun pause() = pager.pause()

    fun search(text: String) {
        val before = query.trim()
        query = text
        handle[QUERY] = text
        if (text.trim() == before) return
        pager.setFilter(narrowed(selection.value), text.trim())
        pick(null)
    }

    /** Takes [next] as the scope's picks, dropping what the choices no longer offer. */
    fun select(next: FeedFilter) = apply(next.within(offered.value).selection)

    /** Shows only [key]'s channel ("source/creatorId"), or every channel again for null. */
    fun pick(key: String?) {
        channel.value = key
        handle[CHANNEL] = key
    }

    /** Opens the channels of the chip [target], or closes the list for null. */
    fun inspect(target: ChipInspect?) {
        val key = when (target) {
            is ChipInspect.UserGroup -> GROUP_KEY + target.group.id
            is ChipInspect.AutoCategory -> CATEGORY_KEY + target.category
            null -> null
        }
        inspecting.value = key
        handle[INSPECT] = key
    }

    fun hideWatched(on: Boolean) {
        viewModelScope.launch { prefs.set(HideWatchedPref, on) }
    }

    /** Stores the View button's pick as the Feed's layout. */
    fun setDensity(density: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.FEED.pref, density) }
    }

    /** Stores the kind the switcher picked; the list refilters once the pref reaches the state. A highlight pick ends with the kind. */
    fun setKind(kind: FeedKind) {
        setHighlight(null)
        viewModelScope.launch { prefs.set(FeedKindPref, kind) }
    }

    /** Limits the list to the subscriptions of the highlight group [kind], or lifts the limit when it is the picked one. */
    fun pickHighlight(kind: HighlightKind) {
        setHighlight(kind.takeIf { it != picked.value })
        pick(null)
    }

    /** Lifts every pick: the scope bar's and the highlight group. */
    fun clearFilters() {
        setHighlight(null)
        select(FeedFilter())
    }

    private fun setHighlight(kind: HighlightKind?) {
        picked.value = kind
        handle[HIGHLIGHT] = kind?.name
    }

    /** Turns SFW mode on or off, from the top bar's switch or the gate's empty state. */
    fun setSfw(on: Boolean) {
        viewModelScope.launch { prefs.set(SfwModePref, on) }
    }

    /** Why the gate emptied the stored rows of [list], live; null when it did not (the empty state says which setting to change). */
    fun hiddenBy(list: StoredList): Flow<HiddenBy?> = gate.hiddenBy(list)

    /** The day it is in [zone] now. */
    fun today(zone: TimeZone): LocalDate = localDateOf(clock(), zone)

    /** The days [zone] reaches from now on, each at its midnight, so the day sections follow a Feed left open overnight. */
    fun todayChanges(zone: TimeZone): Flow<LocalDate> = flow {
        while (true) {
            val next = today(zone).plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()
            delay((next - clock()).coerceAtLeast(1))
            emit(today(zone))
        }
    }

    /** One refresh round, unless one runs. */
    fun refresh(mode: RefreshMode = RefreshMode.SMART) {
        if (feed.updates.value.running) return
        refresher.refresh(mode)
    }

    fun stopRefresh() = feed.stopRefresh()

    fun acceptArchiveOffer() {
        viewModelScope.launch { archive.accept() }
    }

    fun declineArchiveOffer() {
        viewModelScope.launch { archive.decline() }
    }

    /** The channels whose items are on screen now. */
    fun onScreen(keys: List<SubKey>) = titles.onScreen(keys)

    // why: the choices come with the query, in this ViewModel's pipeline, so picks they no longer offer drop out for good and do not come back with the choice
    private fun offer(choices: ScopeChoices) {
        offered.value = choices
        apply(selection.value.within(choices).selection)
    }

    private fun apply(next: FeedFilter) {
        if (next == selection.value) return
        selection.value = next
        write(next)
        pager.setFilter(narrowed(next), query.trim())
        pick(null)
    }

    /** [f] with its types replaced by the kind's, so a type feed narrows the list while [f] keeps the user's own picks saved. */
    private fun narrowed(f: FeedFilter): FeedFilter = feedKinds.value.kind.types.let { types -> if (types.isEmpty()) f else f.copy(types = types) }.copy(subscriptions = highlightKeys)

    private fun inspectOf(key: String?, choices: ScopeChoices?): ChipInspect? = when {
        key == null || choices == null -> null
        key.startsWith(GROUP_KEY) -> choices.groups.firstOrNull { it.id == key.removePrefix(GROUP_KEY).toLongOrNull() }?.let { ChipInspect.UserGroup(it) }
        key.startsWith(CATEGORY_KEY) -> ChipInspect.AutoCategory(key.removePrefix(CATEGORY_KEY))
        else -> null
    }

    // why: a saved state holds strings and lists of them, not the sets and enums of a FeedFilter; an ArrayList is the list type it takes on every platform
    private fun write(f: FeedFilter) {
        handle[GROUP] = f.groupId?.toString().orEmpty()
        handle[TYPES] = ArrayList(f.types.map { it.name })
        handle[SOURCES] = ArrayList(f.sources)
        handle[CATEGORIES] = ArrayList(f.categories)
        handle[FREQUENCIES] = ArrayList(f.frequencies.map { it.name })
    }

    // why: a saved name an update of the app has since dropped reads as no pick, not a crash on restore
    private fun readSelection() = FeedFilter(
        handle.get<String>(GROUP)?.toLongOrNull(),
        handle.get<List<String>>(TYPES).orEmpty().mapNotNull { n -> ContentType.entries.firstOrNull { it.name == n } }.toSet(),
        handle.get<List<String>>(SOURCES).orEmpty().toSet(),
        handle.get<List<String>>(CATEGORIES).orEmpty().toSet(),
        handle.get<List<String>>(FREQUENCIES).orEmpty().mapNotNull { n -> UploadFrequency.entries.firstOrNull { it.name == n } }.toSet(),
    )

    private class ListPart(val items: List<FeedItem>?, val end: ListEnd, val more: Boolean, val limit: Int, val kinds: List<FeedKind>, val kind: FeedKind)

    private class FeedKinds(val kinds: List<FeedKind>, val kind: FeedKind)

    private class SourcePart(val subscriptions: List<Subscription>, val installed: List<InstalledExtension>, val choices: ScopeChoices, val selection: FeedFilter, val grouped: GroupedSubscriptions)

    private class ViewPart(val channel: String?, val inspecting: String?, val categoriesOf: Map<SubKey, Set<String>>, val highlighted: Highlighted)

    /** The highlight groups and the picked one, which is null unless its group is there. */
    private class Highlighted(val groups: List<HighlightGroup> = emptyList(), val kind: HighlightKind? = null) {
        val keys: Set<SubKey> = groups.firstOrNull { it.kind == kind }?.entries?.map { it.key }.orEmpty().toSet()
    }

    private class ShownPart(val density: FeedDensity, val sfw: SfwToggle, val matches: MatchIndex, val statuses: ItemStatuses, val sources: InstalledSources)

    private class FlagsPart(val hideWatched: Boolean, val archiveOffer: Boolean, val running: Boolean, val imports: Int)

    private companion object {
        const val QUERY = "query"
        const val GROUP = "group"
        const val TYPES = "types"
        const val SOURCES = "sources"
        const val CATEGORIES = "categories"
        const val FREQUENCIES = "frequencies"
        const val CHANNEL = "channel"
        const val INSPECT = "inspect"
        const val LIMIT = "limit"
        const val HIGHLIGHT = "highlight"

        // why: the kinds that draw the highlights row; a type feed has its own family and shows none
        val HIGHLIGHT_KINDS = setOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC)
        const val GROUP_KEY = "g:"
        const val CATEGORY_KEY = "c:"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
