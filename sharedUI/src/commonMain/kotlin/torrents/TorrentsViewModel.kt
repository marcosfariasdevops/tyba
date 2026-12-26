package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSharing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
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

/** The Torrents section: whether this build can open torrents ([available]), whether they are [on], the ones [shown] (null until they load), whether there is [any] to show at all, or the setting that hides them all ([hiddenBy]), the [shelves] they are on and the one [picked]. */
@Immutable
internal data class TorrentsUiState(
    val available: Boolean = true,
    val on: Boolean = false,
    val shown: List<AddedTorrent>? = null,
    val any: Boolean = false,
    val shelves: List<TorrentShelf> = emptyList(),
    val picked: TorrentShelf? = null,
    /** How far the sharing of what was downloaded is, by torrent id. */
    val sharing: Map<String, TorrentSharing> = emptyMap(),
    val hiddenBy: HiddenBy? = null,
)

/** What the section and its dialogs ask for, as plain functions (docs/ui.md). [settings]: what the switches of the introduction are stored in. */
internal class TorrentsEvents(
    val settings: PrefStore,
    val turnOn: () -> Unit,
    val sfwOff: () -> Unit,
    val search: (String) -> Unit,
    /** Shows only the torrents of a shelf, or all with null. */
    val pick: (TorrentShelf?) -> Unit,
    /** Adds the torrent of a link and returns its id. */
    val addLink: suspend (TorrentLink) -> String,
    /** Adds the torrent of a `.torrent` file and returns its id. Throws an IOException when it is not one. */
    val addFile: suspend (ByteString) -> String,
    /** Looks again for the list of files of a torrent. */
    val lookAgain: (String) -> Unit,
    val remove: (String) -> Unit,
    /** Ends the sharing of a torrent; what was downloaded stays. */
    val stopSharing: (String) -> Unit,
)

/** Library › Torrents (docs/torrents.md): the torrents the user added, narrowed by a search and by what they hold. The search and the pick are kept in [handle]. */
internal class TorrentsViewModel(private val torrents: AddedTorrents, layer: Torrents, private val downloads: TorrentDownloads, private val prefs: PrefStore, gate: ContentGateUseCase, private val handle: SavedStateHandle) : ViewModel() {
    private val available = layer.available

    private val pick = handle.getMutableStateFlow<String?>(PICK, null)

    val query: StateFlow<String> = handle.getStateFlow(QUERY, "")

    private val onState = prefs.prefState(TorrentsOnPref)

    // why: a torrent has no rating of its own, so the gate hides all of them or none
    private val visible = combine(torrents.all, gate.gate()) { all, gate -> gate.emptiedBy(all, { TORRENT_SOURCE }, { null }).let { by -> (if (by == null) all else emptyList()) to by } }

    val uiState: StateFlow<TorrentsUiState> = combine(onState, visible, query, pick, downloads.sharing) { on, (all, hiddenBy), q, name, sharing ->
        val shelves = TorrentShelf.entries.filter { shelf -> all.any { it.shelf == shelf } }
        // why: the pick goes with the last torrent it matched, or nothing could take it off
        val picked = shelves.firstOrNull { it.name == name }
        val shown = all.filter { (picked == null || it.shelf == picked) && it.title.orEmpty().contains(q.trim(), ignoreCase = true) }
        TorrentsUiState(available, on, shown, all.isNotEmpty(), shelves, picked, sharing, hiddenBy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), TorrentsUiState(available, onState.value))

    val events = TorrentsEvents(
        settings = prefs,
        turnOn = { viewModelScope.launch { prefs.set(TorrentsOnPref, true) } },
        sfwOff = { viewModelScope.launch { prefs.set(SfwModePref, false) } },
        search = { handle[QUERY] = it },
        pick = { pick.value = it?.name },
        addLink = torrents::add,
        addFile = torrents::add,
        lookAgain = { id -> viewModelScope.launch { torrents.search(id) } },
        remove = { id -> viewModelScope.launch { torrents.remove(id) } },
        stopSharing = { viewModelScope.launch { downloads.stopSharing(it) } },
    )

    private companion object {
        const val PICK = "pick"
        const val QUERY = "query"

        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
