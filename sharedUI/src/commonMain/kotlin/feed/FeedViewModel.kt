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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TYPING_PAUSE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.AlsoNewPref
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.comicWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.families
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.musicShelves
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.offeredFrequencies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.offeredKinds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.offeredSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.recentAtMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.recentCutoff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.resolveAutomatic
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.shown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.TagState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.inInbox
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MatchIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.GROUP_FACET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.StoredViews
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetSelectionOf
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.savedViewsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toLines
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toViewFacets
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.without
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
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

/** The Feed's primary navigation (docs/ui.md, issue #1463). */
internal enum class FeedMode { RECENT, INBOX, UPCOMING }

/**
 * The part of the Inbox a highlight opened (docs/ui.md): the pending entries of [follows], the subscriptions of the [kind] group, or of the
 * one [work] whose tile was picked: the ones of a series for Series, the others for every other kind, as the group counts them. The follows are
 * the ones the highlight had, so the scope holds while its entries are acknowledged.
 */
internal data class HighlightScope(val kind: HighlightKind, val follows: Set<SubKey>, val work: SubKey? = null) {
    fun filter(): InboxFilter = InboxFilter(follows = follows, series = kind == HighlightKind.SERIES, excludedSeries = kind != HighlightKind.SERIES)
}

/** One entry of the quick media chip row: All (null) or one media family the feed or the Inbox holds. */
internal data class MediaChoice(val family: FeedKind?)

/** What the quick media chip row shows for the committed media facet. */
internal sealed interface MediaChipState {
    data object All : MediaChipState
    data class Single(val family: FeedKind) : MediaChipState
    data object Custom : MediaChipState
}

internal fun mediaChip(selection: FeedFilter): MediaChipState {
    if (!selection.narrowsMedia) return MediaChipState.All
    val family = FeedKind.entries.firstOrNull { it.isFamily && selection == selection.withMedia(it) }
    return if (family == null) MediaChipState.Custom else MediaChipState.Single(family)
}

/** The chip while a highlight's [scope] stands in for the picks: its family when it holds all the [follows] of it, else Custom; never All, since a scope narrows the Inbox. */
private fun mediaChip(scope: HighlightScope, follows: Map<FeedKind, Set<SubKey>>): MediaChipState = if (follows[scope.kind.family] == scope.follows) MediaChipState.Single(scope.kind.family) else MediaChipState.Custom

/**
 * The family whose own layout the list takes, [FeedKind.DYNAMIC] for the mixed grid: the type feed picked in Settings, the one picked media chip,
 * or the only family of [families]. What Automatic resolved to never counts, so a layout of one family is never drawn over a list of several.
 */
private fun presentedKind(kind: FeedKind, selection: FeedFilter, families: Set<FeedKind>): FeedKind {
    if (kind.isFamily) return kind
    return when (val chip = mediaChip(selection)) {
        MediaChipState.All -> families.singleOrNull() ?: FeedKind.DYNAMIC
        is MediaChipState.Single -> chip.family
        MediaChipState.Custom -> FeedKind.DYNAMIC
    }
}

/**
 * What the Feed draws (docs/ui.md). [items] is null until the first query answers, so the first frame is a skeleton; [subscriptions] likewise;
 * [selection] is the scope's picks, kept within [choices] once those load; [channel] is the one a saved view narrows to and [inspecting] the chip whose channels are open.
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
    /** The primary navigation: Recent or Inbox. */
    val mode: FeedMode = FeedMode.RECENT,
    /** The quick media chips: All and the families the feed or the Inbox holds. */
    val mediaChoices: List<MediaChoice> = listOf(MediaChoice(null)),
    /** What the quick media chips show for the committed media facet. */
    val mediaChip: MediaChipState = MediaChipState.All,
    /** The staged advanced filter selection; null while the editor is closed. */
    val draft: FacetSelection? = null,
    val choices: ScopeChoices? = null,
    val hideWatched: Boolean = false,
    /** What Settings says of Hide finished, which [hideWatched] differs from while this view has a choice of its own. */
    val hideWatchedInSettings: Boolean = false,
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
    val matches: MatchIndex = MatchIndex.EMPTY,
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    val sources: InstalledSources = InstalledSources(),
    /** The kinds the feed's families offer; empty while it holds fewer than two families. */
    val kinds: List<FeedKind> = emptyList(),
    /** The picked kind; one the offer no longer holds reads as [FeedKind.AUTOMATIC]. */
    val kind: FeedKind = FeedKind.AUTOMATIC,
    /** What Automatic resolves to from the subscriptions; [FeedKind.DYNAMIC] while none leads. */
    val resolved: FeedKind = FeedKind.DYNAMIC,
    /** The family whose own layout Recent takes (Comics cards, Music shelves, a skeleton's shape), or [FeedKind.DYNAMIC] for the mixed grid; it never narrows the list. */
    val presented: FeedKind = FeedKind.DYNAMIC,
    /** The time Recent's window ends at, which dates an entry with no date of its own by its discovery. */
    val recentNow: Long = 0L,
    /** The frequency chips the effective kind offers (docs/ui.md): the buckets present among the subscriptions it shows, in bucket order. */
    val frequencies: List<UploadFrequency> = emptyList(),
    /** The sources the source filter offers under the effective kind (docs/ui.md); a pick outside this list still narrows, and its chip lifts it. */
    val offeredSources: List<String> = emptyList(),
    /** Whether Also new may show; the pane's close button and the overflow menu write it. */
    val alsoNew: Boolean = AlsoNewPref.default,
    /** The groups of Also new, the row (below expanded) and the pane (from it): the drowned subscriptions under All, or what Automatic's family leaves out; empty hides both. */
    val highlights: List<HighlightGroup> = emptyList(),
    /** What the picked highlight narrows the Inbox to, in place of the other picks; null when none is. */
    val highlight: HighlightScope? = null,
    /** How many of the groups the Inbox lists under these picks hold an entry older than [window], which neither Recent nor the highlights show. */
    val olderInbox: Int = 0,
    /** Recent's window. */
    val window: RecentWindow = RecentWindowPref.default,
    /** The shelves of the Music layout ([presented] is Music), those that hold something; empty under every other. */
    val shelves: List<MusicShelfContent> = emptyList(),
    /** The shelf See all narrowed the Music feed to, or null for the shelves. */
    val shelf: MusicShelf? = null,
    /** The Comics layout's cards (docs/ui.md): the works the chapters among [items] belong to, newest update first; empty when [presented] is another. */
    val works: List<ComicWork> = emptyList(),
    /** The Comics feed's own grid or list, apart from [density]. */
    val comicsDensity: FeedDensity = LayoutScreen.FEED_COMICS.default,
    /** The filter the pager reads: [selection] with the types of the kind the list shows, [channel] and this view's Hide finished, so the empty state asks the gate about the rows the grid would show. */
    val listFilter: FeedFilter = FeedFilter(),
    /** Each subscription's content types in the feed, series apart, read only while a type chip's menu is open. */
    val typesOf: Map<SubKey, Set<HeldType>> = emptyMap(),
    /** Each subscription's upload frequency bucket, read only while a frequency chip's menu is open. */
    val frequenciesOf: Map<SubKey, UploadFrequency> = emptyMap(),
    /** The visible feed rows grouped by work in the flow's window, newest first; a one-entry bucket stays a single item. */
    val workGroups: List<WorkBucket<FeedItem>> = emptyList(),
    val art: WorkArt = WorkArt.EMPTY,
) {
    /** Whether the follows come from more than one source: with one alone, its icon would say the same on every card. Read off the follows, not the page, so it holds while paging. */
    val manySources: Boolean = subscriptions.orEmpty().let { follows -> follows.any { it.source != follows.first().source } }

    /** The kind the list shows: the pick, or what Automatic resolved to. */
    val effective: FeedKind get() = kind.shown(resolved)

    /** The layout picked by itself: Highlights while there are groups, else Unified; a picked type feed has no groups. */
    val layout: FeedLayout get() = if (highlights.isEmpty()) FeedLayout.UNIFIED else FeedLayout.HIGHLIGHTS

    /** Whether a pick narrows the list; an explicit type feed reads its own media, so the media picks stay saved but do not count while it shows. */
    val narrowed: Boolean get() = channel != null || (if (kind.isFamily) selection.withMedia(FeedKind.DYNAMIC) else selection) != FeedFilter()

    /** The active filter choices that narrow [mode]'s list now: the filter button's count, the panel and the chips all read this list. */
    val applied: List<AppliedChoice>
        get() {
            if (mode == FeedMode.INBOX && highlight != null) return listOf(AppliedChoice.Highlight(highlight.kind, highlight.work))
            return appliedChoices(
                scope.selection,
                if (kind == FeedKind.AUTOMATIC) FeedKind.DYNAMIC else effective,
                offeredSources,
                hideWatched,
                channel,
            ).filter { mode == FeedMode.RECENT || it.inInbox }
        }

    /** The selection within [choices], with its chips and toggles. */
    val scope: LibraryScope get() = selection.within(choices)
}

