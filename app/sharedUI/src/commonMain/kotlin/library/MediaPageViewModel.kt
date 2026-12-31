package io.gitlab.marcosfariasdev.tyba.sharedui.library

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
/**
 * What the page of a type of media draws (docs/ui.md). [kept] is null until the first query answers, so the first frame is not "nothing kept"; it holds everything, and [shown] what the
 * search and the order leave of it. [part] is the chip picked, [statuses] what is known of each item and [density] the layout of its videos.
 */
@Immutable
internal data class MediaPageUiState(
    val kept: KeptMedia? = null,
    val shown: KeptMedia = KeptMedia(),
    val part: MediaPart = MediaPart.ALL,
    val query: String = "",
    val sort: MediaSort = MediaSort.RECENT,
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    val density: FeedDensity = LayoutScreen.LIBRARY_VIDEOS.default,
)

/** The page of [family] in Library (docs/ui.md) over [media]; the part, the search and the order live in [handle], so they survive process death. */
internal class MediaPageViewModel(
    family: FeedKind,
    private val handle: SavedStateHandle,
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

    private val part = handle.getMutableStateFlow(PART, MediaPart.ALL.name)
    private val sort = handle.getMutableStateFlow(SORT, MediaSort.RECENT.name)
    private val queryFlow = handle.getMutableStateFlow(QUERY, "")

    /** The search query. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(queryFlow.value)
        private set

    private val density = layout.density(LayoutScreen.LIBRARY_VIDEOS)
    private val lists = combine(media.of(family), queryFlow, sort) { kept, q, s -> Lists(kept, kept.viewed(q, sortOf(s)), q, sortOf(s)) }.flowOn(defaultDispatcher)

    val uiState: StateFlow<MediaPageUiState> = combine(lists, part, itemStatus.statuses(), density) { l, p, statuses, d ->
        MediaPageUiState(l.kept, l.shown, partOf(p), l.query, l.sort, statuses, d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), MediaPageUiState(part = partOf(part.value), query = queryFlow.value, sort = sortOf(sort.value), density = density.value))

    /** Shows [part] of the page. */
    fun pick(part: MediaPart) {
        this.part.value = part.name
    }

    fun search(text: String) {
        query = text
        queryFlow.value = text
    }

    fun sortBy(order: MediaSort) {
        sort.value = order.name
    }

    /** Lays out the videos, here and on Telegram's page, as [layout] says. */
    fun setDensity(layout: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.LIBRARY_VIDEOS.pref, layout) }
    }

    /** Has Browse open on [type], for a page that has nothing to show yet. */
    suspend fun browse(type: ContentType) = prefs.set(BrowseTypePref, type)

    private class Lists(val kept: KeptMedia, val shown: KeptMedia, val query: String, val sort: MediaSort)

    private companion object {
        const val PART = "part"
        const val SORT = "sort"
        const val QUERY = "query"

        // why: the page keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved name an update of the app has since dropped falls back to the default, not a crash on restore
        fun partOf(name: String): MediaPart = MediaPart.entries.firstOrNull { it.name == name } ?: MediaPart.ALL

        fun sortOf(name: String): MediaSort = MediaSort.entries.firstOrNull { it.name == name } ?: MediaSort.RECENT
    }
}
