package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okio.ByteString

/** What a torrent holds, as the list is narrowed by it. */
internal enum class TorrentShelf { SERIES, VIDEOS, MUSIC }

/** The shelf of a torrent; null while its list of files is not known, or when nothing in it plays. */
internal val AddedTorrent.shelf: TorrentShelf? get() {
    val entries = content?.entries.orEmpty()
    val videos = entries.count { it.kind == TorrentKind.VIDEO }
    return when {
        entries.isEmpty() -> null
        videos == 0 -> TorrentShelf.MUSIC
        videos == 1 -> TorrentShelf.VIDEOS
        else -> TorrentShelf.SERIES
    }
}

/** The Torrents section: whether torrents are [on], the ones [shown] (null until they load), whether there is [any] at all, the [shelves] they are on and the one [picked]. */
@Immutable
internal data class TorrentsUiState(
    val on: Boolean = false,
    val shown: List<AddedTorrent>? = null,
    val any: Boolean = false,
    val shelves: List<TorrentShelf> = emptyList(),
    val picked: TorrentShelf? = null,
)

/** Library › Torrents (docs/torrents.md): the torrents the user added, narrowed by a search and by what they hold. The search and the pick are kept in [handle]. */
internal class TorrentsViewModel(private val torrents: AddedTorrents, layer: Torrents, private val prefs: PrefStore, private val handle: SavedStateHandle) : ViewModel() {
    /** Whether this build can open torrents. */
    val available: Boolean = layer.available

    private val pick = handle.getMutableStateFlow<String?>(PICK, null)

    val query: StateFlow<String> = handle.getStateFlow(QUERY, "")

    private val onState = prefs.prefState(TorrentsOnPref)

    val uiState: StateFlow<TorrentsUiState> = combine(onState, torrents.all, query, pick) { on, all, q, name ->
        val shelves = TorrentShelf.entries.filter { shelf -> all.any { it.shelf == shelf } }
        // why: the pick goes with the last torrent it matched, or nothing could take it off
        val picked = shelves.firstOrNull { it.name == name }
        val shown = all.filter { (picked == null || it.shelf == picked) && it.title.orEmpty().contains(q.trim(), ignoreCase = true) }
        TorrentsUiState(on, shown, all.isNotEmpty(), shelves, picked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), TorrentsUiState(onState.value))

    fun search(text: String) {
        handle[QUERY] = text
    }

    /** Shows only the torrents of [shelf], or all with null. */
    fun pick(shelf: TorrentShelf?) {
        pick.value = shelf?.name
    }

    fun turnOn() {
        viewModelScope.launch { prefs.set(TorrentsOnPref, true) }
    }

    /** What the switches of the introduction are stored in. */
    val settings: PrefStore get() = prefs

    /** Adds the torrent of [link] and returns its id. */
    suspend fun add(link: TorrentLink): String = torrents.add(link)

    /** Adds the torrent of a `.torrent` [file] and returns its id. Throws an IOException when it is not one. */
    suspend fun add(file: ByteString): String = torrents.add(file)

    /** Looks again for the list of files of [id]. */
    fun lookAgain(id: String) {
        viewModelScope.launch { torrents.search(id) }
    }

    fun remove(id: String) {
        viewModelScope.launch { torrents.remove(id) }
    }

    private companion object {
        const val PICK = "pick"
        const val QUERY = "query"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