/**
 * The Feed's state over its repositories (docs/ui.md): the list as a pager the ViewModel owns, the scope bar's picks, the search query, a view's channel
 * and the open chip's channels. The query, picks, channel, Hide finished's pick, open chip and the pager's limit live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class FeedViewModel(
    private val feed: FeedRepository,
    groups: GroupRepository,
    subscriptions: SubscriptionRepository,
    mediaLinks: MediaLinkRepository,
    highlights: FeedHighlights,
    private val inbox: InboxRepository,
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
    private val views: SavedViewRepository,
    private val clock: () -> Long,
    private val handle: SavedStateHandle,
) : ViewModel() {
    /** What the picker of the saved views does (docs/ui.md). */
    val viewEvents: SavedViewsEvents = object : SavedViewsEvents(views, ViewSurface.FEED, viewModelScope) {
        override fun open(id: String?) = openView(id)

        override fun now(search: Boolean, changing: SavedView?): ViewQuery = viewNow(search, changing)

        override fun shown(id: String) = setView(id)

        override fun lift(gone: FacetSelection) {
            fun FeedFilter.lifted() = withFacets(toFacetSelection().without(gone))
            inDraft { it.lifted() }
            updateApplied(selection.value.lifted())
        }
    }

    private val startView = views.startView(ViewSurface.FEED)

    private val opening = !handle.contains(OPENED)

    init {
        // why: before the states below read the handle, so the first frame is the view's; the mark keeps a restored Feed as the user left it
        if (opening) {
            handle[OPENED] = true
            val kind = startKind(prefs.prefState(FeedKindPref).value, prefs.prefState(FeedStartPref).value, null)
            viewEvents.stored.value.firstOrNull { it.id == startView.value }?.let { writeView(it.id, it.query, kind) }
        }
    }

    private val activeView = MutableStateFlow(handle.get<String>(VIEW))
    private val mode = MutableStateFlow(readMode())

    /** The part of the Feed that shows, ahead of [uiState], which has it once the list for it is ready. */
    val shownMode: StateFlow<FeedMode> get() = mode
    private val recentWindow = prefs.prefState(RecentWindowPref)

    /** The search query of the current mode. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(readQuery(mode.value))
        private set

    private val recentNow = MutableStateFlow(clock())
    private val draftState = MutableStateFlow(readDraft())
    private val selection = MutableStateFlow(readSelection())
    private val channel = MutableStateFlow(handle.get<String>(CHANNEL))

    // why: Hide finished picked here is this view's own and never writes the pref every view starts from; null follows the pref
    private val hideFinished = MutableStateFlow(handle.get<Boolean>(HIDE_FINISHED))
    private val hideWatchedPref = prefs.prefState(HideWatchedPref)
    private val inspecting = MutableStateFlow(handle.get<String>(INSPECT))
    private val shelf = MutableStateFlow(handle.get<String>(SHELF)?.let { n -> MusicShelf.entries.firstOrNull { it.name == n } })
    private val offered = MutableStateFlow<ScopeChoices?>(null)

    // why: the groups and categories of every kind, since a view opens in the mixed Feed whatever kind shows now
    private val mixed: StateFlow<ScopeChoices?> = groups.scopeChoices(FeedKind.DYNAMIC).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private val highlight = MutableStateFlow(readHighlight())

    // why: the pager lives as long as this ViewModel, so a return to the Feed shows its last page in the first frame (#433); after process death the saved limit makes the new one
    private val pager = handle.get<Int>(LIMIT)?.let { feed.pager(viewModelScope, it) } ?: feed.pager(viewModelScope)

    // why: the offer and the pick are read together, so a kind the feed no longer holds falls back to Automatic without overwriting the pref
    // why: it starts from the stored kind, read from the rows prefState keeps loaded, so a Feed saved on Videos filters its first page and does not open unfiltered for a frame
    // why: Automatic shows what the subscriptions resolve to, also while the switcher is hidden because one family is followed
    // why: a fixed start gives the kind at every app start; a pick in the switcher lasts in the handle, like Library's section, and the stored kind is what LAST_USED opens on
    private val picked = MutableStateFlow(pickedKind())
    private val feedKinds = combine(
        combine(prefs.pref(FeedKindPref), prefs.pref(FeedStartPref), picked) { stored, start, pick -> Triple(stored, start, pick) },
        combine(
            combine(feed.followedFamilies(), inbox.pendingFamilies(), ::Pair),
            feed.subscriptionFamilies(),
            feed.consumedFamilies(clock),
            subscriptions.all(),
            feed.familiesByFollow(),
        ) { (held, pending), families, consumed, subs, familiesOf ->
            // why: a pending entry outlives its feed row, and its family must stay reachable from Recent too
            FeedFamilies(held + pending, pending, families, consumed, subs, familiesOf)
        },
    ) { (stored, start, pick), (followed, pending, families, consumed, subs, familiesOf) ->
        val kinds = offeredKinds(followed)
        val kind = startKind(stored, start, pick).takeIf { it in kinds } ?: FeedKind.AUTOMATIC
        val resolved = resolveAutomatic(consumed, families, followed)
        val effective = kind.shown(resolved)
        // why: Automatic is a presentation preference only; in the All view its offers stay the whole Feed's, not the resolved family's
        val scope = if (kind == FeedKind.AUTOMATIC) FeedKind.DYNAMIC else effective
        val listed = subs.filter { it.showInInbox }
        val follows = FeedKind.entries.filter { it in followed }.associateWith { family -> listed.filter { family in it.families(familiesOf[it.key]) }.mapTo(HashSet()) { it.key } }
        FeedKinds(kinds, kind, resolved, offeredFrequencies(scope, subs, familiesOf), offeredSources(scope, subs, familiesOf), follows, pending, start == FeedStart.LAST_USED)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        startKind(prefs.prefState(FeedKindPref).value, prefs.prefState(FeedStartPref).value, picked.value).let { kind ->
            val lastUsed = prefs.prefState(FeedStartPref).value == FeedStart.LAST_USED
            FeedKinds(emptyList(), kind, FeedKind.DYNAMIC, offeredFrequencies(kind.shown(FeedKind.DYNAMIC), emptyList()), emptyList(), emptyMap(), emptySet(), lastUsed)
        },
    )

    private val resumed = MutableStateFlow(true)

    // why: Recent's list and highlights rest while the Inbox shows, as they do while the Feed is off screen
    private val recentShown = combine(resumed, mode) { on, shown -> on && shown == FeedMode.RECENT }.distinctUntilChanged()
    private val recent: Flow<RecentFeedState> = combine(mode, recentNow, recentWindow) { m, n, w -> RecentFeedState(m, n, w) }
    private val alsoNew = prefs.prefState(AlsoNewPref)
    private val groupsMode = combine(feedKinds, alsoNew) { kinds, on -> if (on) kinds.groupsMode else GroupsMode.None }.distinctUntilChanged()

    private val excludedSources = selection.map { it.excludedSources }.distinctUntilChanged()

    // why: the groups are read only while Dynamic (highlights) or Automatic resolves to a family (Also new), and not while Recent is off screen;
    // starting empty keeps the Feed from waiting on them, since the shares hold back while a refresh round runs
    private val highlightGroups: StateFlow<List<HighlightGroup>> = groupsMode
        .flatMapLatest { mode ->
            if (mode == GroupsMode.None) {
                flowOf(emptyList())
            } else {
                // why: a source picked here changes only the read below, so the groups on screen stay until the new ones answer
                val groups: Flow<List<HighlightGroup>> = combine(recentShown, excludedSources, ::Pair).flatMapLatest { (shown, excluded) ->
                    if (shown) {
                        when (mode) {
                            GroupsMode.Highlights -> highlights.highlights(excluded)
                            is GroupsMode.AlsoNew -> highlights.alsoNew(mode.main, excluded)
                            GroupsMode.None -> flowOf(emptyList())
                        }
                    } else {
                        emptyFlow()
                    }
                }
                groups.onStart { emit(emptyList()) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyList())

    init {
        syncPager()
        refilter(selection.value)
        // why: a new kind refilters the pager while the user's own type picks stay untouched in the selection
        viewModelScope.launch {
            combine(
                feedKinds.map { it.kind }.distinctUntilChanged(),
                recentNow,
                recentWindow,
            ) { _, _, _ -> }.collect { refilter(selection.value) }
        }
    }

    /** The list's paging, for the grid's tail. */
    val list: PagedList get() = pager

    /** The refresh round's progress, apart from [uiState] so a tick does not draw the whole screen again. */
    val updates: StateFlow<UpdatesState> get() = feed.updates

    /** Transient typed causes of the current actionable refresh failures, by subscription. */
    val failures: StateFlow<Map<SubKey, Throwable>> = feed.failureCauses.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyMap())

    private val hidden = combine(hideWatchedPref, hideFinished, ::Hiding)

    // why: a highlight's scope stands in for the other picks, which can leave its subscriptions out
    private val inboxPicks: Flow<InboxFilter> = combine(selection, highlight, feedKinds, groups.grouped(), groups.categoryMode()) { picked, scope, kinds, grouped, mode ->
        scope?.filter() ?: picked.mediaOf(kinds.kind).inInbox(grouped, mode)
    }.distinctUntilChanged()

    // why: each letter typed goes through every pending entry, so the search waits for a pause; an emptied field and the picks do not
    @OptIn(FlowPreview::class)
    private val inboxText: Flow<String> = handle.getStateFlow(QUERY_INBOX, "").map { it.trim() }.distinctUntilChanged().debounce { if (it.isEmpty()) 0L else TYPING_PAUSE_MILLIS }

    private val inboxPlaces = InboxPlaces()

    private val inboxView = inbox.view(combine(inboxPicks, inboxText) { picks, text -> picks.copy(text = text) })

    /** Whether the Inbox lists what its search field says; false until the list shows it, when an act that names the search would reach other entries. */
    val inboxSettled: Flow<Boolean> = combine(handle.getStateFlow(QUERY_INBOX, ""), inboxView.listed) { typed, listed -> typed.trim() == listed?.text.orEmpty() }.distinctUntilChanged()

    /** The pending Inbox groups with the entries that pass the search and the media of the picked feed with the picks both tabs share, or the highlight's scope, in the order of [InboxPlaces]. */
    val inboxGroups: Flow<List<InboxGroup>> = inboxView.listing.map(inboxPlaces::ordered).onStart { inboxPlaces.clear() }

    /** What the Inbox's rows read and do under the same picks. */
    val inboxActs = InboxActs(inbox, inboxView, inboxPlaces, viewModelScope)

    /** The number of pending Inbox groups, never narrowed by local filters. */
    val inboxBadge: Flow<Int> = inbox.pendingGroupCount()

    private val unsearched = inbox.view(inboxPicks)

    // why: the line that shows it opens the Inbox under the same picks and an empty search, so it counts the groups the Inbox then lists; Recent alone shows it
    private val olderInbox: Flow<Int> = recentShown.flatMapLatest { shown ->
        if (!shown) return@flatMapLatest emptyFlow()
        combine(unsearched.groups, recentNow, recentWindow) { pending, now, window ->
            val cutoff = recentCutoff(now, window)
            pending.count { it.oldestPendingAtMillis < cutoff }
        }
    }.onStart { emit(0) }

    private val inboxPart = combine(highlightGroups, alsoNew, highlight, olderInbox) { groups, on, scope, older -> InboxPart(groups, on, scope, older) }

    // why: the shelves are picked from the page the Feed's own query reads, so the scope's picks, Hide finished, the content gate and the distraction filters apply as they do to the grid
    private val shelves = combine(pager.items, selection, feedKinds, subscriptions.all(), recentNow) { items, picked, kinds, subs, now ->
        if (kinds.presented(picked) == FeedKind.MUSIC && items != null) musicShelves(items, subs, now) else emptyList()
    }

    private val listPart = combine(pager.items, pager.end, pager.more, feedKinds, shelves) { items, end, more, kinds, shelves ->
        // why: saved with each page so a restored process asks for as many items as were shown
        handle[LIMIT] = pager.limit
        ListPart(items, end, more, pager.limit, kinds, shelves)
    }

    // why: the chips follow the explicit kind the list shows (Automatic stays on All), so a stale pick drops through within
    private val choices = feedKinds.map { it.scope }.distinctUntilChanged()
        .flatMapLatest { kind -> groups.scopeChoices(kind).onEach(::offer) }

    private val sourcePart = combine(groups.grouped(), choices, selection) { grouped, choices, picked ->
        SourcePart(grouped.subscriptions, grouped.extensions, choices, picked, grouped)
    }

    private val flagsPart = combine(hidden, archive.shown(), feed.updates.map { it.running }.distinctUntilChanged(), subscriptions.imports, inboxPart) { hide, offer, running, imports, inbox ->
        FlagsPart(hide, offer, running, imports, inbox)
    }

    // why: the channels' categories are read only while an auto-category chip is open
    private val categories = inspecting.flatMapLatest { key -> if (key?.startsWith(CATEGORY_KEY) == true) groups.channelCategories() else flowOf(emptyMap()) }

    // why: a type or frequency chip's channel list is read only while its menu is open
    private val itemTypes: Flow<Map<SubKey, Set<HeldType>>> = inspecting.flatMapLatest { key -> if (key == SERIES_KEY || key?.startsWith(TYPE_KEY) == true) feed.subscriptionItemTypes() else flowOf(emptyMap()) }

    private val frequenciesOf: Flow<Map<SubKey, UploadFrequency>> = inspecting.flatMapLatest { key -> if (key?.startsWith(FREQUENCY_KEY) == true) feed.subscriptionFrequencies() else flowOf(emptyMap()) }

    private val density = layout.density(LayoutScreen.FEED)

    private val comicsDensity = layout.density(LayoutScreen.FEED_COMICS)

    private val zone = systemTimeZone()

    private val inspectPart = combine(inspecting, categories, itemTypes, frequenciesOf) { i, cats, types, freqs -> InspectPart(i, cats, types, freqs) }

    private val searches = combine(mode, handle.getStateFlow(QUERY_RECENT, ""), handle.getStateFlow(QUERY_INBOX, "")) { shown, recent, inbox -> if (shown == FeedMode.INBOX) inbox else recent }

    private val shownPicks = combine(mode, feedKinds.map { it.kind }.distinctUntilChanged(), selection, channel, searches) { mode, kind, picks, channel, text ->
        // why: the default holds the media of a type feed picked in Settings, which the user did not pick here
        ShownPicks(FeedShown(mode, picks.mediaOf(kind), channel, hideFinished = false, text), FeedFilter().mediaOf(kind))
    }

    private val place = combine(groups.grouped(), mixed) { grouped, choices -> FeedPlace(choices, grouped.subscriptions, grouped.extensions) }.onStart { emit(FeedPlace()) }

    /** The saved views and the one the Feed shows (docs/ui.md). */
    val savedViews: StateFlow<SavedViewsUi> = combine(
        combine(viewEvents.stored, startView, activeView, ::StoredViews),
        place,
        shownPicks,
        highlight,
        combine(hideWatchedPref, hideFinished, ::Pair),
    ) { stored, place, picks, scope, (hides, pick) ->
        val shown = picks.shown.copy(hideFinished = pick ?: hides)
        savedViewsUi(
            stored,
            place::fit,
            // why: the default is one of either tab, and leaves the search alone
            shows = { view -> scope == null && (view?.let { place.applied(it).query.shown(hides) } ?: FeedShown(shown.mode, picks.plain, null, hides, null)).fits(shown) },
            picks = shown.picks.toFacetSelection().toViewFacets() + listOfNotNull(shown.channel?.let { ViewFacet(CHANNEL_FACET, it) }),
            // why: a highlight's channels are the ones of the moment, which a view would keep as if they were picked
            canSave = scope == null,
            search = shown.text.orEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SavedViewsUi())

    private val viewPart = combine(channel, inspectPart, shelf, comicsDensity, draftState) { c, i, s, comics, draft ->
        ViewPart(c, i.inspecting, i.categories, i.types, i.frequencies, s, comics, draft)
    }

    private val shownBase = combine(
        combine(density, artwork.observe()) { d, art -> d to art },
        mediaLinks.matchIndex(),
        status.statuses(),
        installedSources.sources(),
    ) { da, matches, statuses, sources ->
        ShownPart(da.first, matches, statuses, sources, da.second, currentRecent())
    }

    private val shownPart = combine(shownBase, recent) { shown, recent -> shown.copy(recent = recent) }

    val uiState: StateFlow<FeedUiState> = combine(listPart, sourcePart, flagsPart, viewPart, shownPart) { l, s, f, v, shown ->
        val kinds = l.kinds
        val presented = kinds.presented(s.selection)
        val now = shown.recent.now
        FeedUiState(
            items = l.items,
            end = l.end,
            more = l.more,
            limit = l.limit,
            subscriptions = s.subscriptions,
            installed = s.installed,
            selection = s.selection,
            mode = shown.recent.mode,
            mediaChoices = listOf(MediaChoice(null)) + kinds.choices(shown.recent.mode).map { MediaChoice(it) },
            mediaChip = f.inbox.scope?.takeIf { shown.recent.mode == FeedMode.INBOX }?.let { mediaChip(it, kinds.follows) } ?: mediaChip(s.selection),
            draft = v.draft,
            choices = s.choices,
            hideWatched = f.hiding.on,
            hideWatchedInSettings = f.hiding.pref,
            archiveOffer = f.archiveOffer,
            running = f.running,
            imports = f.imports,
            channel = v.channel,
            inspecting = inspectOf(v.inspecting, s.choices),
            grouped = s.grouped,
            categoriesOf = v.categoriesOf,
            density = shown.density,
            matches = shown.matches,
            statuses = shown.statuses,
            sources = shown.sources,
            kinds = kinds.kinds,
            kind = kinds.kind,
            resolved = kinds.resolved,
            presented = presented,
            recentNow = now,
            frequencies = kinds.frequencies,
            offeredSources = kinds.offeredSources,
            alsoNew = f.inbox.alsoNew,
            highlights = f.inbox.groups,
            highlight = f.inbox.scope,
            olderInbox = f.inbox.older,
            window = shown.recent.window,
            shelves = l.shelves,
            shelf = v.shelf,
            works = if (presented == FeedKind.COMICS) worksOf(l.items.orEmpty(), s.subscriptions, now, shown.statuses) else emptyList(),
            comicsDensity = v.comicsDensity,
            // why: built from this snapshot's own values, not the pager's fields, so the filter cannot lag the state it sits in
            listFilter = listed(s.selection, kinds.kind, v.channel, f.hiding.pick, shown.recent),
            typesOf = v.typesOf,
            frequenciesOf = v.frequenciesOf,
            workGroups = groupWorks(l.items.orEmpty(), feedFlow(s.subscriptions), zone, { it.workKey() }, { it.recentAtMillis(now) }, { it.fetchedAtMillis }),
            art = shown.art,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        FeedUiState(
            selection = selection.value,
            mode = mode.value,
            mediaChoices = listOf(MediaChoice(null)),
            mediaChip = highlight.value?.let { mediaChip(it, emptyMap()) } ?: mediaChip(selection.value),
            draft = draftState.value,
            hideWatched = hidesFinished(),
            hideWatchedInSettings = hideWatchedPref.value,
            channel = channel.value,
            highlight = highlight.value,
            window = recentWindow.value,
            alsoNew = alsoNew.value,
            density = density.value,
            comicsDensity = comicsDensity.value,
            statuses = status.statusesNow(),
            kind = feedKinds.value.kind,
            resolved = feedKinds.value.resolved,
            presented = feedKinds.value.presented(selection.value),
            recentNow = recentNow.value,
            frequencies = feedKinds.value.frequencies,
            listFilter = listed(selection.value),
        ),
    )

    /** What the item menu does on a feed item (docs/ui.md). */
    val menu: ItemMenuEvents = itemActions.menuEvents()

    init {
        // why: at a cold start the Feed can be made before the settings' rows are in memory, and it then knew of no pinned view above
        if (opening && activeView.value == null) viewModelScope.launch { openLate() }
    }

    /** Opens the pinned view once the settings are read, unless the user has picked something by then. */
    private suspend fun openLate() {
        val id = views.openingView(ViewSurface.FEED)?.id ?: return
        val view = viewEvents.stored.mapNotNull { list -> list.firstOrNull { it.id == id } }.first()
        val kind = startKind(prefs.prefValue(FeedKindPref), prefs.prefValue(FeedStartPref), null)
        if (untouched()) show(view, kind)
    }

    private fun untouched(): Boolean = activeView.value == null && picked.value == null && highlight.value == null && channel.value == null && hideFinished.value == null &&
        draftState.value == null && mode.value == FeedMode.RECENT && query.isEmpty() && selection.value == FeedFilter()

    /** Reads the Feed again while it is on screen; [pause] stops its query when it is not. */
    fun resume() {
        resumed.value = true
        syncPager()
    }

    fun pause() {
        resumed.value = false
        syncPager()
    }

    /** Re-reads the clock and resumes the Feed, so Recent's window follows a date change while the app was away. */
    fun onResume() {
        val now = clock()
        // why: a new clock is a new filter, which starts the list over at one page, so a return on the same day keeps the window and the loaded pages
        if (localDateOf(now, zone) != localDateOf(recentNow.value, zone)) recentNow.value = now
        resume()
    }

    // why: the pager reads Recent's list alone, so it rests while the Inbox shows and goes on from the same pages and filter after it
    private fun syncPager() {
        if (resumed.value && mode.value == FeedMode.RECENT) pager.resume() else pager.pause()
    }

    // why: the pager drops a filter it already reads, so a caller that changed several parts of it calls this once at the end
    private fun refilter(next: FeedFilter) = pager.setFilter(listed(next), readQuery(FeedMode.RECENT).trim())

    /** Switches the primary navigation between Recent, Inbox and Upcoming, keeping the shared facet selection and each mode's query; a highlight's scope ends with the Inbox it opened. */
    fun selectMode(next: FeedMode) {
        if (mode.value == next) return
        if (next == FeedMode.RECENT) setHighlight(null)
        handle[MODE] = next.name
        query = readQuery(next)
        mode.value = next
        syncPager()
    }

    /** The saved scroll position of [mode]'s grid, as first visible item index and offset. */
    fun scrollPosition(mode: FeedMode = this.mode.value): Pair<Int, Int> {
        val saved = handle.get<String>(scrollKey(mode))?.split(':') ?: return 0 to 0
        return (saved.getOrNull(0)?.toIntOrNull() ?: 0) to (saved.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    /** Saves [mode]'s grid scroll position in [handle], so each mode keeps its own place across recreation and resizing. */
    fun saveScrollPosition(index: Int, offset: Int, mode: FeedMode = this.mode.value) {
        handle[scrollKey(mode)] = "$index:$offset"
    }

    private fun scrollKey(mode: FeedMode): String = when (mode) {
        FeedMode.RECENT -> SCROLL_RECENT
        FeedMode.INBOX -> SCROLL_INBOX
        FeedMode.UPCOMING -> SCROLL_UPCOMING
    }

    fun search(text: String) {
        val before = query.trim()
        query = text
        handle[queryKey(mode.value)] = text
        // why: the Inbox reads its query from the handle; Recent's list and channel pick are not its own
        if (mode.value == FeedMode.INBOX || text.trim() == before) return
        liftChannel()
    }

    /**
     * Picks [family] on the quick media chip, immediately replacing the media facet with it, or All for null. A type feed gives way to Automatic,
     * and while the Feed opens on Last used the pick is stored for the next start; no other way to a media facet stores one.
     */
    fun pickMedia(family: FeedKind?) {
        setHighlight(null)
        if (feedKinds.value.kind.isFamily) openShelf(null)
        // why: pinned before the store, or the stored family would turn this Feed into a type feed over the facet the chip writes
        showKind(FeedKind.AUTOMATIC)
        storeLastUsed(family ?: FeedKind.AUTOMATIC)
        inDraft { it.withMedia(family ?: FeedKind.DYNAMIC) }
        apply(selection.value.withMedia(family ?: FeedKind.DYNAMIC))
    }

    // why: the chips stay in reach beside the editor's pane, and Apply would put back what one of them changed since the editor opened
    private fun inDraft(change: (FeedFilter) -> FeedFilter) = editDraft { it.withFilter(change(FeedFilter().withFacets(it))) }

    /** Opens the staged filter editor with a snapshot of the committed selection and Hide finished. */
    fun openEditor() {
        updateDraft(selection.value.toFacetSelection().withHideWatched(hidesFinished()))
    }

    /** Applies [transform] to the open draft without committing it or touching the list. */
    fun editDraft(transform: (FacetSelection) -> FacetSelection) {
        val current = draftState.value ?: return
        updateDraft(transform(current))
    }

    /** Commits the draft in one selection update and one pager reset; Hide finished stays this view's own and writes no preference. */
    fun applyDraft() {
        val current = draftState.value ?: return
        // why: a group or category deleted while the editor was open is still in the draft
        val next = selection.value.withFacets(current).within(offered.value).selection
        updateDraft(null)
        setHighlight(null)
        setHideFinished(current.hidesWatched)
        apply(next)
        refilter(selection.value)
    }

    /** Closes the editor, discarding every draft edit. */
    fun cancelDraft() = updateDraft(null)

    /** Clears every draft facet the editor shows in this mode while keeping it open; committed state and preferences stay untouched. */
    fun resetDraft() {
        val current = draftState.value ?: return
        // why: the Inbox's editor has no Hide finished, which belongs to Recent's list
        updateDraft(FacetSelection().withHideWatched(if (mode.value == FeedMode.INBOX) current.hidesWatched else hideWatchedPref.value))
    }

    private fun updateDraft(next: FacetSelection?) {
        draftState.value = next
        writeDraft(next)
    }

    /** Takes [next] as the scope's picks, dropping what the choices no longer offer. */
    fun select(next: FeedFilter) {
        setHighlight(null)
        apply(next.within(offered.value).selection)
    }

    /** Shows every channel again. */
    private fun liftChannel() {
        dropChannel()
        refilter(selection.value)
    }

    private fun dropChannel() {
        channel.value = null
        handle[CHANNEL] = null
    }

    /** Opens the channels of the chip [target], or closes the list for null. */
    fun inspect(target: ChipInspect?) {
        val key = when (target) {
            is ChipInspect.UserGroup -> GROUP_KEY + target.group.id
            is ChipInspect.AutoCategory -> CATEGORY_KEY + target.category
            is ChipInspect.Type -> TYPE_KEY + target.type.name
            ChipInspect.Series -> SERIES_KEY
            is ChipInspect.Frequency -> FREQUENCY_KEY + target.frequency.name
            null -> null
        }
        inspecting.value = key
        handle[INSPECT] = key
    }

    /** Hides the finished items in this view, or shows them, whatever the preference every view starts from says. */
    fun hideWatched(on: Boolean) {
        editDraft { it.withHideWatched(on) }
        setHideFinished(on)
        refilter(selection.value)
    }

    private fun setHideFinished(on: Boolean) {
        val pick = on.takeUnless { it == hideWatchedPref.value }
        hideFinished.value = pick
        handle[HIDE_FINISHED] = pick
    }

    private fun hidesFinished(): Boolean = hideFinished.value ?: hideWatchedPref.value

    /** Stores the View button's pick as the Feed's layout. */
    fun setDensity(density: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.FEED.pref, density) }
    }

    /** Shows or hides Also new on this device. */
    fun showAlsoNew(on: Boolean) {
        viewModelScope.launch { prefs.set(AlsoNewPref, on) }
    }

    /** Stores the View button's pick as the Comics feed's layout. */
    fun setComicsDensity(density: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.FEED_COMICS.pref, density) }
    }

    /** Shows [kind] until the app closes, and stores it while the Feed opens on Last used; the list refilters once it reaches the state. A highlight's scope ends with the kind. */
    fun setKind(kind: FeedKind) {
        setHighlight(null)
        openShelf(null)
        showKind(kind)
        storeLastUsed(kind)
    }

    private fun showKind(kind: FeedKind) {
        picked.value = kind
        handle[KIND] = kind.name
    }

    /** Stores [kind] as what Last used opens on; a fixed or Automatic start leaves the stored one alone. */
    private fun storeLastUsed(kind: FeedKind) {
        if (!feedKinds.value.lastUsed) return
        handle[KIND_STORED] = true
        viewModelScope.launch { prefs.set(FeedKindPref, kind) }
    }

    /** Lifts the media chip with the other picks, whether the Feed opened on it or it was picked since; a facet that no chip stored stores nothing. */
    private fun liftChip() {
        if (feedKinds.value.kind.isFamily) {
            setKind(FeedKind.AUTOMATIC)
        } else if (handle.contains(KIND_STORED)) {
            storeLastUsed(FeedKind.AUTOMATIC)
        }
    }

    /** Opens the Inbox on the pending entries of the highlight group [kind], or of its one [work]; the Inbox's own search starts empty. */
    fun openHighlight(kind: HighlightKind, work: SubKey? = null) {
        val shown = highlightGroups.value.firstOrNull { it.kind == kind }?.entries.orEmpty().mapTo(HashSet()) { it.key }
        val follows = if (work == null) shown else shown.filterTo(HashSet()) { it == work }
        if (follows.isEmpty()) return
        setHighlight(HighlightScope(kind, follows, work))
        openOlder()
    }

    /** Opens the Inbox under the picks both tabs share; its own search starts empty, so it lists every group [FeedUiState.olderInbox] counts. */
    fun openOlder() {
        handle[QUERY_INBOX] = ""
        selectMode(FeedMode.INBOX)
    }

    /** Turns SFW mode off, the way out of a feed it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** Lifts every filter pick of the current mode, keeping global policy, mode, query, layout and Hide finished; the Inbox leaves a view's channel, which only Recent reads. */
    fun clearFilters() {
        if (mode.value == FeedMode.INBOX) {
            // why: the picks rest under a highlight's scope, so lifting it brings them back with their chips
            if (highlight.value != null) return setHighlight(null)
            setView(null)
            // why: a type feed narrows the Inbox by its own media, which no pick holds
            liftChip()
            inDraft { FeedFilter() }
            updateApplied(FeedFilter())
            return
        }
        liftChip()
        inDraft { FeedFilter() }
        setView(null)
        dropChannel()
        select(FeedFilter())
        refilter(selection.value)
    }

    /** Removes one applied choice from the committed scope, clearing the highlight or channel or turning Hide finished off. */
    fun removeApplied(choice: AppliedChoice) {
        when (choice) {
            is AppliedChoice.Highlight -> setHighlight(null)

            is AppliedChoice.Channel -> liftChannel()

            AppliedChoice.HideWatched -> hideWatched(false)

            else -> {
                inDraft { withoutApplied(it, choice) }
                updateApplied(withoutApplied(selection.value, choice))
            }
        }
    }

    /** Removes every applied choice in one selection update and one pager reset, and leaves the saved view they came from; lifting a highlight keeps it. */
    fun clearApplied() {
        val applied = uiState.value.applied
        if (highlight.value == null) setView(null)
        var next = selection.value
        if (AppliedChoice.HideWatched in applied) editDraft { it.withHideWatched(false) }
        inDraft { applied.fold(it, ::withoutApplied) }
        for (choice in applied) {
            when (choice) {
                is AppliedChoice.Highlight -> setHighlight(null)
                is AppliedChoice.Channel -> dropChannel()
                AppliedChoice.HideWatched -> setHideFinished(false)
                else -> next = withoutApplied(next, choice)
            }
        }
        updateApplied(next)
        refilter(selection.value)
    }

    private fun withoutApplied(base: FeedFilter, choice: AppliedChoice): FeedFilter = when (choice) {
        is AppliedChoice.Group -> if (choice.excluded) base.copy(excludedGroups = base.excludedGroups - choice.id) else base.copy(groupId = base.groupId.takeUnless { it == choice.id })

        is AppliedChoice.Source -> base.copy(sources = base.sources - choice.source, excludedSources = base.excludedSources - choice.source)

        is AppliedChoice.Category -> if (choice.excluded) {
            base.copy(excludedCategories = base.excludedCategories - choice.category)
        } else {
            base.copy(categories = base.categories - choice.category)
        }

        is AppliedChoice.Type -> base.within(offered.value).withTag(ScopeTag.Type(choice.type), TagState.OFF)

        is AppliedChoice.Series -> base.within(offered.value).withTag(ScopeTag.Series, TagState.OFF)

        is AppliedChoice.Frequency -> base.within(offered.value).withTag(ScopeTag.Frequency(choice.frequency), TagState.OFF)

        is AppliedChoice.Highlight, is AppliedChoice.Channel, AppliedChoice.HideWatched -> base
    }

    // why: removing a filter keeps the view's channel, unlike select(), which starts a new scope pick
    private fun updateApplied(next: FeedFilter) {
        if (next == selection.value) return
        selection.value = next
        write(next)
        refilter(next)
    }

    private fun setHighlight(scope: HighlightScope?) {
        highlight.value = scope
        handle[HIGHLIGHT] = scope?.kind?.name
        handle[HIGHLIGHT_WORK] = scope?.work?.let(::savedKey)
        handle[HIGHLIGHT_FOLLOWS] = scope?.follows?.mapTo(ArrayList(), ::savedKey)
    }

    // why: a source key has no slash, so the first one ends it whatever the creator id holds (a podcast's is its feed address)
    private fun savedKey(key: SubKey): String = "${key.source}/${key.creatorId}"

    private fun restoredKey(saved: String): SubKey = SubKey(saved.substringBefore('/'), saved.substringAfter('/'))

    private fun readHighlight(): HighlightScope? {
        val kind = handle.get<String>(HIGHLIGHT)?.let { n -> HighlightKind.entries.firstOrNull { it.name == n } } ?: return null
        val follows = handle.get<List<String>>(HIGHLIGHT_FOLLOWS).orEmpty().mapTo(HashSet(), ::restoredKey)
        return HighlightScope(kind, follows, handle.get<String>(HIGHLIGHT_WORK)?.let(::restoredKey)).takeIf { follows.isNotEmpty() }
    }

    /** Narrows the Music feed to the grid of [target] (See all), or back to the shelves for null. */
    fun openShelf(target: MusicShelf?) {
        shelf.value = target
        handle[SHELF] = target?.name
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
        val before = offered.value
        offered.value = choices
        // why: a view still shown as it was saved follows its picks, so a group that has a new id stays picked and a category offered again comes back
        val view = activeView.value?.let { id -> viewEvents.stored.value.firstOrNull { it.id == id } }
        if (view != null && listOf(before, mixed.value, null).any { selection.value == viewPicks(view, it) }) return updateApplied(viewPicks(view, choices))
        val picked = selection.value
        val kept = picked.within(choices).selection
        // why: written only when a pick drops out; off the main thread, as in tests, a pick made meanwhile would be lost under the ones read here
        if (kept != picked) apply(kept)
    }

    /** Shows the view [id] in place of every pick, the search and the tab, or, for null, the Feed's default in this tab. No preference is written. */
    private fun openView(id: String?) {
        show(id?.let { wanted -> viewEvents.stored.value.firstOrNull { it.id == wanted } ?: return }, feedKinds.value.kind)
    }

    /** Shows [view] over the feed [kind], or the Feed's default for null. */
    private fun show(view: SavedView?, kind: FeedKind) {
        setHighlight(null)
        openShelf(null)
        updateDraft(null)
        if (view == null) writeView(null, ViewQuery(mode = mode.value.name), FeedKind.AUTOMATIC) else writeView(view.id, FeedPlace(mixed.value ?: offered.value).applied(view).query, kind)
        activeView.value = view?.id
        picked.value = pickedKind()
        val next = readMode()
        query = readQuery(next)
        mode.value = next
        channel.value = handle.get<String>(CHANNEL)
        hideFinished.value = handle.get<Boolean>(HIDE_FINISHED)
        selection.value = readSelection()
        syncPager()
        refilter(selection.value)
    }

    /** Writes what the view [id] asks to the handle, over the feed [kind] shown now. It runs before the states exist, so it reads none of them. */
    private fun writeView(id: String?, view: ViewQuery, kind: FeedKind) {
        val shown = view.feedMode()
        handle[VIEW] = id
        // why: a view holds its own media, so a type feed picked in Settings rests while it shows; the default brings it back
        // why: once a chip is stored, the stored kind is the next start's; the default of this Feed is then every family, not that chip
        if (id == null || kind.isFamily) handle[KIND] = FeedKind.AUTOMATIC.name.takeIf { id != null || handle.contains(KIND_STORED) }
        handle[MODE] = shown.name
        handle[queryKey(shown)] = view.text.orEmpty()
        handle[CHANNEL] = view.facets.channel()
        handle[HIDE_FINISHED] = view.hideFinished
        write(view.facets.picks())
    }

    private fun viewPicks(view: SavedView, choices: ScopeChoices?): FeedFilter = FeedPlace(choices).applied(view).query.facets.picks()

    private fun setView(id: String?) {
        activeView.value = id
        handle[VIEW] = id
    }

    /** What the Feed shows now as a view holds it, each pick with the name it goes by; saved over [changing], with the picks of it this device does not have. */
    private fun viewNow(search: Boolean, changing: SavedView?): ViewQuery {
        val state = uiState.value
        val recent = mode.value == FeedMode.RECENT
        val picks = selection.value.mediaOf(feedKinds.value.kind).toFacetSelection().toViewFacets { value ->
            when (value.kind) {
                FacetKind.GROUP -> offered.value?.groups?.firstOrNull { it.id.toString() == value.id }?.name
                FacetKind.SOURCE -> state.installed.firstOrNull { it.id == value.id }?.name
                else -> null
            }
        }
        val alone = channel.value?.takeIf { recent }?.let { key -> ViewFacet(CHANNEL_FACET, key, name = state.subscriptions?.firstOrNull { savedKey(it.key) == key }?.name) }
        // why: a group or category can be missing here alone, and the other devices would lose it; one included group stands for the one before it
        val grouped = picks.any { it.kind == GROUP_FACET && !it.excluded }
        val missing = changing?.let { FeedPlace(mixed.value ?: offered.value).applied(it).gone }.orEmpty().filterNot { grouped && it.kind == GROUP_FACET && !it.excluded }
        return ViewQuery(picks + listOfNotNull(alone) + missing, mode.value.name, text = query.trim().takeIf { search && it.isNotEmpty() }, hideFinished = hideFinished.value.takeIf { recent })
    }

    private fun apply(next: FeedFilter) {
        if (next == selection.value) return
        // why: a new scope drops the view's channel, which only Recent shows; a pick made in the Inbox leaves it for Recent
        if (mode.value == FeedMode.RECENT) dropChannel()
        updateApplied(next)
    }

    /** These picks with the media of an explicit type feed; Automatic leaves the media facet to the user. */
    private fun FeedFilter.mediaOf(kind: FeedKind): FeedFilter = if (kind.isFamily) withMedia(kind) else this

    private fun listed(picks: FeedFilter): FeedFilter = listed(picks, feedKinds.value.kind, channel.value, hideFinished.value, currentRecent())

    /** What Recent's list reads: [picks] under [kind], the view's [channel], its own Hide finished and Recent's window. A pick that fits nothing lists nothing. */
    private fun listed(picks: FeedFilter, kind: FeedKind, channel: String?, hideFinished: Boolean?, recent: RecentFeedState): FeedFilter = picks.mediaOf(kind).copy(
        channel = channel?.let(::restoredKey),
        hideFinished = hideFinished,
        recentSinceMillis = recentCutoff(recent.now, recent.window),
        recentNowMillis = recent.now,
    )

    // why: read off the pager's rows, so the cards follow the gate, the hidden words and every pick of the Feed; a chapter counts as unread by the Hide finished predicate
    private fun worksOf(items: List<FeedItem>, subscriptions: List<Subscription>, now: Long, statuses: ItemStatuses): List<ComicWork> {
        // why: a status tick (playback progress) re-emits the statuses far more often than a chapter turns read, so the works are regrouped only when the rows, the subscriptions or a read flag change
        val watched = items.filterTo(HashSet()) { statuses.of(it.toPlayItem()).status.watched }
        worksMemo?.takeIf { it.items == items && it.subscriptions == subscriptions && it.now == now && it.watched == watched }?.let { return it.works }
        val works = comicWorks(items, subscriptions, now) { it in watched }
        worksMemo = WorksMemo(items, subscriptions, now, watched, works)
        return works
    }

    private var worksMemo: WorksMemo? = null

    private class WorksMemo(val items: List<FeedItem>, val subscriptions: List<Subscription>, val now: Long, val watched: Set<FeedItem>, val works: List<ComicWork>)

    private fun inspectOf(key: String?, choices: ScopeChoices?): ChipInspect? = when {
        key == null || choices == null -> null
        key.startsWith(GROUP_KEY) -> choices.groups.firstOrNull { it.id == key.removePrefix(GROUP_KEY).toLongOrNull() }?.let { ChipInspect.UserGroup(it) }
        key.startsWith(CATEGORY_KEY) -> ChipInspect.AutoCategory(key.removePrefix(CATEGORY_KEY))
        key.startsWith(TYPE_KEY) -> ContentType.entries.firstOrNull { it.name == key.removePrefix(TYPE_KEY) }?.let { ChipInspect.Type(it) }
        key == SERIES_KEY -> ChipInspect.Series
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
        handle[EXCLUDED_SOURCES] = ArrayList(f.excludedSources)
        handle[EXCLUDED_CATEGORIES] = ArrayList(f.excludedCategories)
        handle[EXCLUDED_FREQUENCIES] = ArrayList(f.excludedFrequencies.map { it.name })
        handle[SERIES] = f.series
        handle[EXCLUDED_SERIES] = f.excludedSeries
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
        excludedSources = handle.get<List<String>>(EXCLUDED_SOURCES).orEmpty().toSet(),
        excludedCategories = handle.get<List<String>>(EXCLUDED_CATEGORIES).orEmpty().toSet(),
        excludedFrequencies = handle.get<List<String>>(EXCLUDED_FREQUENCIES).orEmpty().mapNotNull { n -> UploadFrequency.entries.firstOrNull { it.name == n } }.toSet(),
        series = handle.get<Boolean>(SERIES) == true,
        excludedSeries = handle.get<Boolean>(EXCLUDED_SERIES) == true,
    )

    private fun pickedKind(): FeedKind? = handle.get<String>(KIND)?.let { n -> FeedKind.entries.firstOrNull { it.name == n } }

    private fun readMode(): FeedMode = handle.get<String>(MODE)?.let { name -> FeedMode.entries.firstOrNull { it.name == name } } ?: FeedMode.RECENT

    private fun queryKey(mode: FeedMode): String = when (mode) {
        FeedMode.RECENT -> QUERY_RECENT
        FeedMode.INBOX -> QUERY_INBOX
        FeedMode.UPCOMING -> QUERY_UPCOMING
    }

    private fun readQuery(mode: FeedMode): String = handle.get<String>(queryKey(mode)).orEmpty()

    private fun currentRecent(): RecentFeedState = RecentFeedState(mode.value, recentNow.value, recentWindow.value)

    private fun writeDraft(draft: FacetSelection?) {
        handle[DRAFT] = draft?.let(::draftLines)
    }

    // why: the first line marks an open editor, since an open draft may hold no pick
    private fun draftLines(draft: FacetSelection): ArrayList<String> = ArrayList(listOf(DRAFT_OPEN) + draft.toLines())

    private fun readDraft(): FacetSelection? = handle.get<List<String>>(DRAFT)?.let { facetSelectionOf(it.drop(1)) }

    private fun startKind(stored: FeedKind, start: FeedStart, pick: FeedKind?): FeedKind = pick ?: start.kind ?: stored

    private sealed interface GroupsMode {
        data object None : GroupsMode

        data object Highlights : GroupsMode

        data class AlsoNew(val main: FeedKind) : GroupsMode
    }

    private data class RecentFeedState(val mode: FeedMode, val now: Long, val window: RecentWindow)

    /** The families the feed or the Inbox holds ([followed]) and the ones the Inbox lists ([pending]), with what Automatic and the offers read. */
    private data class FeedFamilies(
        val followed: Set<FeedKind>,
        val pending: Set<FeedKind>,
        val families: Map<FeedKind, Int>,
        val consumed: Map<FeedKind, Int>,
        val subs: List<Subscription>,
        val familiesOf: Map<SubKey, Set<FeedKind>>,
    )

    /** What the Feed shows now, but for Hide finished, and the [plain] picks of its default. */
    private class ShownPicks(val shown: FeedShown, val plain: FeedFilter)

    private class ListPart(val items: List<FeedItem>?, val end: ListEnd, val more: Boolean, val limit: Int, val kinds: FeedKinds, val shelves: List<MusicShelfContent>)

    /**
     * What the subscriptions and the feed offer; [follows] holds each followed family with the subscriptions the Inbox lists of it, [pending] the
     * families it lists entries of, and [lastUsed] says whether the Feed opens on the chip picked last.
     */
    private class FeedKinds(
        val kinds: List<FeedKind>,
        val kind: FeedKind,
        val resolved: FeedKind,
        val frequencies: List<UploadFrequency>,
        val offeredSources: List<String>,
        val follows: Map<FeedKind, Set<SubKey>>,
        val pending: Set<FeedKind>,
        val lastUsed: Boolean,
    ) {
        val effective: FeedKind get() = kind.shown(resolved)

        /** The families [mode]'s media chips offer: over the Inbox only the ones it lists, so no chip leads to an empty one. */
        fun choices(mode: FeedMode): List<FeedKind> = if (mode == FeedMode.INBOX) FeedKind.entries.filter { it in pending } else follows.keys.toList()

        fun presented(selection: FeedFilter): FeedKind = presentedKind(kind, selection, follows.keys)

        val scope: FeedKind get() = if (kind == FeedKind.AUTOMATIC) FeedKind.DYNAMIC else effective

        val groupsMode: GroupsMode get() = when {
            effective == FeedKind.DYNAMIC -> GroupsMode.Highlights
            kind == FeedKind.AUTOMATIC && resolved != FeedKind.DYNAMIC -> GroupsMode.AlsoNew(resolved)
            else -> GroupsMode.None
        }
    }

    private class SourcePart(val subscriptions: List<Subscription>, val installed: List<InstalledExtension>, val choices: ScopeChoices, val selection: FeedFilter, val grouped: GroupedSubscriptions)

    private class InspectPart(val inspecting: String?, val categories: Map<SubKey, Set<String>>, val types: Map<SubKey, Set<HeldType>>, val frequencies: Map<SubKey, UploadFrequency>)

    private class ViewPart(val channel: String?, val inspecting: String?, val categoriesOf: Map<SubKey, Set<String>>, val typesOf: Map<SubKey, Set<HeldType>>, val frequenciesOf: Map<SubKey, UploadFrequency>, val shelf: MusicShelf?, val comicsDensity: FeedDensity, val draft: FacetSelection?)

    /** The highlight groups, whether they may show ([alsoNew]), the scope one of them opened in the Inbox and how many groups hold [older] entries. */
    private class InboxPart(val groups: List<HighlightGroup>, val alsoNew: Boolean, val scope: HighlightScope?, val older: Int)

    private data class ShownPart(val density: FeedDensity, val matches: MatchIndex, val statuses: ItemStatuses, val sources: InstalledSources, val art: WorkArt, val recent: RecentFeedState)

    /** Hide finished: the preference every view starts from and this view's own [pick] over it. */
    private class Hiding(val pref: Boolean, val pick: Boolean?) {
        val on: Boolean = pick ?: pref
    }

    private class FlagsPart(val hiding: Hiding, val archiveOffer: Boolean, val running: Boolean, val imports: Int, val inbox: InboxPart)

    private companion object {
        const val OPENED = "opened"
        const val VIEW = "view"
        const val MODE = "mode"
        const val QUERY_RECENT = "query.recent"
        const val QUERY_INBOX = "query.inbox"
        const val QUERY_UPCOMING = "query.upcoming"
        const val SCROLL_RECENT = "scroll.recent"
        const val SCROLL_INBOX = "scroll.inbox"
        const val SCROLL_UPCOMING = "scroll.upcoming"
        const val DRAFT = "draft"
        const val DRAFT_OPEN = "1"
        const val GROUP = "group"
        const val TYPES = "types"
        const val SOURCES = "sources"
        const val CATEGORIES = "categories"
        const val FREQUENCIES = "frequencies"
        const val EXCLUDED_GROUPS = "excludedGroups"
        const val EXCLUDED_TYPES = "excludedTypes"
        const val EXCLUDED_SOURCES = "excludedSources"
        const val EXCLUDED_CATEGORIES = "excludedCategories"
        const val EXCLUDED_FREQUENCIES = "excludedFrequencies"
        const val SERIES = "series"
        const val EXCLUDED_SERIES = "excludedSeries"
        const val CHANNEL = "channel"
        const val HIDE_FINISHED = "hideFinished"
        const val INSPECT = "inspect"
        const val SHELF = "shelf"
        const val LIMIT = "limit"
        const val KIND = "kind"
        const val KIND_STORED = "kind.stored"
        const val HIGHLIGHT = "highlight"
        const val HIGHLIGHT_WORK = "highlight.work"
        const val HIGHLIGHT_FOLLOWS = "highlight.follows"

        const val GROUP_KEY = "g:"
        const val CATEGORY_KEY = "c:"
        const val TYPE_KEY = "t:"
        const val SERIES_KEY = "s"
        const val FREQUENCY_KEY = "f:"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
