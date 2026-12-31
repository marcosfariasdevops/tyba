package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorksState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionsFactory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.library.BookFileImport
import io.gitlab.marcosfariasdev.tyba.sharedui.library.importBookFile
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentPage
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackerLinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackingUiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The dialogs and sheets of the series page that stay open across process death (a volume dialog holds a shelf's own objects, so it stays in the page). */
internal enum class SeriesDialog { FOLLOW, UNFOLLOW, LINK, EDIT, REMOVE_TRACKING, REMOVE_COPY, REMOVE_TORRENT, DOWNLOAD, COVER, SOURCES, ADD_SOURCE, SAME_WORK, LISTS }

/**
 * The page's settings (docs/ui.md): its [density], the installed extensions ([sources]), the tracked type's score [scale], the work's language pick
 * ([workLanguages], blank for the default) and the global [readingLanguages].
 */
internal data class SeriesSettings(
    val density: FeedDensity = LayoutScreen.SERIES.default,
    val sources: InstalledSources = InstalledSources(),
    val scale: ScoreScale = scoreScalePref(ContentType.VIDEO).default,
    val workLanguages: String = "",
    val readingLanguages: String = ReadingLanguagesPref.default,
)

/**
 * What the page's items and dialogs read (docs/ui.md): every item's status ([statuses]), the own covers by source and ref ([covers], an own volume's
 * among them), the trackers the user is signed in to ([trackers]) and the work's links on them ([trackerLinks]), and the groups the Follow dialog
 * offers ([grouped], loaded only while it is open), and the entries waiting in the Inbox, by item id ([pending]).
 */
internal data class SeriesItems(
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    val covers: Map<Pair<String, String>, KeptImage> = emptyMap(),
    val trackers: List<TrackerService> = emptyList(),
    val trackerLinks: Map<TrackerService, String> = emptyMap(),
    val grouped: GroupedSubscriptions? = null,
    val pending: Set<String> = emptySet(),
)

/**
 * What the series page draws (docs/ui.md). [info] is null until the series first loads; [reload] counts the loads asked for since (the section lists load again on it);
 * [hasCopy] is true for every source but a book on this device whose file is missing; [trackerLinking] is the tracker whose link dialog is open.
 */
@Immutable
internal data class SeriesUiState(
    val info: SeriesInfo? = null,
    val subscription: Subscription? = null,
    val tracked: TrackedWork? = null,
    val listNames: List<String> = emptyList(),
    val continuing: SeriesContinue? = null,
    val browsesTags: Boolean = false,
    val customCover: KeptImage? = null,
    val hasCopy: Boolean = true,
    val reload: Int = 0,
    val refreshing: Boolean = false,
    /** The rating kept from an earlier load, for the content gate while this one runs; null when none is. */
    val storedRating: ContentRating? = null,
    val dialogs: Set<SeriesDialog> = emptySet(),
    val trackerLinking: TrackerService? = null,
    val settings: SeriesSettings = SeriesSettings(),
    val items: SeriesItems = SeriesItems(),
    /** What the page of a torrent shows of it; null on any other page. */
    val torrent: TorrentPage? = null,
    /** The sources of the series' work and their entries. */
    val work: SeriesWork = SeriesWork(),
    /** The saved work that the page asks about: is it the same one? */
    val same: SameWork? = null,
    /** The saved works and the user's lists of them, for the dialog that picks this one's; null while it is closed. */
    val library: TrackingUiState? = null,
    /** The next release of a followed series; null while none is expected. */
    val next: Expected? = null,
) {
    /** The series is followed (a subscription of its kind). */
    val followed: Boolean get() = subscription?.kind == SubscriptionKind.SERIES

    fun shows(dialog: SeriesDialog): Boolean = dialog in dialogs
}

/**
 * The series page's state (docs/ui.md): the series, whether it is followed or tracked, its custom cover, what to continue with and the open dialogs, with the
 * mutations of following, tracking, covers, own volumes and the local copy. The open dialogs live in [handle], so they survive process death.
 * The shared use cases give its entries' status ([itemStatus]) and menu ([actions]), its layout, the installed extensions, the titles language's
 * changes, which load the series again, what its description's links do ([linkTrust]) and its header's title languages ([titleLanguages]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SeriesViewModel(
    private val seriesRepository: SeriesRepository,
    private val subscriptions: SubscriptionRepository,
    private val tracking: TrackingRepository,
    private val artwork: ArtworkRepository,
    private val localBooks: LocalBookRepository,
    private val downloads: DownloadManager,
    groups: GroupRepository,
    private val prefs: PrefStore,
    itemStatus: ItemStatusUseCase,
    actions: ItemActions,
    layout: LayoutDensityUseCase,
    sources: InstalledSourcesUseCase,
    titles: TitlesChangesUseCase,
    linkTrust: LinkTrustUseCase,
    titleLanguagesUseCase: TitleLanguagesUseCase,
    inbox: InboxRepository,
    private val history: HistoryRepository,
    private val channels: ChannelRepository,
    private val torrents: AddedTorrents,
    torrentLayer: Torrents,
    works: WorkRepository,
    workSources: WorkSourceRepository,
    browse: BrowseRepository,
    upcoming: UpcomingRepository,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val background: CoroutineScope,
    private val route: SeriesRoute,
    private val handle: SavedStateHandle,
    /** Where the local copy's file check runs. */
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val source = route.source
    private val seriesId = route.seriesId

    // why: docs/reader.md, a book on this device has no source to follow; its copy may be missing (never imported here, or removed)
    private val isLocal = source == LOCAL_SOURCE
    private val isTorrent = source == TORRENT_SOURCE
    private val reloads = MutableStateFlow(0)
    private val copyChanges = MutableStateFlow(0)
    private val refreshing = MutableStateFlow(false)
    private val openDialogs = handle.getMutableStateFlow(DIALOGS, emptyList<String>())
    private val linking = handle.getMutableStateFlow<String?>(LINKING, null)
    private var listWrite: Job? = null

    // why: the open work loads again on each reload, and the old text stays until the new arrives (docs/library.md)
    // why: the stored header draws the page while the source is asked (docs/library.md); only the first load, so that a reload keeps what shows, its error too
    private val info: Flow<SeriesInfo?> = reloads.withIndex().flatMapLatest { (load, _) ->
        flow<SeriesInfo?> {
            if (load == 0) seriesRepository.cachedInfo(source, seriesId)?.let { emit(it) }
            emit(seriesRepository.info(source, seriesId))
        }
    }.onStart { emit(null) }
        // why: the page and the work's sources read one load
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), replay = 1)

    /** The sources of the work, and what the page does with them. */
    val work: SeriesSources = SeriesSources(WorkKey(source, seriesId), works, workSources, seriesRepository, inbox, info.map { it?.series }, reloads, tracking.savedWorks().map { it.ratings }, viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), defaultDispatcher)

    /** The search for another source of the work; it does nothing until something is searched. */
    val sourceSearch: SearchSession by lazy { browse.searchSession(viewModelScope) }

    private val data = combine(
        info,
        subscriptions.of(source, seriesId).onStart<Subscription?> { emit(null) },
        tracking.work(source, seriesId).onStart<TrackedWork?> { emit(null) },
        tracking.listNames().onStart { emit(emptyList()) },
        work.continuing.onStart<SeriesContinue?> { emit(null) },
    ) { i, s, t, lists, c -> Data(i, s, t, lists, c) }
        // why: the page, the score scale and the language pick read one load, so a load asks the source once
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), replay = 1)

    private val extras = combine(
        flow { emit(seriesRepository.browsesTags(source)) }.onStart { emit(false) },
        artwork.customCover(source, seriesId).onStart<KeptImage?> { emit(null) },
        // why: a file check, so off the main thread
        copyChanges.map { !isLocal || withContext(defaultDispatcher) { localBooks.hasCopy(seriesId) } }.onStart { emit(true) },
        reloads,
        refreshing,
    ) { browses, cover, copy, reload, busy -> Extras(browses, cover, copy, reload, busy) }
        .combine(flow { emit(seriesRepository.storedRating(source, seriesId)) }.onStart<ContentRating?> { emit(null) }) { extras, rating -> extras.copy(rating = rating) }

    private val dialogs = combine(openDialogs, linking) { open, service ->
        Dialogs(SeriesDialog.entries.filter { it.name in open }.toSet(), TrackerService.entries.firstOrNull { it.name == service })
    }

    private val density = layout.density(LayoutScreen.SERIES)

    // why: the score scale is the tracked type's, else the series', so it follows the row and the series as they load
    private val scale: Flow<ScoreScale> = data.map { it.tracked?.type ?: it.info?.series?.type ?: ContentType.VIDEO }.distinctUntilChanged().flatMapLatest { prefs.pref(scoreScalePref(it)) }

    // why: the pick is stored under the id the source gives the series, known once it loads
    private val workLanguages: Flow<String> = data.map { it.info?.series?.id }.distinctUntilChanged().flatMapLatest { id -> id?.let { prefs.pref(workLanguagesPref(source, it)) } ?: flowOf("") }

    private val settings = combine(density, sources.sources().onStart { emit(InstalledSources()) }, scale.onStart { emit(SeriesSettings().scale) }, workLanguages, prefs.pref(ReadingLanguagesPref)) { d, s, sc, w, r ->
        SeriesSettings(d, s, sc, w, r)
    }

    private val trackers: Flow<List<TrackerService>> = combine(TrackerService.entries.map { s -> prefs.pref(trackerAccountPref(s)).map { a -> s.takeIf { a != null } } }) { it.filterNotNull() }

    private val items = combine(
        itemStatus.statuses().onStart { emit(itemStatus.statusesNow()) },
        artwork.customCovers().onStart { emit(emptyMap()) },
        trackers.onStart { emit(emptyList()) },
        tracking.links(source, seriesId).onStart { emit(emptyMap()) },
        // why: the groups are read only while the Follow dialog is open
        openDialogs.map { SeriesDialog.FOLLOW.name in it }.distinctUntilChanged().flatMapLatest { open -> if (open) groups.grouped() else flowOf(null) },
    ) { statuses, covers, signedIn, linked, grouped -> SeriesItems(statuses, covers, signedIn, linked, grouped) }
        .combine(work.pending.onStart { emit(emptySet()) }) { items, ids -> items.copy(pending = ids) }

    private val torrent: Flow<TorrentPage?> = if (isTorrent) combine(flowOf(torrentLayer.available), torrents.torrent(seriesId), prefs.pref(TorrentsOnPref), torrentLayer.access, torrents.kept(seriesId), ::TorrentPage) else flowOf(null)

    // why: read only while it is asked, and from the works as they are, so a pair that was answered elsewhere asks nothing
    private val same: Flow<SameWork?> = openDialogs.map { SeriesDialog.SAME_WORK.name in it }.distinctUntilChanged().flatMapLatest { open ->
        if (open) combine(work.same, tracking.savedWorks()) { found, saved -> found?.let { work.question(it, saved.ratings) } } else flowOf(null)
    }

    private val library: Flow<TrackingUiState?> = openDialogs.map { SeriesDialog.LISTS.name in it }.distinctUntilChanged().flatMapLatest { open ->
        if (open) combine(tracking.savedWorks(), tracking.listMarks()) { saved, marks -> TrackingUiState(saved.works, ratings = saved.ratings, marks = marks, films = saved.films) } else flowOf(null)
    }

    // why: only a followed series is forecast
    private val next: Flow<Expected?> = data.map { it.subscription?.key }.distinctUntilChanged().flatMapLatest { follow -> follow?.let(upcoming::next) ?: flowOf(null) }

    val uiState: StateFlow<SeriesUiState> = combine(data, extras, dialogs, settings, items) { d, x, o, s, i ->
        SeriesUiState(d.info, d.subscription, d.tracked, d.listNames, d.continuing, x.browsesTags, x.customCover, x.hasCopy, x.reload, x.refreshing, x.rating, o.dialogs, o.trackerLinking, s, i)
    }.combine(torrent.onStart { emit(null) }) { state, page -> state.copy(torrent = page) }
        .combine(same.onStart { emit(null) }) { state, asked -> state.copy(same = asked) }
        .combine(library.onStart { emit(null) }) { state, saved -> state.copy(library = saved) }
        // why: a follow with nothing in the feed yet has no type of its own, and the page knows what its entries are called
        .combine(next.onStart { emit(null) }) { state, expected -> state.copy(next = expected?.copy(type = expected.type ?: state.info?.series?.type)) }
        .combine(work.state) { state, work -> state.copy(work = work, refreshing = state.refreshing || work.refreshing) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SeriesUiState(settings = SeriesSettings(density = density.value), items = SeriesItems(itemStatus.statusesNow())))

    // why: one for each creator, so that a reading and its failure are still there when the page is opened again after its flows stopped
    private val channelWorks = mutableMapOf<String, ChannelWorks>()

    // why: who published the series is known once it loads
    private val worksOf: StateFlow<ChannelWorks?> = data.map { it.info?.series?.creator?.id }.distinctUntilChanged().map { id -> id?.let { channelWorks.getOrPut(it) { channels.works(viewModelScope, source, it) } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    /** How far back the channel of a series that was put together by names was read; without works for every other series. */
    val works: StateFlow<WorksState> = worksOf.flatMapLatest { it?.state ?: flowOf(WorksState()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), WorksState())

    /** Reads older messages of that channel, then the entries again. */
    fun readOlder() {
        val reading = worksOf.value?.readOlder() ?: return
        viewModelScope.launch {
            reading.join()
            seriesRepository.forgetPages(source, seriesId)
            reload()
        }
    }

    /** The stored languages the user reads, raw (comma-separated); the page resolves them against the app language. */
    val keptLanguages: StateFlow<String> = prefs.prefState(KeptLanguagesPref)

    /** The series header's title language state and events, over the session use case. */
    val titleLanguages: TitleLanguageActions = TitleLanguageActions(titleLanguagesUseCase, viewModelScope)

    /** What the entries' menus offer and do. */
    val menu: ItemMenuEvents = actions.menuEvents()

    /** What the description's links do. */
    val links: LinkEvents = linkTrust.events()

    /** What the tracker link dialog searches and stores through. */
    val trackerEvents: TrackerLinkEvents = TrackerLinkEvents(tracking::searchTracker, tracking::link, tracking::unlink)

    /** The series' sections holder, which the page makes in its own scope (it lives as long as the page shows the series). */
    val sections: SectionsFactory = SectionsFactory(seriesRepository::sections)

    init {
        // why: the open work loads again in a new titles language at once; the old text stays until the new arrives (docs/library.md)
        viewModelScope.launch { titles.changes(source).collect { if (it > 0) reload() } }
        if (isTorrent) {
            // why: a torrent that was not here can be added while its page is open
            viewModelScope.launch { combine(prefs.pref(TorrentsOnPref), torrents.torrent(seriesId).map { it != null }) { on, here -> on && here }.distinctUntilChanged().collect { if (it) torrents.search(seriesId) } }
            viewModelScope.launch { torrents.torrent(seriesId).map { it?.content != null }.distinctUntilChanged().drop(1).collect { reload() } }
        }
    }

    /** Loads the series again, keeping what shows until the new arrives. */
    fun reload() {
        reloads.update { it + 1 }
    }

    /** What Continue opens where the page does not know it ([SeriesContinue.known]); null when nothing follows the entry finished last. Source errors propagate. */
    suspend fun entryToContinue(): PlayItem? = work.entryToContinue()

    /** A pull to refresh or a changed language: loads again with the loading bar on until [settled]. */
    fun refresh() {
        refreshing.value = true
        reload()
    }

    /** The lists finished loading again. */
    fun settled() {
        refreshing.value = false
    }

    /** A book file was imported for this book: its copy is checked again and the page loads again. */
    fun bookImported() {
        copyChanges.update { it + 1 }
        reload()
    }

    fun show(dialog: SeriesDialog) {
        openDialogs.update { open -> if (dialog.name in open) open else ArrayList(open + dialog.name) }
    }

    fun hide(dialog: SeriesDialog) {
        // why: an ArrayList, the list type a saved state takes on every platform
        openDialogs.update { open -> ArrayList(open - dialog.name) }
    }

    fun linkTracker(service: TrackerService?) {
        linking.value = service?.name
    }

    /** Stores the layout the View button picked. */
    fun setDensity(d: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.SERIES.pref, d) }
    }

    /** Turns SFW mode off, the way out of a section it emptied. */
    fun sfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** How the followed series notifies. */
    fun setNotify(mode: NotifyMode) {
        val sub = uiState.value.subscription ?: return
        viewModelScope.launch { subscriptions.setNotify(sub, mode) }
    }

    /** Shows or hides the followed series' pending entries in the Inbox. */
    fun setShowInInbox(shown: Boolean) {
        val sub = uiState.value.subscription ?: return
        viewModelScope.launch { subscriptions.setShowInInbox(sub, shown) }
    }

    /** Saves [tags] as the languages of [series]' entries (empty for the default) and loads the entries again. */
    fun pickLanguages(series: Series, tags: List<String>) {
        viewModelScope.launch {
            seriesRepository.pickWorkLanguages(source, series.id, tags)
            refresh()
        }
    }

    /** Makes [image] the series' own cover; throws CoverRejected when it cannot be one. */
    suspend fun setCover(image: ByteArray) = artwork.setCustomCover(source, seriesId, image)

    /** Makes [image] the own cover of [refId] on [source] (an own volume's); throws CoverRejected when it cannot be one. */
    suspend fun setOwnCover(source: String, refId: String, image: ByteArray) = artwork.setCustomCover(source, refId, image)

    /** Every entry of the series titled [title], with whether each is read and downloaded, for the download picker; of a work of several sources once each, from the source it opens. */
    suspend fun seriesChapters(title: String): List<SeriesChapter> {
        val listing = uiState.value.work.listing ?: return downloads.seriesChapters(source, seriesId, title)
        val statuses = uiState.value.items.statuses
        return listing.entries.mapNotNull { copies ->
            val known = copies.map { statuses.status(it.source, it.itemId) }
            copies.firstOrNull { it.unavailable == null }?.let { play -> SeriesChapter(play, known.any { it.watched }, known.any { it.downloaded }) }
        }
    }

    /** Queues [group], what the shelf lists of one group, each entry once, only from the source [picked] when there is one; the number queued. */
    suspend fun downloadGroup(group: List<PlayItem>, picked: WorkKey?): Int {
        val listing = uiState.value.work.listing
        val plays = if (listing == null) group else group.filter { picked == null || listing.sourceOf(it.itemId) == picked }.distinctBy { play -> play.entry?.let { e -> e.number?.let { e.sectionId to it } } ?: play.itemId }.mapNotNull { listing.play(it.itemId) }
        return downloadChapters(plays.map { SeriesChapter(it, read = false, downloaded = false) })
    }

    /** Queues [chapters] for download; the number queued, 0 when every one was there already. */
    suspend fun downloadChapters(chapters: List<SeriesChapter>): Int = downloads.downloadChapters(chapters)

    /**
     * Marks the picked [entries] finished, or not, together: finished, each in the release its row opens unless it is finished in another already; not
     * finished, in every release that was ([EntryTranslations.toMark]).
     */
    fun mark(entries: List<EntryTranslations>, finished: Boolean) {
        val statuses = uiState.value.items.statuses
        val done = { play: PlayItem -> statuses.status(play.source, play.itemId).watched }
        val changed = entries.flatMap { e -> e.toMark(finished) { done(work.play(it)) } }.map(work::play)
        // why: a large selection takes a while, and leaving the page meanwhile must not cut it short
        background.launch { if (finished) history.markWatched(changed) else changed.groupBy({ it.source }, { it.itemId }).forEach { (source, ids) -> history.markUnwatched(source, ids) } }
    }

    /** Marks [item] finished, or not (a book on this device, which has no row of its own to do it from). */
    fun mark(item: PlayItem, finished: Boolean) {
        background.launch { if (finished) history.markWatched(item) else history.markUnwatched(item.source, item.itemId) }
    }

    /** Queues the picked [entries], each in the release its row opens; one already downloaded or that cannot be opened is left out. Returns how many were queued. */
    suspend fun download(entries: List<EntryTranslations>): Int {
        val statuses = uiState.value.items.statuses
        return downloadChapters(entries.map { work.play(it.shown) }.filter { it.unavailable == null && !statuses.status(it.source, it.itemId).downloaded }.map { SeriesChapter(it, read = false, downloaded = false) })
    }

    /** Imports a book file the page picked (a book on this device whose copy is missing, or another one). */
    suspend fun importBook(bytes: ByteArray, fileName: String?): BookFileImport = importBookFile(localBooks, bytes, fileName)

    /** Follows [series] into the groups [groupIds] and the new groups [names]; it does not save it in the library. */
    suspend fun follow(series: Series, groupIds: Set<Long>, names: List<String>) {
        seriesRepository.followSeries(source, series, groupIds, names, awaitFetch = false)
        // why: a saved work was asked about when it was saved
        viewModelScope.launch { if (!isSaved()) askIfSame() }
    }

    private suspend fun isSaved() = tracking.work(source, seriesId).first() != null

    /** Asks whether what was just saved or followed is a work the library has already (ADR 0030). It is kept first, so leaving the question loses nothing. */
    private suspend fun askIfSame() {
        if (work.same.first() != null) show(SeriesDialog.SAME_WORK)
    }

    /** The answer to [same]: one work ([join]), or two that are never asked about again. */
    fun answer(same: SameWork, join: Boolean) {
        hide(SeriesDialog.SAME_WORK)
        // why: an answer holds even when the page is left at once
        background.launch { if (join) work.join(same.suggestion) else work.keepSeparate(same.suggestion) }
    }

    /** Stops following; a work saved in the library stays there. */
    fun unfollow() {
        viewModelScope.launch { subscriptions.remove(source, seriesId) }
    }

    /** A blank row for [series] to start tracking from. */
    fun newWork(series: Series): TrackedWork = tracking.newWork(source, series)

    /** Saves the work in the library as [row]. It follows nothing: that is [follow]'s. */
    fun save(row: TrackedWork) {
        viewModelScope.launch {
            val added = !isSaved()
            tracking.save(row)
            if (added) askIfSame()
        }
    }

    /** Puts [row] in the user's list [list] or takes it out; a work not in the library yet is saved there as [row]. */
    fun setInList(row: TrackedWork, list: String, inList: Boolean) = writeList(row, inList) { list }

    /** Makes the list [name], unless it is there, and puts [row] in it, as [setInList] does. */
    fun addToNewList(row: TrackedWork, name: String) = writeList(row, inList = true) { tracking.createList(name) }

    /** Writes in the order asked, noting a work that the lists dialog saved, which [closeLists] asks about. */
    private fun writeList(row: TrackedWork, inList: Boolean, list: suspend () -> String) {
        val before = listWrite
        listWrite = viewModelScope.launch {
            before?.join()
            val added = inList && !isSaved()
            tracking.setInList(row, list(), inList)
            if (added) handle[ASK_AFTER_LISTS] = true
        }
    }

    /** Closes the lists dialog, then asks once whether a work it saved is one the library has already. */
    fun closeLists() {
        hide(SeriesDialog.LISTS)
        viewModelScope.launch {
            // why: the dialog can be closed before its last tick is stored
            listWrite?.join()
            if (handle.remove<Boolean>(ASK_AFTER_LISTS) == true) askIfSame()
        }
    }

    /** Takes the work out of the library; it stays followed when it was. */
    fun removeTracking() {
        hide(SeriesDialog.EDIT)
        viewModelScope.launch { tracking.untrack(source, seriesId) }
    }

    /** Removes the book's copy on this device and checks the page again. */
    fun removeCopy() {
        viewModelScope.launch {
            localBooks.removeCopy(seriesId)
            bookImported()
        }
    }

    /** Asks again for the torrent's list of files. */
    fun lookAgain() {
        viewModelScope.launch { torrents.search(seriesId) }
    }

    /** Adds the torrent from the link that the history or the library keeps of it. */
    fun addKept() {
        val link = uiState.value.torrent?.kept ?: return
        viewModelScope.launch { torrents.add(link) }
    }

    /** Forgets the torrent, then tells [done]. */
    fun removeTorrent(done: () -> Unit) {
        viewModelScope.launch {
            torrents.remove(seriesId)
            done()
        }
    }

    fun resetCover() {
        viewModelScope.launch { artwork.resetCustomCover(source, seriesId) }
    }

    fun deleteVolume(volumeId: String) {
        viewModelScope.launch { seriesRepository.deleteCustomVolume(source, seriesId, volumeId) }
    }

    /** Adds an own volume holding [itemIds] and tells [made] its id. */
    fun addVolume(name: String, from: Double?, to: Double?, itemIds: List<String>, made: (String) -> Unit) {
        viewModelScope.launch { made(work.entries.addCustomVolume(source, seriesId, name, from, to, itemIds).id) }
    }

    fun updateVolume(volume: CustomVolume) {
        viewModelScope.launch { work.entries.updateCustomVolume(volume) }
    }

    fun moveToVolume(volumeId: String, itemIds: List<String>) {
        viewModelScope.launch { work.entries.moveToCustomVolume(source, seriesId, volumeId, itemIds) }
    }

    /** Groups the entries in blocks of [size]; null goes back to the source's own sections. */
    fun group(size: Int?, overSource: Boolean) {
        viewModelScope.launch { if (size == null) seriesRepository.clearGrouping(source, seriesId) else seriesRepository.setGrouping(source, seriesId, size, overSource) }
    }

    /** Deletes the own volumes for groups of [size], or for the source's own sections when null. */
    fun replaceVolumes(size: Int?, overSource: Boolean) {
        viewModelScope.launch { seriesRepository.replaceCustomVolumes(source, seriesId, size, overSource) }
    }

    fun restoreVolumes() {
        viewModelScope.launch { seriesRepository.clearCustomVolumes(source, seriesId) }
    }

    /** The volume dialogs' changes. */
    val volumeEvents: VolumeEvents = VolumeEvents(::addVolume, ::updateVolume, ::moveToVolume, ::group, ::replaceVolumes, ::restoreVolumes)

    private data class Data(val info: SeriesInfo?, val subscription: Subscription?, val tracked: TrackedWork?, val listNames: List<String>, val continuing: SeriesContinue?)

    private data class Extras(val browsesTags: Boolean, val customCover: KeptImage?, val hasCopy: Boolean, val reload: Int, val refreshing: Boolean, val rating: ContentRating? = null)

    private data class Dialogs(val dialogs: Set<SeriesDialog>, val trackerLinking: TrackerService?)

    private companion object {
        const val DIALOGS = "dialogs"
        const val LINKING = "trackerLinking"
        const val ASK_AFTER_LISTS = "askAfterLists"

        // why: the page keeps loading through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
