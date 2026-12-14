package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseShelfLabelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.BrowseResultsRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What Browse's pages read besides the searches (docs/ui.md): the type picked on the home, the pinned shelves with their labels and whether explore feeds are hidden.
 * Each is the stored value on the first frame, so a page is laid out once.
 */
internal data class BrowseUiState(
    val type: ContentType? = null,
    val pins: List<ShelfPin>? = null,
    val labels: List<ShelfLabel> = emptyList(),
    val hideFeeds: Boolean = false,
)

/**
 * Browse's state (docs/ui.md), owned by App so it outlives the Browse destination: back from a channel, playlist or video shows the same query, results and scroll.
 * The search field's query and the scope it searches live in [field], over the handle, so they survive process death; the searches, the catalog and the
 * suggestions run on [viewModelScope].
 */
internal class BrowseViewModel(
    private val browse: BrowseRepository,
    private val prefs: PrefStore,
    handle: SavedStateHandle,
) : ViewModel() {
    /** The scope the searches, the catalog and the pin edits run on, so a pin made as a page closes still lands. */
    val scope: CoroutineScope get() = viewModelScope

    /** The search field every Browse page shares: its query, scope, results and suggestions. */
    val field = SearchField(browse, handle, viewModelScope)
    val homeGrid = LazyGridState()

    /** The type the home grid was last scrolled for, so coming back to it keeps its scroll and picking another type starts at the top. */
    var homeType: ContentType? = null

    /** The search of a "See all N" page: one source's full results, apart from the grouped results. */
    val resultsSearch = browse.searchSession(viewModelScope)

    /** The "See all" page [resultsSearch] holds the results of. */
    var resultsFor: BrowseResultsRoute? = null
    val catalog = browse.catalog(viewModelScope)

    private val type = prefs.prefState(BrowseTypePref)
    private val pins = prefs.prefState(BrowseShelvesPref)
    private val labels = prefs.prefState(BrowseShelfLabelsPref)
    private val hideFeeds = prefs.prefState(HideExploreFeedsPref)

    val uiState: StateFlow<BrowseUiState> = combine(type, pins, labels, hideFeeds) { t, p, l, h -> BrowseUiState(t, p, l, h) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), BrowseUiState(type.value, pins.value, labels.value, hideFeeds.value))

    /** Picks the type the home shows. */
    fun selectType(picked: ContentType) {
        field.widened = false
        viewModelScope.launch { prefs.set(BrowseTypePref, picked) }
    }

    private companion object {
        // why: the type and the pins keep running through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
