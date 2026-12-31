package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionsFactory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelItem
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.PlaylistArt
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.channelItems
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.playlistArt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** The tab of Recent, the first one; a member's tab is its key. */
const val RECENT_TAB = "recent"

/** A member's tab: its key's source, kind and ref. */
val MemberView.tabKey: String get() = key.source + "/" + key.kind + "/" + key.refId

/**
 * The open member tab's own page, for [key]: its channel's header ([channel], null until it loads), with the stored items ([local]) of a channel
 * whose source lists no uploads of its own and what the gate hides of them ([hiddenBy]); or its series ([series], null until it loads).
 */
class MemberContent(
    val key: MemberKey,
    val channel: ChannelInfo? = null,
    val local: List<ChannelItem>? = null,
    val hiddenBy: HiddenBy? = null,
    val series: SeriesInfo? = null,
)

/**
 * What the page's items read (docs/ui.md): the layout of its grids ([density]), the installed extensions ([sources]), every item's status
 * ([statuses]), the own covers by source and ref ([covers], a series member's own volumes among them), and the open member's own page ([member]).
 */
class MediaLinkItems(
    val density: FeedDensity = LayoutScreen.CHANNEL.default,
    val sources: InstalledSources = InstalledSources(),
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    val covers: Map<Pair<String, String>, KeptImage> = emptyMap(),
    val member: MemberContent? = null,
)

/**
 * What a media link's page draws (ADR 0006, docs/ui.md). [loading] until the first answer, then [page] is null once the link is gone; [watchedMillis] is the
 * total watch time; [progress] is the history of each Continue item, by "source/itemId"; [reload] counts refreshes, so a member's own page is fetched again;
 * [error] is the text of the last failed action. [ratingPending]: the open member is a series whose own rating is not known until its header loads.
 */
@Immutable
data class MediaLinkUiState(
    val loading: Boolean = true,
    val page: MediaLinkPage? = null,
    val watchedMillis: Long = 0,
    val progress: Map<String, HistoryEntry> = emptyMap(),
    val tabKey: String = RECENT_TAB,
    val renaming: Boolean = false,
    val editing: Boolean = false,
    val addingMember: Boolean = false,
    val refreshing: Boolean = false,
    val reload: Int = 0,
    val error: String? = null,
    val ratingPending: Boolean = false,
) {
    /** The link has been removed (its last-but-one member was unlinked), so the page has nothing left to show. */
    val gone: Boolean get() = !loading && page == null
}

