package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelAds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What a channel page draws outside its tabs (docs/ui.md). [info] is the cached header until the fresh one arrives, null before either; [subscription] is null when not
 * followed; [canHide] and [hidden] pick the Hide or Unhide button; [confirmUnsub], [subscribing] and [linking] are the open dialogs.
 */
@Immutable
data class ChannelUiState(
    val info: ChannelInfo? = null,
    val subscription: Subscription? = null,
    val linkedIn: MediaLinkView? = null,
    val canHide: Boolean = false,
    val hidden: Boolean = false,
    val refreshingLocal: Boolean = false,
    val confirmUnsub: Boolean = false,
    val subscribing: Boolean = false,
    val linking: Boolean = false,
    /** The stored feed items of a channel whose source lists no uploads of its own; null for one that does, and until they load. */
    val local: List<ChannelItem>? = null,
    /** Why the gate emptied [local], or null. */
    val hiddenBy: HiddenBy? = null,
    /** The user's groups, read only while the Subscribe dialog is open. */
    val grouped: GroupedSubscriptions? = null,
    val density: FeedDensity = LayoutScreen.CHANNEL.default,
    val sources: InstalledSources = InstalledSources(),
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    /** The user's groups that hold the channel, in their order; empty while it is not followed. */
    val memberOf: List<Group> = emptyList(),
    /** Whether new uploads notify at all, and for which channels unless their own bell says otherwise. */
    val newUploads: Boolean = false,
    val notifyFor: NotifyFor = NotifyForPref.default,
    /** The next upload of a followed channel; null while none is expected. */
    val next: Expected? = null,
)

