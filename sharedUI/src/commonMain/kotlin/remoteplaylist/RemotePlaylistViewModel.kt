package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistResume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.playlistResume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One item of a source playlist as its page draws it: [ui] with its status, and when the source says it was published. */
@Immutable
internal data class RemoteEntry(val ui: MediaItemUi, val publishedAtMillis: Long?)

/**
 * What a source playlist's page draws (docs/library.md). [items] is null until the first page answers; [cursor] is the next page's, null on the last;
 * [busy] is a page loading and [saving] a save running; [saved] is the library's copy of this playlist, null while it is not saved;
 * [error] is the text of the last failed load or save, [loadFailed] whether that was the load, which stops paging; [density] is the page's layout , [sources] the installed
 * extensions, which name its source, and [resume] where the playlist goes on among the loaded items.
 */
@Immutable
internal data class RemotePlaylistUiState(
    val items: List<RemoteEntry>? = null,
    val cursor: String? = null,
    val busy: Boolean = false,
    val saving: Boolean = false,
    val saved: Playlist? = null,
    val error: String? = null,
    val loadFailed: Boolean = false,
    val density: FeedDensity = LayoutScreen.REMOTE_PLAYLIST.default,
    val sources: InstalledSources = InstalledSources(),
    val resume: PlaylistResume? = null,
)

/**
 * A source playlist, paged through [channels], each item with its status from [itemStatus], and saved to the library as a synced playlist through
 * [playlists]; [actions] are its items' menu and [history] says where it goes on. The playlist is the destination's [route], a Koin parameter ([remotePlaylistParameters]); the first page loads when
 * the ViewModel is made.
 */
internal class RemotePlaylistViewModel(
    private val channels: ChannelRepository,
    private val playlists: PlaylistRepository,
    itemStatus: ItemStatusUseCase,
    actions: ItemActions,
    layout: LayoutDensityUseCase,
    sources: InstalledSourcesUseCase,
    private val prefs: PrefStore,
    history: HistoryRepository,
    private val route: RemotePlaylistRoute,
) : ViewModel() {
    private val paging = MutableStateFlow(Paging())
    private val density = layout.density(LayoutScreen.REMOTE_PLAYLIST)

    private val saved = playlists.playlists()
        .map { ps -> ps.firstOrNull { it.playlist.remoteSource == route.source && it.playlist.remoteId == route.playlistId }?.playlist }
        .distinctUntilChanged()

    private val entries: Flow<List<RemoteEntry>?> = combine(paging.map { it.items }.distinctUntilChanged(), itemStatus.statuses().onStart { emit(itemStatus.statusesNow()) }) { items, statuses ->
        items?.map { RemoteEntry(statuses.of(it.toPlayItem(route.source)), it.publishedAtMillis) }
    }

    val uiState: StateFlow<RemotePlaylistUiState> = combine(paging, entries, saved, density, sources.sources().onStart { emit(InstalledSources()) }) { p, e, s, d, i ->
        RemotePlaylistUiState(e, p.cursor, p.loading, p.saving, s, p.loadError ?: p.saveError, p.loadError != null, d, i)
    }.combine(history.watched().onStart { emit(emptyMap()) }) { s, watched ->
        s.copy(resume = s.items?.let { rows -> playlistResume(rows.map { it.ui.item }, watched) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), RemotePlaylistUiState(density = density.value))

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
        viewModelScope.launch { prefs.set(LayoutScreen.REMOTE_PLAYLIST.pref, d) }
    }

    /** Turns SFW mode off, the way out of a page it emptied. */
    fun sfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** Saves the playlist to the library, synced with its source. */
    fun save() {
        if (paging.value.saving) return
        paging.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            try {
                runCatchingExceptions {
                    val creator = route.creatorId?.let { CreatorRef(it, route.creatorName ?: it, route.creatorAvatar) }
                    playlists.addSyncedPlaylist(route.source, PlaylistRef(route.playlistId, route.title, "", creator = creator))
                }.onFailure { e ->
                    // why: a failed save is shown, never fatal
                    paging.update { it.copy(saveError = e.errorText()) }
                }
            } finally {
                paging.update { it.copy(saving = false) }
            }
        }
    }

    private fun load(more: Boolean) {
        if (paging.value.loading) return
        paging.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            var firstPage: List<Item>? = null
            try {
                runCatchingExceptions {
                    val page = channels.remotePlaylist(route.source, route.playlistId, if (more) paging.value.cursor else null)
                    if (!more) firstPage = page.items
                    paging.update { s -> s.copy(items = if (more) (s.items.orEmpty() + page.items).distinctBy { it.id } else page.items, cursor = page.nextCursor) }
                }.onFailure { e ->
                    // why: a failed page is shown, never fatal
                    paging.update { it.copy(loadError = e.errorText()) }
                }
            } finally {
                // why: a first page that failed still leaves the error state with an empty list, never the skeleton
                paging.update { s -> s.copy(loading = false, items = s.items ?: emptyList()) }
            }
            val arrived = firstPage
            if (!more && arrived != null && arrived.isNotEmpty()) {
                majorityCardShape(arrived.map { it.cardShape })?.let { shape -> prefs.set(lastCardShapePref("remoteplaylist/${route.source}"), shape) }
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
