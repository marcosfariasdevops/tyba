package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the tag page draws (docs/library.md). [items] is null until the first page answers, so the first frame is a skeleton and not "nothing here",
 * each with its watched mark, progress and pinned thumbnail; [cursor] is the next page's, null on the last; [busy] is a page loading; [error] is
 * the text of a failed first page or refresh, and [moreError] that of a further page, shown at the end of the works; [density] is the page's layout, which it shares with Browse.
 */
@Immutable
internal data class TagUiState(
    val items: List<MediaItemUi>? = null,
    val cursor: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val moreError: String? = null,
    val density: FeedDensity = LayoutScreen.BROWSE.default,
)

/**
 * The works a source lists under one tag, paged through [series], each with its status from [itemStatus]; [actions] are its items' menu. The tag is the
 * destination's [route], a Koin parameter ([tagParameters]); the first page loads when the ViewModel is made.
 */
internal class TagViewModel(
    private val series: SeriesRepository,
    itemStatus: ItemStatusUseCase,
    actions: ItemActions,
    layout: LayoutDensityUseCase,
    private val prefs: PrefStore,
    private val route: TagRoute,
) : ViewModel() {
    private val paging = MutableStateFlow(Paging())
    private val density = layout.density(LayoutScreen.BROWSE)

    val uiState: StateFlow<TagUiState> = combine(paging, itemStatus.statuses().onStart { emit(itemStatus.statusesNow()) }, density) { p, statuses, d ->
        TagUiState(p.items?.map { statuses.of(it.toPlayItem(route.source)) }, p.cursor, p.loading, p.error.takeUnless { p.moreFailed }, p.error.takeIf { p.moreFailed }, d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), TagUiState(density = density.value))

    /** What the items' menus offer and do. */
    val menu: ItemMenuEvents = actions.menuEvents()

    init {
        load(more = false)
    }

    /** Loads the first page again. */
    fun refresh() = load(more = false)

    /** Loads the page after the last one, when there is one. */
    fun loadMore() = load(more = true)

    /** Stores the layout the View button picked. */
    fun setDensity(d: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.BROWSE.pref, d) }
    }

    /** Turns SFW mode off, the way out of a page it emptied. */
    fun sfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    private fun load(more: Boolean) {
        // why: the end of the list can ask once more after the last page has landed, which would read the first one again
        if (paging.value.loading || (more && paging.value.cursor == null)) return
        paging.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                runCatchingExceptions {
                    val page = series.tagged(route.source, route.tagId, if (more) paging.value.cursor else null)
                    paging.update { s -> s.copy(items = if (more) (s.items.orEmpty() + page.items).distinctBy { it.id } else page.items, cursor = page.nextCursor) }
                }.onFailure { e ->
                    // why: a failed page is shown, never fatal
                    paging.update { it.copy(error = e.errorText(), moreFailed = more) }
                }
            } finally {
                // why: a first page that failed still leaves the skeleton, for the error and the empty state
                paging.update { s -> s.copy(loading = false, items = s.items ?: emptyList()) }
            }
        }
    }

    private data class Paging(val items: List<Item>? = null, val cursor: String? = null, val loading: Boolean = false, val error: String? = null, val moreFailed: Boolean = false)

    private companion object {
        // why: the page keeps its state through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