/**
 * A channel page's header, subscription and dialogs (docs/ui.md), for the channel [route] names, which its destination passes as a Koin parameter
 * ([channelParameters]). The open dialogs and the search live in [handle], so they survive process death. The uploads tabs are not here: a media link's channel tab shares them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChannelViewModel(
    private val subscriptions: SubscriptionRepository,
    private val channels: ChannelRepository,
    mediaLinks: MediaLinkRepository,
    private val feed: FeedRepository,
    private val prefs: PrefStore,
    groups: GroupRepository,
    playlists: PlaylistRepository,
    status: ItemStatusUseCase,
    itemActions: ItemActions,
    linkTrust: LinkTrustUseCase,
    private val gate: ContentGateUseCase,
    titles: TitlesChangesUseCase,
    layout: LayoutDensityUseCase,
    installedSources: InstalledSourcesUseCase,
    upcoming: UpcomingRepository,
    route: ChannelRoute,
    handle: SavedStateHandle,
) : ViewModel() {
    private val source: String = route.source
    private val creatorId: String = route.creatorId
    private val name: String? = route.name
    private val key = SubKey(source, creatorId)

    private val info = MutableStateFlow<ChannelInfo?>(null)
    private val refreshing = MutableStateFlow(false)
    private val confirmUnsub = handle.getMutableStateFlow(CONFIRM_UNSUB, false)
    private val subscribing = handle.getMutableStateFlow(SUBSCRIBING, false)
    private val linking = handle.getMutableStateFlow(LINKING, false)
    private var loading: Job? = null

    private val hiding = combine(channels.canHide(source, creatorId), prefs.pref(HiddenChannelsPref).map { l -> l.any { it.key == key } }) { can, hidden -> can to hidden }

    private val dialogs = combine(refreshing, confirmUnsub, subscribing, linking) { r, c, s, l -> Dialogs(r, c, s, l) }

    private val subscription = subscriptions.of(source, creatorId)

    // why: only a followed channel is in a group, and the rest of the page does not wait for them
    private val memberOf = subscription.map { it != null }.distinctUntilChanged()
        .flatMapLatest { followed -> if (followed) groups.bySubscription().map { it[key].orEmpty() } else flowOf(emptyList()) }.onStart { emit(emptyList()) }

    private val head = combine(info, subscription, mediaLinks.mediaLinks().map { it.of(key).firstOrNull() }, memberOf) { i, sub, link, g -> Head(i, sub, link, g) }

    // why: a channel whose source lists no uploads shows the stored feed, which loads once the header says so
    private val local = info.flatMapLatest { i -> if (i.uploads == ChannelUploads.LOCAL) channels.channelItems(source, creatorId) else flowOf(null) }

    private val hiddenBy = info.flatMapLatest { i -> if (i.uploads == ChannelUploads.LOCAL) gate.hiddenBy(StoredList.ChannelItems(source, creatorId)) else flowOf(null) }

    // why: the groups are read only while the Subscribe dialog is open
    private val grouped = subscribing.flatMapLatest { open -> if (open) groups.grouped() else flowOf(null) }

    private val density = layout.density(LayoutScreen.CHANNEL)

    private val items = combine(local, hiddenBy, grouped, status.statuses()) { l, h, g, s -> Items(l, h, g, s) }

    private val shown = combine(density, installedSources.sources(), items, prefs.pref(NewUploadsPref), prefs.pref(NotifyForPref)) { d, sources, i, uploads, notifyFor -> Shown(d, sources, i, uploads, notifyFor) }

    // why: only a followed channel is forecast
    private val next: Flow<Expected?> = subscription.map { it != null }.distinctUntilChanged().flatMapLatest { followed -> if (followed) upcoming.next(key) else flowOf(null) }.onStart { emit(null) }

    val uiState: StateFlow<ChannelUiState> = combine(head, hiding, dialogs, shown) { h, (can, hidden), d, shown ->
        ChannelUiState(
            h.info, h.subscription, h.linkedIn, can, hidden, d.refreshing, d.confirmUnsub, d.subscribing, d.linking,
            shown.items.local, shown.items.hiddenBy, shown.items.grouped, shown.density, shown.sources, shown.items.statuses,
            h.memberOf, shown.newUploads, shown.notifyFor,
        )
    }.combine(next) { state, expected -> state.copy(next = expected) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), ChannelUiState(density = density.value, statuses = status.statusesNow()))

    /** The uploads tabs' holder (`ChannelRepository.tabs`), living as long as this page's state. */
    val holder: ChannelTabs = channels.tabs(viewModelScope, source, creatorId)

    /** The channel's pictures, videos, sounds and files, where [ChannelInfo.media] says that its source lists them. */
    val media: ChannelMedia = channels.media(viewModelScope, source, creatorId)

    /** The series found among what the channel published, where its source puts them together by their names. */
    val works: ChannelWorks = channels.works(viewModelScope, source, creatorId)

    /** The ad at the end of its lists, where its source has any. */
    val ads: ChannelAds = channels.ads(viewModelScope, source, creatorId)

    private val queryFlow = handle.getMutableStateFlow<String?>(QUERY, null)

    /** What the open tab's loaded rows are searched for; null while there is no search. */
    // why: Compose state and not the flow, or a field over it loses the letters typed before its value comes back
    var query: String? by mutableStateOf(queryFlow.value)
        private set

    /** What the item menu does on the channel's items and posts. */
    val menu: ItemMenuEvents = itemActions.menuEvents()

    /** What a tappable link in the description or a post does. */
    val links: LinkEvents = linkTrust.events()

    /** The mosaics of the channel's remote playlists. */
    val playlistArt: PlaylistArt = playlists.playlistArt()

    init {
        reload()
        // why: the page goes on by itself once the account and the choice are there, and says so when they go
        viewModelScope.launch {
            channels.lacks(source, creatorId).drop(1).collect {
                reload()
                val shown = media.state.value
                if (shown.posts != null || shown.error != null) media.refresh()
            }
        }
        // why: the open channel loads again in a new titles language at once; the old text stays until the new arrives (docs/library.md)
        viewModelScope.launch {
            titles.changes(source).collect { changed ->
                if (changed == 0) return@collect
                reload()
                if (info.value.uploads == ChannelUploads.REMOTE) holder.refresh()
            }
        }
    }

    /** Loads the header: the cached one at once, the source's once it answers. Again when the titles language changes (docs/library.md). */
    fun reload() {
        loading?.cancel()
        loading = viewModelScope.launch {
            info.value = channels.cachedInfo(source, creatorId)
            info.value = channels.info(source, creatorId, name)
        }
    }

    /** Refreshes the subscription of a channel that shows the stored feed. */
    fun refreshLocal() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                feed.refreshSubscription(source, creatorId)
            } finally {
                refreshing.value = false
            }
        }
    }

    fun askUnsubscribe(ask: Boolean) {
        confirmUnsub.value = ask
    }

    fun unsubscribe() {
        confirmUnsub.value = false
        viewModelScope.launch { subscriptions.remove(source, creatorId) }
    }

    fun showSubscribe(show: Boolean) {
        subscribing.value = show
    }

    /** Searches what the open tab has loaded for [text], asking the source nothing; null ends the search. */
    fun search(text: String?) {
        query = text
        queryFlow.value = text
    }

    fun showLinking(show: Boolean) {
        linking.value = show
    }

    /** Subscribes to the channel under [creator]'s name and avatar, in the groups [ticked] and the new groups [pending]. */
    suspend fun subscribe(creator: CreatorRef, ticked: Set<Long>, pending: List<String>) {
        subscriptions.subscribe(source, creator, ticked, pending, awaitFetch = false)
    }

    /** Stores [mode] as when [sub]'s new uploads notify. */
    fun setNotify(sub: Subscription, mode: NotifyMode) {
        viewModelScope.launch { subscriptions.setNotify(sub, mode) }
    }

    /** Shows or hides [sub]'s pending entries in the Inbox. */
    fun setShowInInbox(sub: Subscription, shown: Boolean) {
        viewModelScope.launch { subscriptions.setShowInInbox(sub, shown) }
    }

    /** Stores the View button's pick as the channel page's layout. */
    fun setDensity(density: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.CHANNEL.pref, density) }
    }

    /** Turns SFW mode on or off; the gate's empty state turns it off. */
    fun setSfw(on: Boolean) {
        viewModelScope.launch { prefs.set(SfwModePref, on) }
    }

    fun hide(channelName: String) {
        viewModelScope.launch { channels.hide(HiddenChannel(source, creatorId, channelName)) }
    }

    fun unhide() {
        viewModelScope.launch { channels.unhide(key) }
    }

    private class Head(val info: ChannelInfo?, val subscription: Subscription?, val linkedIn: MediaLinkView?, val memberOf: List<Group>)

    private class Items(val local: List<ChannelItem>?, val hiddenBy: HiddenBy?, val grouped: GroupedSubscriptions?, val statuses: ItemStatuses)

    private class Shown(val density: FeedDensity, val sources: InstalledSources, val items: Items, val newUploads: Boolean, val notifyFor: NotifyFor)

    private class Dialogs(val refreshing: Boolean, val confirmUnsub: Boolean, val subscribing: Boolean, val linking: Boolean)

    private companion object {
        const val CONFIRM_UNSUB = "confirmUnsub"
        const val SUBSCRIBING = "subscribing"
        const val LINKING = "linking"
        const val QUERY = "query"

        // why: the page keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
