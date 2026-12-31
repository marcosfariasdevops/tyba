package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAnswer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAssistant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What My lists shows of the lists (docs/ui.md): the words their names are searched for, their order, whether the dialog of a new list is open and which of them the chips show. [assistant] is
 * the provider of AI a list can be described to; null without one.
 */
@Immutable
internal data class MyListsUiState(val query: String = "", val sort: ListSort = ListSort.CHANGED, val creating: Boolean = false, val filter: ListFilter = ListFilter.ALL, val assistant: String? = null)

/** The search, the order and the dialog of My lists over [handle], so they survive process death; the lists themselves are [TrackingViewModel]'s. [assistant] turns the description of a new list into rules. */
internal class MyListsViewModel(handle: SavedStateHandle, private val assistant: AiAssistant) : ViewModel() {
    private val words = handle.getMutableStateFlow(QUERY, "")
    private val sort = handle.getMutableStateFlow(SORT, ListSort.CHANGED.name)
    private val creating = handle.getMutableStateFlow(CREATING, false)
    private val filter = handle.getMutableStateFlow(FILTER, ListFilter.ALL.name)

    val uiState: StateFlow<MyListsUiState> = combine(words, sort, creating, filter, assistant.provider) { query, order, open, by, provider -> MyListsUiState(query, sortOf(order), open, filterOf(by), provider) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), MyListsUiState(words.value, sortOf(sort.value), creating.value, filterOf(filter.value)))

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

    /** Shows the lists of the chip [by]. */
    fun fillBy(by: ListFilter) {
        filter.value = by.name
    }

    fun creating(open: Boolean) {
        creating.value = open
    }

    /** Asks AI for the rules of the list [sentence] describes; it gets the sentence and [rulesPrompt], and nothing of the library. */
    suspend fun describe(sentence: String, facts: CollectionFacts): AiAnswer = assistant.ask(rulesPrompt(facts), sentence.trim())

    private companion object {
        const val QUERY = "query"
        const val SORT = "sort"
        const val CREATING = "creating"
        const val FILTER = "filter"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state may name an order a later version dropped
        fun sortOf(name: String): ListSort = ListSort.entries.firstOrNull { it.name == name } ?: ListSort.CHANGED

        fun filterOf(name: String): ListFilter = ListFilter.entries.firstOrNull { it.name == name } ?: ListFilter.ALL
    }
}
