package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A part of Telegram's page in Library: [ALL] is the page it opens on, and each of the others a chip and, but for [DOWNLOADED], a shelf there. */
internal enum class TelegramPart(val family: FeedKind? = null) {
    ALL,
    CHANNELS,
    VIDEOS(FeedKind.VIDEOS),
    MUSIC(FeedKind.MUSIC),
    COMICS(FeedKind.COMICS),
    BOOKS(FeedKind.BOOKS),
    DOWNLOADED,
    ;

    /** Whether something of [type] stands in this part: a book to listen to is one of the books. */
    fun holds(type: ContentType): Boolean = family != null && (type.feedKind().let { if (it == FeedKind.AUDIOBOOKS) FeedKind.BOOKS else it }) == family
}

/** The channels chosen in Telegram, null until they load, with their [follows] by id and what is [news] in them. [connected] is false with no account on this device. */
@Immutable
internal data class TelegramShelf(val connected: Boolean, val channels: List<CreatorRef>, val follows: Map<String, Subscription>, val news: Map<SubKey, FollowNews>?)

/**
 * What Telegram's page draws (docs/ui.md). [kept] and [shelf] are null until the first answers, so the first frame is not "nothing here"; [shown] is what the search and the order leave of
 * [kept]. [part] is the chip picked, [statuses] what is known of each item and [density] the layout of its cards.
 */
@Immutable
internal data class TelegramPageUiState(
    val shelf: TelegramShelf? = null,
    val kept: KeptFrom? = null,
    val shown: KeptFrom = KeptFrom(),
    val part: TelegramPart = TelegramPart.ALL,
    val query: String = "",
    val sort: MediaSort = MediaSort.RECENT,
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    val density: FeedDensity = LayoutScreen.LIBRARY_VIDEOS.default,
)

/** Telegram's page in Library (docs/telegram.md): the channels chosen in [telegram] and what [media] says is kept from them; the part, the search and the order live in [handle]. */
internal class TelegramPageViewModel(
    private val handle: SavedStateHandle,
    telegram: Telegram,
    channels: ChannelRepository,
    inbox: InboxRepository,
    subscriptions: SubscriptionRepository,
    media: KeptMediaUseCase,
    private val prefs: PrefStore,
    itemStatus: ItemStatusUseCase,
    layout: LayoutDensityUseCase,
    actions: ItemActions,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for sorting the items in memory. */
    defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    /** What an item's menu does on the page's rows and cards. */
    val menu: ItemMenuEvents = actions.menuEvents()

    private val part = handle.getMutableStateFlow(PART, TelegramPart.ALL.name)
    private val sort = handle.getMutableStateFlow(SORT, MediaSort.RECENT.name)
    private val queryFlow = handle.getMutableStateFlow(QUERY, "")

    /** The search query. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(queryFlow.value)
        private set

    private val shelf = combine(
        telegram.state.map { it is TelegramState.SignedIn }.distinctUntilChanged(),
        channels.mediaCreators().map { it[TELEGRAM_SOURCE].orEmpty() },
        subscriptions.all().map { all -> all.filter { it.source == TELEGRAM_SOURCE }.associateBy { it.creatorId } }.distinctUntilChanged(),
        // why: the names are on screen at once, and what is new in them follows
        inbox.pendingByFollow().map<_, Map<SubKey, FollowNews>?> { it }.onStart { emit(null) },
        ::TelegramShelf,
    )

    private val lists = combine(media.from(TELEGRAM_SOURCE), queryFlow, sort) { kept, q, s -> Lists(kept, kept.viewed(q, sortOf(s)), q, sortOf(s)) }.flowOn(defaultDispatcher)

    val uiState: StateFlow<TelegramPageUiState> = combine(shelf, lists, part, itemStatus.statuses(), layout.density(LayoutScreen.LIBRARY_VIDEOS)) { c, l, p, statuses, d ->
        TelegramPageUiState(c, l.kept, l.shown, partOf(p), l.query, l.sort, statuses, d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), TelegramPageUiState(part = partOf(part.value), query = queryFlow.value, sort = sortOf(sort.value)))

    /** Shows [part] of the page. */
    fun pick(part: TelegramPart) {
        this.part.value = part.name
    }

    fun search(text: String) {
        query = text
        queryFlow.value = text
    }

    fun sortBy(order: MediaSort) {
        sort.value = order.name
    }

    /** Lays out the cards, here and in Library's videos, as [layout] says. */
    fun setDensity(layout: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.LIBRARY_VIDEOS.pref, layout) }
    }

    private class Lists(val kept: KeptFrom, val shown: KeptFrom, val query: String, val sort: MediaSort)

    private companion object {
        const val PART = "part"
        const val SORT = "sort"
        const val QUERY = "query"

        // why: the page keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved name an update of the app has since dropped falls back to the default, not a crash on restore
        fun partOf(name: String): TelegramPart = TelegramPart.entries.firstOrNull { it.name == name } ?: TelegramPart.ALL

        fun sortOf(name: String): MediaSort = MediaSort.entries.firstOrNull { it.name == name } ?: MediaSort.RECENT
    }
}
