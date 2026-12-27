package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What My lists shows of the lists (docs/ui.md): the words their names are searched for, their order and whether the dialog of a new list is open. */
@Immutable
internal data class MyListsUiState(val query: String = "", val sort: ListSort = ListSort.CHANGED, val creating: Boolean = false)

/** The search, the order and the dialog of My lists over [handle], so they survive process death; the lists themselves are [TrackingViewModel]'s. */
internal class MyListsViewModel(handle: SavedStateHandle) : ViewModel() {
    private val words = handle.getMutableStateFlow(QUERY, "")
    private val sort = handle.getMutableStateFlow(SORT, ListSort.CHANGED.name)
    private val creating = handle.getMutableStateFlow(CREATING, false)

    val uiState: StateFlow<MyListsUiState> = combine(words, sort, creating) { query, order, open -> MyListsUiState(query, sortOf(order), open) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), MyListsUiState(words.value, sortOf(sort.value), creating.value))

    /** The text in the search field, which reads it in the frame it is typed; the lists follow through the state. */
    var query: String by mutableStateOf(words.value)
        private set

    fun search(text: String) {
        query = text
        words.value = text
    }

    fun sortBy(order: ListSort) {
        sort.value = order.name
    }

    fun creating(open: Boolean) {
        creating.value = open
    }

    private companion object {
        const val QUERY = "query"
        const val SORT = "sort"
        const val CREATING = "creating"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state may name an order a later version dropped
        fun sortOf(name: String): ListSort = ListSort.entries.firstOrNull { it.name == name } ?: ListSort.CHANGED
    }
}
