package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.ComicWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicShelf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicShelfContent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.comicWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.musicShelves
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.offeredFrequencies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.offeredKinds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.offeredSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.resolveAutomatic
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.shown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.TagState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MatchIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkBucket
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.feedFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.groupWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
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

/** How the All feed lays itself out (docs/ui.md), picked by the feed with no setting: [HIGHLIGHTS] adds the highlights (a row, or a pane from expanded), [UNIFIED] is the plain grid. */
internal enum class FeedLayout { UNIFIED, HIGHLIGHTS }

/**
 * What the Feed draws (docs/ui.md). [items] is null until the first query answers, so the first frame is a skeleton; [subscriptions] likewise;
 * [selection] is the scope's picks, kept within [choices] once those load; [channel] is the strip's channel and [inspecting] the chip whose channels are open.
 */
@Immutable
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
    /** What Automatic resolves to from the subscriptions; [FeedKind.DYNAMIC] while none leads. */
    val resolved: FeedKind = FeedKind.DYNAMIC,
    /** The frequency chips the effective kind offers (docs/ui.md): the buckets present among the subscriptions it shows, in bucket order. */
    val frequencies: List<UploadFrequency> = emptyList(),
    /** The sources the source filter offers under the effective kind (docs/ui.md); a saved source pick outside this list does not apply. */
    val offeredSources: List<String> = emptyList(),
    /** The highlight groups of the row (below expanded) and the pane (from it): All's highlights or Automatic's Also new groups; empty hides both. */
    val highlights: List<HighlightGroup> = emptyList(),
    /** The picked highlight group, which limits the list to its subscriptions; null when none is picked or the row is hidden. */
    val highlight: HighlightKind? = null,
    /** The shelves of the Music feed (the effective kind is Music), those that hold something; empty under every other kind. */
    val shelves: List<MusicShelfContent> = emptyList(),
    /** The shelf See all narrowed the Music feed to, or null for the shelves. */
    val shelf: MusicShelf? = null,
    /** The Comics feed's cards (docs/ui.md): the followed works with new chapters among [items], newest update first; empty outside the Comics kind. */
    val works: List<ComicWork> = emptyList(),
    /** The Comics feed's own grid or list, apart from [density]. */
    val comicsDensity: FeedDensity = LayoutScreen.FEED_COMICS.default,
    /** The filter the pager reads: [selection] with the types of the kind the list shows and the picked highlight group's subscriptions, so the empty state asks the gate about the rows the grid would show. */
    val listFilter: FeedFilter = FeedFilter(),
    /** Each subscription's content types in the feed, read only while a type chip's menu is open. */
    val typesOf: Map<SubKey, Set<ContentType>> = emptyMap(),
    /** Each subscription's upload frequency bucket, read only while a frequency chip's menu is open. */
    val frequenciesOf: Map<SubKey, UploadFrequency> = emptyMap(),
    /** The visible feed rows grouped by work in the flow's window, newest first; a one-entry bucket stays a single item. */
    val workGroups: List<WorkBucket<FeedItem>> = emptyList(),
    val art: WorkArt = WorkArt.EMPTY,
) {
    /** The kind the list shows: the pick, or what Automatic resolved to. */
    val effective: FeedKind get() = kind.shown(resolved)

    /** Whether the groups are Automatic's Also new panel (resolved to a family) rather than Dynamic's highlights. */
    val alsoNew: Boolean get() = kind == FeedKind.AUTOMATIC && resolved != FeedKind.DYNAMIC

    /** The layout picked by itself: Highlights/Also new while there are groups, else Unified; a picked type feed has no groups. */
    val layout: FeedLayout get() = if (highlights.isEmpty()) FeedLayout.UNIFIED else FeedLayout.HIGHLIGHTS

    /** Whether a pick narrows the list; picks the effective kind does not offer (a type feed's hidden types and any frequency outside its offered buckets) stay saved but do not count while it shows. */
    val narrowed: Boolean get() {
        val visible = selection.copy(
            types = if (effective.types.isEmpty()) selection.types else emptySet(),
            excludedTypes = if (effective.types.isEmpty()) selection.excludedTypes else emptySet(),
            frequencies = selection.frequencies.filter { it in frequencies }.toSet(),
            excludedFrequencies = selection.excludedFrequencies.filter { it in frequencies }.toSet(),
            sources = selection.sources.filter { it in offeredSources }.toSet(),
        )
        return highlight != null || visible != FeedFilter()
    }

    /** The advanced choices that narrow the Feed now: the filter button's count, the panel and the chips all read this list. */
    val applied: List<AppliedChoice> get() = appliedChoices(scope.selection, effective, offeredSources, frequencies, hideWatched)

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
    history: HistoryRepository,
    private val prefs: PrefStore,
    private val archive: ArchiveOffer,
    private val refresher: FeedRefresher,
    private val titles: TitlesOnScreen,
    status: ItemStatusUseCase,
    itemActions: ItemActions,
    private val gate: ContentGateUseCase,
    layout: LayoutDensityUseCase,
    installedSources: InstalledSourcesUseCase,
    artwork: WorkArtUseCase,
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
    private val shelf = MutableStateFlow(handle.get<String>(SHELF)?.let { n -> MusicShelf.entries.firstOrNull { it.name == n } })
    private val offered = MutableStateFlow<ScopeChoices?>(null)

    // why: the picked group, by kind, since its subscriptions change with the highlights; it is the effective pick (picked in highlighted) that narrows the list
    private val highlightPick = MutableStateFlow(handle.get<String>(HIGHLIGHT)?.let { n -> HighlightKind.entries.firstOrNull { it.name == n } })
    private var highlightKeys: Set<SubKey> = emptySet()

    // why: the pager lives as long as this ViewModel, so a return to the Feed shows its last page in the first frame (#433); after process death the saved limit makes the new one
    private val pager = handle.get<Int>(LIMIT)?.let { feed.pager(viewModelScope, it) } ?: feed.pager(viewModelScope)

    // why: the offer and the pick are read together, so a kind the feed no longer holds falls back to Automatic without overwriting the pref
    // why: it starts from the stored kind, read from the rows prefState keeps loaded, so a Feed saved on Videos filters its first page and does not open unfiltered for a frame
    // why: Automatic shows what the subscriptions resolve to, also while the switcher is hidden because one family is followed
    // why: a fixed start gives the kind at every app start; a pick in the switcher lasts in the handle, like Library's section, and the stored kind is what LAST_USED opens on
    private val picked = MutableStateFlow(handle.get<String>(KIND)?.let { n -> FeedKind.entries.firstOrNull { it.name == n } })
    private val feedKinds = combine(
        combine(prefs.pref(FeedKindPref), prefs.pref(FeedStartPref), picked) { stored, start, pick -> Triple(stored, start, pick) },
        combine(
            feed.followedTypes(),
            feed.subscriptionFamilies(),
            feed.consumedFamilies(clock),
            subscriptions.all(),
            feed.subscriptionTypes(),
        ) { followed, families, consumed, subs, types ->
            FeedFamilies(followed, families, consumed, subs, types)
        },
    ) { (stored, start, pick), (followed, families, consumed, subs, types) ->
        val kinds = offeredKinds(followed)
        // why: the family Automatic resolves to must be one the switcher offers; with fewer than two families the switcher hides, so the sole family still resolves
        val offeredFamilies = kinds.filter { it.types.isNotEmpty() }.toSet().ifEmpty { followed.mapNotNull { it.feedKind() }.toSet() }
        val kind = startKind(stored, start, pick).takeIf { it in kinds } ?: FeedKind.AUTOMATIC
        val resolved = resolveAutomatic(consumed, families, offeredFamilies)
        val effective = kind.shown(resolved)
        FeedKinds(kinds, kind, resolved, offeredFrequencies(effective, subs), offeredSources(effective, subs, types))
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        startKind(prefs.prefState(FeedKindPref).value, prefs.prefState(FeedStartPref).value, picked.value).let { kind ->
            FeedKinds(emptyList(), kind, FeedKind.DYNAMIC, offeredFrequencies(kind.shown(FeedKind.DYNAMIC), emptyList()), emptyList(), placeholder = true)
        },
    )

    private val resumed = MutableStateFlow(true)
    private val groupsMode = feedKinds.map { it.groupsMode }.distinctUntilChanged()

    // why: the groups are read only while Dynamic (highlights) or Automatic resolves to a family (Also new), and not while the Feed is off screen;
    // a null is "not read yet", which also keeps the Feed from waiting on them, since the shares hold back while a refresh round runs and a
    // restored pick is not dropped before they are read
    private val read: StateFlow<List<HighlightGroup>?> = groupsMode
        .flatMapLatest { mode ->
            if (mode == GroupsMode.None) {
                flowOf(null)
            } else {
                val groups: Flow<List<HighlightGroup>?> = resumed.flatMapLatest { r ->
                    if (r) {
                        when (mode) {
                            GroupsMode.Highlights -> highlights.highlights()
                            is GroupsMode.AlsoNew -> highlights.alsoNew(mode.main)
                            GroupsMode.None -> flowOf(emptyList())
                        }
                    } else {
                        emptyFlow()
                    }
                }
                groups.onStart { emit(null) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private val highlighted = combine(read, highlightPick) { groups, pick -> Highlighted(groups.orEmpty(), pick?.takeIf { k -> groups?.any { it.kind == k } == true }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), Highlighted())

    // why: the picked group's subscriptions, empty with no pick (or until its group is read), so the list narrows only to a group that shows
    private val pickedKeys = highlighted.map { it.keys }.distinctUntilChanged()

    init {
        pager.setFilter(narrowed(selection.value), query.trim())
        // why: a new kind or highlight pick refilters the pager while the user's own type picks stay untouched in the selection
        // why: a pick lasts only while its group shows (as a card or a section): it ends when the kind stops reading groups, the effective kind changes
        // or the read groups lack it
        viewModelScope.launch {
            var last: GroupsMode? = null
            combine(feedKinds, read, highlightPick) { kinds, groups, pick -> HighlightPick(kinds.groupsMode, kinds.placeholder, groups, pick) }
                .collect { (mode, placeholder, groups, pick) ->
                    // why: the initial placeholder resolves to Dynamic and must not look like a kind change that drops a restored pick
                    if (placeholder) return@collect
                    val changed = last != null && last != mode
                    last = mode
                    if (pick != null && (mode == GroupsMode.None || changed || (groups != null && groups.none { it.kind == pick }))) setHighlight(null)
                }
        }
        viewModelScope.launch {
            combine(feedKinds.map { Triple(it.effective, it.frequencies, it.offeredSources) }.distinctUntilChanged(), pickedKeys) { _, keys -> keys }.collect { keys ->
                highlightKeys = keys
                pager.setFilter(narrowed(selection.value), query.trim())
            }
        }
    }

    /** The list's paging, for the grid's tail. */
    val list: PagedList get() = pager

    /** The refresh round's progress, apart from [uiState] so a tick does not draw the whole screen again. */
    val updates: StateFlow<UpdatesState> get() = feed.updates

    /** Transient typed causes of the current actionable refresh failures, by subscription. */
    val failures: StateFlow<Map<SubKey, Throwable>> = feed.failureCauses.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyMap())

    private val hidden = prefs.prefState(HideWatchedPref)

    // why: the history is read only while the Music feed shows (picked, or Automatic resolved to it), so the other kinds pay nothing for the shelves
    private val heard = feedKinds.map { it.effective == FeedKind.MUSIC }.distinctUntilChanged().flatMapLatest { music -> if (music) history.entries() else flowOf(emptyList()) }

    // why: the shelves are picked from the page the Feed's own query reads, so the scope's picks, Hide finished, the content gate and the distraction filters apply as they do to the grid
    private val shelves = combine(pager.items, heard, feedKinds, subscriptions.all()) { items, played, kinds, subs ->
        if (kinds.effective == FeedKind.MUSIC && items != null) musicShelves(items, played, clock(), subs) else emptyList()
    }

    private val listPart = combine(pager.items, pager.end, pager.more, feedKinds, shelves) { items, end, more, kinds, shelves ->
        // why: saved with each page so a restored process asks for as many items as were shown
        handle[LIMIT] = pager.limit
        ListPart(items, end, more, pager.limit, kinds.kinds, kinds.kind, kinds.resolved, kinds.frequencies, kinds.offeredSources, shelves)
    }

    // why: the chips follow the kind the list shows, so a type feed offers only its own groups and categories; a stale pick drops through within
    private val choices = feedKinds.map { it.effective }.distinctUntilChanged()
        .flatMapLatest { kind -> groups.scopeChoices(kind).onEach(::offer) }

    private val sourcePart = combine(groups.grouped(), choices, selection) { grouped, choices, picked ->
        SourcePart(grouped.subscriptions, grouped.extensions, choices, picked, grouped)
    }

    private val flagsPart = combine(hidden, archive.shown(), feed.updates.map { it.running }.distinctUntilChanged(), subscriptions.imports, highlighted) { hide, offer, running, imports, highlights ->
        FlagsPart(hide, offer, running, imports, highlights)
    }

    // why: the channels' categories are read only while an auto-category chip is open
    private val categories = inspecting.flatMapLatest { key -> if (key?.startsWith(CATEGORY_KEY) == true) groups.channelCategories() else flowOf(emptyMap()) }

    // why: a type or frequency chip's channel list is read only while its menu is open
    private val itemTypes: Flow<Map<SubKey, Set<ContentType>>> = inspecting.flatMapLatest { key -> if (key?.startsWith(TYPE_KEY) == true) feed.subscriptionItemTypes() else flowOf(emptyMap()) }

    private val frequenciesOf: Flow<Map<SubKey, UploadFrequency>> = inspecting.flatMapLatest { key -> if (key?.startsWith(FREQUENCY_KEY) == true) feed.subscriptionFrequencies() else flowOf(emptyMap()) }

    private val density = layout.density(LayoutScreen.FEED)

    private val comicsDensity = layout.density(LayoutScreen.FEED_COMICS)

    private val zone = TimeZone.currentSystemDefault()

    private val inspectPart = combine(inspecting, categories, itemTypes, frequenciesOf) { i, cats, types, freqs -> InspectPart(i, cats, types, freqs) }

    private val viewPart = combine(channel, inspectPart, shelf, comicsDensity) { c, i, s, comics -> ViewPart(c, i.inspecting, i.categories, i.types, i.frequencies, s, comics) }

    private val shownPart = combine(
        combine(density, artwork.observe()) { d, art -> d to art },
        gate.sfw(),
        mediaLinks.matchIndex(),
        status.statuses(),
        installedSources.sources(),
    ) { da, sfw, matches, statuses, sources ->
        ShownPart(da.first, sfw, matches, statuses, sources, da.second)
    }

    val uiState: StateFlow<FeedUiState> = combine(listPart, sourcePart, flagsPart, viewPart, shownPart) { l, s, f, v, shown ->
        val visible = l.items.orEmpty().let { list -> v.channel?.let { key -> list.filter { "${it.source}/${it.creatorId}" == key } } ?: list }
        FeedUiState(
            l.items, l.end, l.more, l.limit, s.subscriptions, s.installed, s.selection, s.choices, f.hideWatched, f.archiveOffer, f.running, f.imports, v.channel,
            inspectOf(v.inspecting, s.choices), s.grouped, v.categoriesOf, shown.density, shown.sfw, shown.matches, shown.statuses, shown.sources, l.kinds, l.kind, l.resolved, l.frequencies, l.offeredSources,
            f.highlighted.groups, f.highlighted.kind, l.shelves, v.shelf, worksOf(l, s, shown.statuses), v.comicsDensity,
            // why: built from this snapshot's own values, not the pager's fields, so the filter cannot lag the state it sits in
            narrowed(s.selection, l.kind.shown(l.resolved), l.frequencies, l.offeredSources, f.highlighted.keys),
            v.typesOf,
            v.frequenciesOf,
            groupWorks(visible, feedFlow(s.subscriptions.orEmpty()), zone, { it.workKey() }, { it.publishedAtMillis }, { it.fetchedAtMillis }),
            shown.art,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        FeedUiState(
            selection = selection.value,
            hideWatched = hidden.value,
            density = density.value,
            comicsDensity = comicsDensity.value,
            statuses = status.statusesNow(),
            kind = feedKinds.value.kind,
            resolved = feedKinds.value.resolved,
            frequencies = feedKinds.value.frequencies,
            listFilter = narrowed(selection.value, feedKinds.value.effective, feedKinds.value.frequencies, feedKinds.value.offeredSources, highlightKeys),
        ),
    )

    /** What the item menu does on a feed item (docs/ui.md). */
    val menu: ItemMenuEvents = itemActions.menuEvents()

    /** Reads the Feed again while it is on screen; [pause] stops its query when it is not. */
    fun resume() {
        resumed.value = true
        pager.resume()
    }

    fun pause() {
        resumed.value = false
        pager.pause()
    }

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
            is ChipInspect.Type -> TYPE_KEY + target.type.name
            is ChipInspect.Frequency -> FREQUENCY_KEY + target.frequency.name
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

    /** Stores the View button's pick as the Comics feed's layout. */
    fun setComicsDensity(density: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.FEED_COMICS.pref, density) }
    }

    /** Takes the kind the switcher picked: it lasts until the app closes, and is stored as the last used kind; the list refilters once it reaches the state. A highlight pick ends with the kind. */
    fun setKind(kind: FeedKind) {
        setHighlight(null)
        openShelf(null)
        picked.value = kind
        handle[KIND] = kind.name
        viewModelScope.launch { prefs.set(FeedKindPref, kind) }
    }

    /** Limits the list to the subscriptions of the highlight group [kind], or lifts the limit when it is the picked one. */
    fun pickHighlight(kind: HighlightKind) {
        setHighlight(kind.takeIf { it != highlightPick.value })
        pick(null)
    }

    /** Lifts every pick: the scope bar's and the highlight group. */
    fun clearFilters() {
        setHighlight(null)
        select(FeedFilter())
    }

    /** Removes one applied choice: a source from the selection, a type or frequency tag to off, or Hide finished (turning its synced preference off). */
    fun removeApplied(choice: AppliedChoice) {
        when (choice) {
            AppliedChoice.HideWatched -> hideWatched(false)
            else -> updateApplied(withoutApplied(selection.value, choice))
        }
    }

    /** Removes every applied choice in one selection update, keeping dormant picks, tags, search, channel, highlight and kind. */
    fun clearApplied() {
        val applied = uiState.value.applied
        var next = selection.value
        for (choice in applied) next = withoutApplied(next, choice)
        updateApplied(next)
        if (AppliedChoice.HideWatched in applied) hideWatched(false)
    }

    private fun withoutApplied(base: FeedFilter, choice: AppliedChoice): FeedFilter = when (choice) {
        is AppliedChoice.Source -> base.copy(sources = base.sources - choice.source)
        is AppliedChoice.Type -> base.within(offered.value).withTag(ScopeTag.Type(choice.type), TagState.OFF)
        is AppliedChoice.Frequency -> base.within(offered.value).withTag(ScopeTag.Frequency(choice.frequency), TagState.OFF)
        AppliedChoice.HideWatched -> base
    }

    // why: removing a filter keeps the strip's channel pick, unlike select(), which starts a new scope pick
    private fun updateApplied(next: FeedFilter) {
        if (next == selection.value) return
        selection.value = next
        write(next)
        pager.setFilter(narrowed(next), query.trim())
    }

    private fun setHighlight(kind: HighlightKind?) {
        highlightPick.value = kind
        handle[HIGHLIGHT] = kind?.name
    }

    /** Narrows the Music feed to the grid of [target] (See all), or back to the shelves for null. */
    fun openShelf(target: MusicShelf?) {
        shelf.value = target
        handle[SHELF] = target?.name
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

    /** Retries the one subscription whose failure recovery was clicked, clearing its stale failure while it runs. */
    fun refreshSubscription(source: String, creatorId: String) {
        viewModelScope.launch { feed.refreshSubscription(source, creatorId) }
    }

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

    private fun narrowed(f: FeedFilter): FeedFilter = narrowed(f, feedKinds.value.effective, feedKinds.value.frequencies, feedKinds.value.offeredSources, highlightKeys)

    /** [f] with its types replaced by the [kind]'s (or the saved picks while a highlight group is picked, so another family's group shows its items), frequencies and sources kept only from the ones it offers, so an unoffered pick narrows nothing while [f] keeps the user's own picks saved, and limited to the picked highlight group's [keys]. */
    private fun narrowed(f: FeedFilter, kind: FeedKind, offered: List<UploadFrequency>, offeredSources: List<String>, keys: Set<SubKey>): FeedFilter = f.copy(
        types = if (keys.isNotEmpty()) f.types else kind.types.ifEmpty { f.types },
        excludedTypes = if (keys.isNotEmpty() || kind.types.isEmpty()) f.excludedTypes else emptySet(),
        sources = f.sources.filter { it in offeredSources }.toSet(),
        frequencies = f.frequencies.filter { it in offered }.toSet(),
        excludedFrequencies = f.excludedFrequencies.filter { it in offered }.toSet(),
        subscriptions = keys,
    )

    // why: read off the pager's rows, so the cards follow the gate, the hidden words and every pick of the Feed; a chapter counts as unread by the Hide finished predicate
    private fun worksOf(l: ListPart, s: SourcePart, statuses: ItemStatuses): List<ComicWork> {
        if (l.kind.shown(l.resolved) != FeedKind.COMICS) return emptyList()
        val items = l.items.orEmpty()
        // why: a status tick (playback progress) re-emits the statuses far more often than a chapter turns read, so the works are regrouped only when the rows, the subscriptions or a read flag change
        val watched = items.filterTo(HashSet()) { statuses.of(it.toPlayItem()).status.watched }
        worksMemo?.takeIf { it.items == items && it.subscriptions == s.subscriptions && it.watched == watched }?.let { return it.works }
        val works = comicWorks(items, s.subscriptions) { it in watched }
        worksMemo = WorksMemo(items, s.subscriptions, watched, works)
        return works
    }

    private var worksMemo: WorksMemo? = null

    private class WorksMemo(val items: List<FeedItem>, val subscriptions: List<Subscription>, val watched: Set<FeedItem>, val works: List<ComicWork>)

    private fun inspectOf(key: String?, choices: ScopeChoices?): ChipInspect? = when {
        key == null || choices == null -> null
        key.startsWith(GROUP_KEY) -> choices.groups.firstOrNull { it.id == key.removePrefix(GROUP_KEY).toLongOrNull() }?.let { ChipInspect.UserGroup(it) }
        key.startsWith(CATEGORY_KEY) -> ChipInspect.AutoCategory(key.removePrefix(CATEGORY_KEY))
        key.startsWith(TYPE_KEY) -> ContentType.entries.firstOrNull { it.name == key.removePrefix(TYPE_KEY) }?.let { ChipInspect.Type(it) }
        key.startsWith(FREQUENCY_KEY) -> UploadFrequency.entries.firstOrNull { it.name == key.removePrefix(FREQUENCY_KEY) }?.let { ChipInspect.Frequency(it) }
        else -> null
    }

    // why: a saved state holds strings and lists of them, not the sets and enums of a FeedFilter; an ArrayList is the list type it takes on every platform
    private fun write(f: FeedFilter) {
        handle[GROUP] = f.groupId?.toString().orEmpty()
        handle[TYPES] = ArrayList(f.types.map { it.name })
        handle[SOURCES] = ArrayList(f.sources)
        handle[CATEGORIES] = ArrayList(f.categories)
        handle[FREQUENCIES] = ArrayList(f.frequencies.map { it.name })
        handle[EXCLUDED_GROUPS] = ArrayList(f.excludedGroups.map { it.toString() })
        handle[EXCLUDED_TYPES] = ArrayList(f.excludedTypes.map { it.name })
        handle[EXCLUDED_CATEGORIES] = ArrayList(f.excludedCategories)
        handle[EXCLUDED_FREQUENCIES] = ArrayList(f.excludedFrequencies.map { it.name })
    }

    // why: a saved name an update of the app has since dropped reads as no pick, not a crash on restore
    private fun readSelection() = FeedFilter(
        groupId = handle.get<String>(GROUP)?.toLongOrNull(),
        types = handle.get<List<String>>(TYPES).orEmpty().mapNotNull { n -> ContentType.entries.firstOrNull { it.name == n } }.toSet(),
        sources = handle.get<List<String>>(SOURCES).orEmpty().toSet(),
        categories = handle.get<List<String>>(CATEGORIES).orEmpty().toSet(),
        frequencies = handle.get<List<String>>(FREQUENCIES).orEmpty().mapNotNull { n -> UploadFrequency.entries.firstOrNull { it.name == n } }.toSet(),
        excludedGroups = handle.get<List<String>>(EXCLUDED_GROUPS).orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
        excludedTypes = handle.get<List<String>>(EXCLUDED_TYPES).orEmpty().mapNotNull { n -> ContentType.entries.firstOrNull { it.name == n } }.toSet(),
        excludedCategories = handle.get<List<String>>(EXCLUDED_CATEGORIES).orEmpty().toSet(),
        excludedFrequencies = handle.get<List<String>>(EXCLUDED_FREQUENCIES).orEmpty().mapNotNull { n -> UploadFrequency.entries.firstOrNull { it.name == n } }.toSet(),
    )

    private fun startKind(stored: FeedKind, start: FeedStart, pick: FeedKind?): FeedKind = pick ?: start.kind ?: stored

    private sealed interface GroupsMode {
        data object None : GroupsMode

        data object Highlights : GroupsMode

        data class AlsoNew(val main: FeedKind) : GroupsMode
    }

    private data class HighlightPick(val mode: GroupsMode, val placeholder: Boolean, val groups: List<HighlightGroup>?, val pick: HighlightKind?)

    private data class FeedFamilies(val followed: Set<ContentType>, val families: Map<FeedKind?, Int>, val consumed: Map<FeedKind?, Int>, val subs: List<Subscription>, val types: Map<SubKey, ContentType?>)

    private class ListPart(val items: List<FeedItem>?, val end: ListEnd, val more: Boolean, val limit: Int, val kinds: List<FeedKind>, val kind: FeedKind, val resolved: FeedKind, val frequencies: List<UploadFrequency>, val offeredSources: List<String>, val shelves: List<MusicShelfContent>)

    private class FeedKinds(val kinds: List<FeedKind>, val kind: FeedKind, val resolved: FeedKind, val frequencies: List<UploadFrequency>, val offeredSources: List<String>, val placeholder: Boolean = false) {
        val effective: FeedKind get() = kind.shown(resolved)

        val groupsMode: GroupsMode get() = when {
            effective == FeedKind.DYNAMIC -> GroupsMode.Highlights
            kind == FeedKind.AUTOMATIC && resolved != FeedKind.DYNAMIC -> GroupsMode.AlsoNew(resolved)
            else -> GroupsMode.None
        }
    }

    private class SourcePart(val subscriptions: List<Subscription>, val installed: List<InstalledExtension>, val choices: ScopeChoices, val selection: FeedFilter, val grouped: GroupedSubscriptions)

    private class InspectPart(val inspecting: String?, val categories: Map<SubKey, Set<String>>, val types: Map<SubKey, Set<ContentType>>, val frequencies: Map<SubKey, UploadFrequency>)

    private class ViewPart(val channel: String?, val inspecting: String?, val categoriesOf: Map<SubKey, Set<String>>, val typesOf: Map<SubKey, Set<ContentType>>, val frequenciesOf: Map<SubKey, UploadFrequency>, val shelf: MusicShelf?, val comicsDensity: FeedDensity)

    /** The highlight groups and the picked one, which is null unless its group is there. */
    private class Highlighted(val groups: List<HighlightGroup> = emptyList(), val kind: HighlightKind? = null) {
        val keys: Set<SubKey> = groups.firstOrNull { it.kind == kind }?.entries?.map { it.key }.orEmpty().toSet()
    }

    private class ShownPart(val density: FeedDensity, val sfw: SfwToggle, val matches: MatchIndex, val statuses: ItemStatuses, val sources: InstalledSources, val art: WorkArt)

    private class FlagsPart(val hideWatched: Boolean, val archiveOffer: Boolean, val running: Boolean, val imports: Int, val highlighted: Highlighted)

    private companion object {
        const val QUERY = "query"
        const val GROUP = "group"
        const val TYPES = "types"
        const val SOURCES = "sources"
        const val CATEGORIES = "categories"
        const val FREQUENCIES = "frequencies"
        const val EXCLUDED_GROUPS = "excludedGroups"
        const val EXCLUDED_TYPES = "excludedTypes"
        const val EXCLUDED_CATEGORIES = "excludedCategories"
        const val EXCLUDED_FREQUENCIES = "excludedFrequencies"
        const val CHANNEL = "channel"
        const val INSPECT = "inspect"
        const val SHELF = "shelf"
        const val LIMIT = "limit"
        const val KIND = "kind"
        const val HIGHLIGHT = "highlight"

        const val GROUP_KEY = "g:"
        const val CATEGORY_KEY = "c:"
        const val TYPE_KEY = "t:"
        const val FREQUENCY_KEY = "f:"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
