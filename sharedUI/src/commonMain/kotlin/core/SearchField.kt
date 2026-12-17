package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.parseSearchKey
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.searchedKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Browse's search field, the state holder its pages pass down instead of the [BrowseViewModel] that owns it (docs/ui.md): the typed text, the query the
 * results are for, the source a key prefix picked, "Search everywhere", the place the search was made, its results ([search]) and the offered past searches
 * and suggestions. The query and its scope live in [handle], so they survive process death; the searches and suggestions run on [scope].
 */
internal class SearchField(private val browse: BrowseRepository, private val handle: SavedStateHandle, private val scope: CoroutineScope) {
    private var queryState by mutableStateOf(handle.get<String>(QUERY).orEmpty())
    private var submittedState by mutableStateOf(handle.get<String>(SUBMITTED).orEmpty())
    private var onlyState by mutableStateOf(handle.get<String>(ONLY))
    private var widenedState by mutableStateOf(handle.get<Boolean>(WIDENED) ?: false)

    /** The text of the search field. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String
        get() = queryState
        set(value) {
            queryState = value
            handle[QUERY] = value
        }

    /** The query the results on screen are for. Closing the search without submitting puts the field back to it. */
    var submitted: String
        get() = submittedState
        private set(value) {
            submittedState = value
            handle[SUBMITTED] = value
        }

    /** The one source a typed key prefix (`!yt cats`) chose, which overrides the place's own scope. */
    var only: String?
        get() = onlyState
        set(value) {
            onlyState = value
            handle[ONLY] = value
        }

    /** "Search everywhere": the query goes to every searchable source, not only the place's. */
    var widened: Boolean
        get() = widenedState
        set(value) {
            widenedState = value
            handle[WIDENED] = value
        }

    /** Where the search on screen was made; entering another place drops it, so a source page never shows a type's results. */
    var place: BrowsePlace = BrowsePlace.Home
        private set

    /** The scroll of the grouped results. */
    val grid = LazyGridState()
    val search = browse.searchSession(scope)
    val suggestions = browse.suggestionsSession(scope)

    /** Counts Ctrl+K presses; each one opens Browse's field and focuses it. */
    var focusRequests by mutableIntStateOf(0)
        private set

    fun requestFocus() {
        focusRequests++
    }

    /** The suggestion row the arrow keys moved to (past searches, then the sources'); -1: none, Enter searches the typed text. */
    var highlighted by mutableIntStateOf(-1)

    /** A screen of Browse is shown at [at]: a search made somewhere else goes. */
    fun enter(at: BrowsePlace) {
        if (place == at) return
        place = at
        clear()
    }

    /** Typing in either field: a `<trigger><key> ` prefix scopes the search to that source and leaves the rest as text. [place]: the place's own keys. */
    fun onType(text: String, trigger: String, keys: Map<String, String>, searchable: List<String>, place: List<String>): String {
        var out = text
        if (searchable.size > 1) {
            parseSearchKey(text, trigger, keys)?.takeIf { it.first in searchable }?.let { (source, rest) ->
                only = source
                out = rest
            }
        }
        query = out
        offer(searchedKeys(only, widened, place, searchable))
        return out
    }

    /** The field gained focus or its text changed: offer past searches and the sources' suggestions for [query] from [scope]'s sources. */
    fun offer(scope: List<String>) {
        highlighted = -1
        suggestions.onQuery(query, scope)
    }

    /** Back to the place's content: an empty query shows it, not stale results. The scope goes back to the place's. [keepOffers]: the search is still open, so past searches stay offered. */
    fun clear(keepOffers: Boolean = false) {
        query = ""
        submitted = ""
        only = null
        widened = false
        search.clear()
        if (!keepOffers) closeSuggestions()
    }

    /** Closing the search without submitting: the field goes back to the query the results on screen are for. */
    fun restoreQuery() {
        if (query != submitted) query = submitted
    }

    fun closeSuggestions() {
        highlighted = -1
        suggestions.clear()
    }

    /** A search for [q] from either field, made at [at] (the Feed's search box asks from Browse's home). */
    fun submit(q: String, at: BrowsePlace = place) {
        if (place != at) {
            place = at
            only = null
            widened = false
        }
        query = q
        submitted = q
        scope.launch { grid.scrollToItem(0) }
        search.submit(q)
        closeSuggestions()
    }

    fun forget(q: String) {
        scope.launch { browse.removeSearch(q) }
    }

    /** Up and Down move through the offered rows, Enter on one searches it with [pick]; true when the key was used. */
    fun suggestionKey(e: KeyEvent, pick: (String) -> Unit): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val rows = suggestions.state.value.let { it.history + it.sources }
        if (rows.isEmpty()) return false
        return when (e.key) {
            Key.DirectionDown -> {
                highlighted = (highlighted + 1).coerceAtMost(rows.lastIndex)
                true
            }

            Key.DirectionUp -> {
                highlighted = (highlighted - 1).coerceAtLeast(-1)
                true
            }

            Key.Enter, Key.NumPadEnter -> rows.getOrNull(highlighted)?.let {
                pick(it)
                true
            } ?: false

            else -> false
        }
    }

    private companion object {
        const val QUERY = "query"
        const val SUBMITTED = "submitted"
        const val ONLY = "only"
        const val WIDENED = "widened"
    }
}
