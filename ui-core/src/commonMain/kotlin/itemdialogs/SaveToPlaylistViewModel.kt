package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the save-to-playlist picker draws. [playlists] is null until the first query answers, so the first frame is a skeleton; [containing] holds the ids of
 * the playlists the item is in; [naming] is the new-playlist name dialog.
 */
@Immutable
data class SaveToPlaylistUiState(
    val playlists: List<PlaylistSummary>? = null,
    val containing: Set<Long> = emptySet(),
    val naming: Boolean = false,
)

/**
 * The picker for [item] over [playlists] (docs/ui.md): which playlists hold it, toggling it in or out and saving it to a new playlist. The filter text and the
 * name dialog live in [handle], so they survive process death.
 */
class SaveToPlaylistViewModel(private val playlists: PlaylistRepository, private val handle: SavedStateHandle, private val item: PlayItem) : ViewModel() {
    /** The filter text. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(handle[QUERY] ?: "")
        private set

    private val naming = handle.getMutableStateFlow(NAMING, false)

    val uiState: StateFlow<SaveToPlaylistUiState> = combine(playlists.playlists(), playlists.playlistsContaining(item), naming, ::SaveToPlaylistUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SaveToPlaylistUiState())

    fun filter(text: String) {
        query = text
        handle[QUERY] = text
    }

    fun naming(show: Boolean) {
        naming.value = show
    }

    /** Puts the item in playlist [id], or takes it out. */
    fun set(id: Long, on: Boolean) {
        viewModelScope.launch { playlists.setInPlaylist(id, item, on) }
    }

    /** Creates a playlist named [name] holding the item, and clears the filter. */
    fun create(name: String) {
        viewModelScope.launch {
            val id = playlists.createPlaylist(name)
            playlists.addToPlaylist(id, item)
        }
        filter("")
    }

    private companion object {
        const val QUERY = "query"
        const val NAMING = "naming"

        // why: the lists keep running through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