/**
 * A media link's page state over the repositories (ADR 0006): the page and its watch time, the open tab, the open dialogs and the actions on the link and
 * its members. The link is [route]'s, a Koin parameter ([mediaLinkParameters]); the tab and the open dialogs live in [handle], so they survive process death. The open member's
 * own page comes from [channels] or [series]; the shared use cases give the items' status ([itemStatus]) and menu ([actions]), the layout, the installed
 * extensions, the content gate and what a post's links do ([linkTrust]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaLinkViewModel(
    private val mediaLinks: MediaLinkRepository,
    history: HistoryRepository,
    private val series: SeriesRepository,
    private val feed: FeedRepository,
    private val channels: ChannelRepository,
    playlists: PlaylistRepository,
    private val artwork: ArtworkRepository,
    private val prefs: PrefStore,
    itemStatus: ItemStatusUseCase,
    actions: ItemActions,
    layout: LayoutDensityUseCase,
    sources: InstalledSourcesUseCase,
    private val gate: ContentGateUseCase,
    linkTrust: LinkTrustUseCase,
    route: MediaLinkRoute,
    handle: SavedStateHandle,
) : ViewModel() {
    private val id = route.id

    /** What narrows Recent by media and source. */
    val filters = FacetFilters(handle)

    private val tab = handle.getMutableStateFlow(TAB, RECENT_TAB)
    private val renaming = handle.getMutableStateFlow(RENAMING, false)
    private val editing = handle.getMutableStateFlow(EDITING, false)
    private val addingMember = handle.getMutableStateFlow(ADDING, false)
    private val refreshing = MutableStateFlow(false)
    private val reload = MutableStateFlow(0)
    private val error = MutableStateFlow<String?>(null)
    private val attempts = MutableStateFlow(0)

    // why: the page reads a series' stored rating only when something else changes it, so what a series' tab loads is kept here; null once it loaded with none
    private val ratings = MutableStateFlow<Map<MemberKey, ContentRating?>>(emptyMap())

    // why: one collection of the page, which fetches the unfollowed members, with the history of its Continue items riding on each answer
    private val loaded: Flow<Pair<MediaLinkPage?, Map<String, HistoryEntry>>> = mediaLinks.mediaLinkPage(id, attempts.drop(1)).flatMapLatest { p ->
        progressOf(p?.continues.orEmpty()).onStart { emit(emptyMap()) }.map { p to it }
    }

    private val watched: Flow<Long> = history.mediaLinkTotals(id).map { it.watchedMillis }.onStart { emit(0L) }

    private val data = combine(loaded, watched, ratings) { (p, pr), w, r -> Data(p?.rated(r), w, pr, r.keys) }

    private val shown = combine(tab, renaming, editing, addingMember) { t, r, e, a -> Shown(t, r, e, a) }

    private val work = combine(refreshing, reload, error) { busy, n, e -> Work(busy, n, e) }

    val uiState: StateFlow<MediaLinkUiState> = combine(data, shown, work) { d, s, k ->
        MediaLinkUiState(false, d.page, d.watchedMillis, d.progress, s.tab, s.renaming, s.editing, s.addingMember, k.refreshing, k.reload, k.error, d.awaitsRating(s.tab))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), MediaLinkUiState())

    // why: read from the page's state, so the page, which fetches the unfollowed members, is still collected once
    private val openMember: Flow<MemberView?> = uiState
        .map { s -> s.page?.members?.firstOrNull { it.view.tabKey == s.tabKey }?.view?.takeIf { !it.key.isReference && it.key.kind in OWN_PAGES } }
        .distinctUntilChanged { a, b -> a?.key == b?.key }

    // why: only the open member's own page is fetched, when its tab is first opened, and again on each refresh
    private val member: Flow<MemberContent?> = openMember.flatMapLatest { v ->
        when {
            v == null -> flowOf(null)
            v.key.kind == SubscriptionKind.CHANNEL -> channelOf(v)
            else -> seriesOf(v.key)
        }
    }

    private val density = layout.density(LayoutScreen.CHANNEL)

    val items: StateFlow<MediaLinkItems> = combine(
        density,
        sources.sources().onStart { emit(InstalledSources()) },
        itemStatus.statuses().onStart { emit(itemStatus.statusesNow()) },
        artwork.customCovers().onStart { emit(emptyMap()) },
        member.onStart { emit(null) },
    ) { d, s, statuses, covers, m -> MediaLinkItems(d, s, statuses, covers, m) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), MediaLinkItems(density.value, statuses = itemStatus.statusesNow()))

    /** What the items' menus offer and do. */
    val menu: ItemMenuEvents = actions.menuEvents()

    /** What a channel member's posts' links do. */
    val links: LinkEvents = linkTrust.events()

    /** A channel member's playlist mosaics. */
    val playlistArt: PlaylistArt = playlists.playlistArt()

    /** Makes a channel member's paged tabs in the page's scope (they live as long as its tab is open). */
    val tabs: (CoroutineScope, String, String) -> ChannelTabs = channels::tabs

    /** Makes a series member's sections holder in the page's scope (it lives as long as its tab is open). */
    val sections: SectionsFactory = SectionsFactory(series::sections)

    private fun channelOf(v: MemberView): Flow<MemberContent> {
        val k = v.key
        val info: Flow<ChannelInfo?> = reload.flatMapLatest {
            flow {
                emit(channels.cachedInfo(k.source, k.refId))
                emit(channels.info(k.source, k.refId, v.name))
            }
        }
        return info.flatMapLatest { i ->
            if (i.uploads != ChannelUploads.LOCAL) {
                flowOf(MemberContent(k, channel = i))
            } else {
                combine(channels.channelItems(k.source, k.refId), gate.hiddenBy(StoredList.ChannelItems(k.source, k.refId))) { local, hidden -> MemberContent(k, i, local, hidden) }
                    .onStart { emit(MemberContent(k, channel = i)) }
            }
        }
    }

    // why: a refresh keeps the series shown until the new one arrives
    private fun seriesOf(k: MemberKey): Flow<MemberContent> = reload.withIndex().flatMapLatest { (load, _) ->
        flow {
            // why: the stored header draws the tab while the source is asked, as on the series page
            if (load == 0) series.cachedInfo(k.source, k.refId)?.let { emit(MemberContent(k, series = it)) }
            val info = series.info(k.source, k.refId)
            // why: a load that failed with nothing stored says nothing of the rating, so the one known before it stays
            ratings.update { it + (k to (info.series.contentRating ?: it[k].takeIf { info.error != null })) }
            emit(MemberContent(k, series = info))
        }
    }.onStart { emit(MemberContent(k)) }

    // why: the loaded and the stored rating may each be the older one, and the laxer of the two would show what the other masks
    private fun MediaLinkPage.rated(loaded: Map<MemberKey, ContentRating?>): MediaLinkPage = copy(members = members.map { m -> m.copy(rating = listOfNotNull(m.rating, loaded[m.view.key]).maxOrNull()) })

    private fun progressOf(continues: List<MemberContinue>): Flow<Map<String, HistoryEntry>> = if (continues.isEmpty()) {
        flowOf(emptyMap())
    } else {
        combine(
            continues.map { c ->
                val itemId = c.next.item.itemId
                series.progress(c.key.source, listOf(itemId)).map { rows -> rows[itemId]?.let { (c.key.source + "/" + itemId) to it } }
            },
        ) { rows -> rows.filterNotNull().toMap() }
    }

    fun selectTab(key: String) {
        tab.value = key
    }

    fun showRename(show: Boolean) {
        renaming.value = show
    }

    fun showEditMembers(show: Boolean) {
        error.value = null
        editing.value = show
    }

    fun showAddMember(show: Boolean) {
        addingMember.value = show
    }

    /** Fetches every followed member again, the unfollowed ones that failed, and the open member's own page. */
    fun refresh() {
        reload.value += 1
        attempts.value += 1
        if (refreshing.value) return
        val members = uiState.value.page?.link?.followed.orEmpty()
        refreshing.value = true
        viewModelScope.launch {
            try {
                refreshMembers(members)
            } finally {
                refreshing.value = false
            }
        }
    }

    // why: one source's channels one after another, and the RSS feeds of one host too, so neither gets more calls at once than one by one
    private suspend fun refreshMembers(members: List<Subscription>) = coroutineScope {
        val slots = Semaphore(MEMBERS_AT_ONCE)
        members.groupBy { it.source to if (it.source == RSS_SOURCE) feedHost(it.creatorId) else "" }.values.forEach { inTurn ->
            launch {
                for (member in inTurn) {
                    slots.withPermit {
                        runCatchingExceptions { feed.refreshSubscription(member.source, member.creatorId) }.onFailure { e ->
                            // why: a member that fails to refresh shows on its own tab, so the failure is only logged here
                            println("(tyba.medialink) refresh failed: ${e.errorText()}")
                        }
                    }
                }
            }
        }
    }

    /** Stores the layout the View button picked. */
    fun setDensity(d: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.CHANNEL.pref, d) }
    }

    /** Turns SFW mode off, the way out of a tab it emptied. */
    fun sfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** What series member [key]'s Continue opens, however far it is; null when nothing follows the entry finished last, or its source fails. */
    suspend fun entryToContinue(key: MemberKey): PlayItem? = runCatchingExceptions { series.entryToContinue(key.source, key.refId) }
        .onFailure { println("(tyba.medialink) continue on ${key.source} failed: ${it.errorText()}") }
        .getOrNull()

    /** Makes [image] the own cover of [refId] on [source] (a series member's own volume's); throws CoverRejected when it cannot be one. */
    suspend fun setOwnCover(source: String, refId: String, image: ByteArray) = artwork.setCustomCover(source, refId, image)

    fun rename(name: String) = act { mediaLinks.renameMediaLink(id, name) }

    fun setAvatar(key: MemberKey) = act { mediaLinks.setMediaLinkAvatar(id, key) }

    fun setPreferredSource(source: String?) = act { mediaLinks.setPreferredSource(id, source) }

    /** Stores [order] as the members' order. */
    fun reorder(order: List<MemberKey>) = act { order.forEachIndexed { i, key -> mediaLinks.moveMember(id, key, i) } }

    fun follow(key: MemberKey) = act { mediaLinks.followMember(id, key) }

    fun unfollow(key: MemberKey) = act { mediaLinks.unfollowMember(id, key) }

    /** Takes [key] out of the link, which removes the link once one member is left. */
    fun unlink(key: MemberKey) = act { mediaLinks.removeFromMediaLink(id, key) }

    private fun act(block: suspend () -> Unit) {
        error.value = null
        viewModelScope.launch {
            runCatchingExceptions {
                block()
            }.onFailure { e ->
                // why: a failed action is shown in Edit members, never fatal
                error.value = e.errorText()
            }
        }
    }

    private class Data(val page: MediaLinkPage?, val watchedMillis: Long, val progress: Map<String, HistoryEntry>, val rated: Set<MemberKey>) {
        /** Whether member tab [tab] is a series with no stored rating whose header has not loaded yet. */
        fun awaitsRating(tab: String): Boolean {
            val m = page?.members?.firstOrNull { it.view.tabKey == tab } ?: return false
            return m.rating == null && m.view.key.kind == SubscriptionKind.SERIES && !m.view.key.isReference && m.view.key !in rated
        }
    }

    private data class Shown(val tab: String, val renaming: Boolean, val editing: Boolean, val addingMember: Boolean)

    private data class Work(val refreshing: Boolean, val reload: Int, val error: String?)

    private companion object {
        const val TAB = "tab"
        const val RENAMING = "renaming"
        const val EDITING = "editing"
        const val ADDING = "adding"

        // why: a reference member lists nothing of its own, and only channels and series have their own page
        val OWN_PAGES = setOf(SubscriptionKind.CHANNEL, SubscriptionKind.SERIES)

        // why: the page keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a round starts with this many feeds at once, and no more large ones are ever in memory (FEEDS_LEAST, LARGE_AT_ONCE)
        const val MEMBERS_AT_ONCE = 4
    }
}
