package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What a source playlist's page draws (docs/library.md). [items] is null until the first page answers; [cursor] is the next page's, null on the last;
 * [busy] is a page loading and [saving] a save running; [saved] is the library's copy of this playlist, null while it is not saved;
 * [error] is the text of the last failed load or save.
 */
internal data class RemotePlaylistUiState(
    val items: List<Item>? = null,
    val cursor: String? = null,
    val busy: Boolean = false,
    val saving: Boolean = false,
    val saved: Playlist? = null,
    val error: String? = null,
)

/**
 * A source playlist, paged through [channels] and saved to the library as a synced playlist through [playlists]. The playlist is the destination's
 * [RemotePlaylistRoute], read from [handle]; the first page loads when the ViewModel is made.
 */
internal class RemotePlaylistViewModel(private val channels: ChannelRepository, private val playlists: PlaylistRepository, handle: SavedStateHandle) : ViewModel() {
    private val route = handle.toRoute<RemotePlaylistRoute>()
    private val paging = MutableStateFlow(Paging())

    private val saved = playlists.playlists()
        .map { ps -> ps.firstOrNull { it.playlist.remoteSource == route.source && it.playlist.remoteId == route.playlistId }?.playlist }
        .distinctUntilChanged()

    val uiState: StateFlow<RemotePlaylistUiState> = combine(paging, saved) { p, s ->
        RemotePlaylistUiState(p.items, p.cursor, p.loading, p.saving, s, p.loadError ?: p.saveError)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), RemotePlaylistUiState())

    init {
        load(more = false)
    }

    /** Loads the first page again. */
    fun refresh() = load(more = false)

    /** Loads the page after the last one, when there is one. */
    fun loadMore() = load(more = true)

    /** Saves the playlist to the library, synced with its source. */
    fun save() {
        if (paging.value.saving) return
        paging.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            try {
                val creator = route.creatorId?.let { CreatorRef(it, route.creatorName ?: it, route.creatorAvatar) }
                playlists.addSyncedPlaylist(route.source, PlaylistRef(route.playlistId, route.title, "", creator = creator))
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a failed save is shown, never fatal; CancellationException is rethrown above
                paging.update { it.copy(saveError = e.errorText()) }
            } finally {
                paging.update { it.copy(saving = false) }
            }
        }
    }

    private fun load(more: Boolean) {
        if (paging.value.loading) return
        paging.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val page = channels.remotePlaylist(route.source, route.playlistId, if (more) paging.value.cursor else null)
                paging.update { s -> s.copy(items = if (more) (s.items.orEmpty() + page.items).distinctBy { it.id } else page.items, cursor = page.nextCursor) }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a failed page is shown, never fatal; CancellationException is rethrown above
                paging.update { it.copy(loadError = e.errorText()) }
            } finally {
                // why: a first page that failed still leaves the skeleton, for the error and the empty state
                paging.update { s -> s.copy(loading = false, items = s.items ?: emptyList()) }
            }
        }
    }

    private data class Paging(
        val items: List<Item>? = null,
        val cursor: String? = null,
        val loading: Boolean = false,
        val saving: Boolean = false,
        val loadError: String? = null,
        val saveError: String? = null,
    )

    private companion object {
        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
