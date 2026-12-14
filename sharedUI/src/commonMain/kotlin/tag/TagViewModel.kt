package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SeriesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the tag page draws (docs/library.md). [items] is null until the first page answers, so the first frame is a skeleton and not "nothing here";
 * [cursor] is the next page's, null on the last; [busy] is a page loading; [error] is the text of the last failed load.
 */
internal data class TagUiState(
    val items: List<Item>? = null,
    val cursor: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
)

/** The works a source lists under one tag, paged through [series]. The tag is the destination's [TagRoute], read from [handle]; the first page loads when the ViewModel is made. */
internal class TagViewModel(private val series: SeriesRepository, handle: SavedStateHandle) : ViewModel() {
    private val route = handle.toRoute<TagRoute>()
    private val state = MutableStateFlow(TagUiState())

    val uiState: StateFlow<TagUiState> = state.asStateFlow()

    init {
        load(more = false)
    }

    /** Loads the first page again. */
    fun refresh() = load(more = false)

    /** Loads the page after the last one, when there is one. */
    fun loadMore() = load(more = true)

    private fun load(more: Boolean) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val page = series.tagged(route.source, route.tagId, if (more) state.value.cursor else null)
                state.update { s -> s.copy(items = if (more) (s.items.orEmpty() + page.items).distinctBy { it.id } else page.items, cursor = page.nextCursor) }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a failed page is shown, never fatal; CancellationException is rethrown above
                state.update { it.copy(error = e.errorText()) }
            } finally {
                // why: a first page that failed still leaves the skeleton, for the error and the empty state
                state.update { s -> s.copy(busy = false, items = s.items ?: emptyList()) }
            }
        }
    }
}
