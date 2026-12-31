package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.FolderSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistResume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.playlistResume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The one dialog open over Library › Playlists. */
internal sealed interface PlaylistDialog {
    data object Create : PlaylistDialog

    data object Import : PlaylistDialog

    data object CreateFolder : PlaylistDialog

    data class Rename(val playlist: Playlist) : PlaylistDialog

    data class Delete(val playlist: Playlist) : PlaylistDialog

    data class Clone(val playlist: Playlist) : PlaylistDialog

    /** Asks before every item of [playlist] that can be is downloaded. */
    data class Download(val playlist: Playlist) : PlaylistDialog

    data class PickFolders(val playlist: Playlist) : PlaylistDialog

    data class RenameFolder(val folder: PlaylistFolder) : PlaylistDialog

    data class DeleteFolder(val folder: PlaylistFolder) : PlaylistDialog
}

/** The smart playlist editor, over the section: a new playlist or [Edit] of one. */
internal sealed interface SmartTarget {
    data object New : SmartTarget

    data class Edit(val playlist: Playlist) : SmartTarget
}

/**
 * What Playlists draws (docs/ui.md). [playlists] is null until the first query answers, so the first frame is a skeleton; [open] is the playlist page showing
 * (null: the grid) and [items] its rows, null until they load; [folder] is the folder chip picked. [dialog] and [smart] are what is open over them.
 * [itemUis] is each row's item state by "source/itemId", [sources] the installed extensions and their icons, [density] the layout of the grid, [contentsDensity] the
 * layout of an open playlist, [hiddenBy] the setting that hides every row of the open playlist, when one does, and [resume] where that playlist goes on.
 */
@Immutable
internal data class PlaylistsUiState(
    val playlists: List<PlaylistSummary>? = null,
    val folders: List<FolderSummary> = emptyList(),
    val open: Long? = null,
    val folder: Long? = null,
    val items: List<PlaylistItem>? = null,
    val syncing: Boolean = false,
    val syncError: String? = null,
    val dialog: PlaylistDialog? = null,
    val smart: SmartTarget? = null,
    val itemUis: Map<String, MediaItemUi> = emptyMap(),
    val sources: InstalledSources = InstalledSources(),
    val density: FeedDensity = LayoutScreen.PLAYLISTS.default,
    val contentsDensity: FeedDensity = LayoutScreen.PLAYLIST.default,
    val hiddenBy: HiddenBy? = null,
    val resume: PlaylistResume? = null,
) {
    /** The items of the open playlist that can be downloaded and are not yet, nor on their way. */
    val toDownload: List<PlayItem> by lazy(LazyThreadSafetyMode.NONE) { itemUis.values.filter { it.downloads }.map { it.item } }
}

private val MediaItemUi.downloads: Boolean get() = item.type.downloadable && item.kind != ItemKind.SERIES && item.unavailable == null && !status.downloaded && !status.downloading && !status.undownloadable

/**
 * The Playlists section's state over [playlists] (docs/ui.md): the grid and its folder chips, the open playlist with its sync, and the dialogs. What survives
 * process death (the open playlist, the folder, the dialog, the smart editor) lives in [handle] as ids; the objects are looked up again in the lists.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PlaylistsViewModel(
    private val playlists: PlaylistRepository,
    private val handle: SavedStateHandle,
    private val prefs: PrefStore,
    itemStatus: ItemStatusUseCase,
    installed: InstalledSourcesUseCase,
    layout: LayoutDensityUseCase,
    gate: ContentGateUseCase,
    actions: ItemActions,
    history: HistoryRepository,
) : ViewModel() {
    /** What an item's menu does on the rows of an open playlist. */
    val menu: ItemMenuEvents = actions.menuEvents()

    private val density = layout.density(LayoutScreen.PLAYLISTS)
    private val contentsDensity = layout.density(LayoutScreen.PLAYLIST)

    private val openId = handle.getMutableStateFlow<Long?>(OPEN, null)
    private val folderId = handle.getMutableStateFlow<Long?>(FOLDER, null)
    private val dialogKey = handle.getMutableStateFlow(DIALOG, NONE)
    private val smartKey = handle.getMutableStateFlow(SMART, NONE)
    private val syncing = MutableStateFlow(false)
    private val syncError = MutableStateFlow<String?>(null)

    // why: no value until the first query answers, so uiState keeps its initial null playlists until then
    private val summaries: Flow<List<PlaylistSummary>> = playlists.playlists()
    private val folders: Flow<List<FolderSummary>> = playlists.playlistFolders()
    private val lists = combine(summaries, folders) { s, f -> s to f }

    // why: an open playlist that is gone (deleted, or synced away) falls back to the grid and a folder that is gone to All, once the lists have answered
    private val route = combine(lists, openId, folderId) { (all, chips), open, folder ->
        Route(open?.takeIf { id -> all.any { it.playlist.id == id } }, folder?.takeIf { id -> chips.any { it.folder.id == id } })
    }.distinctUntilChanged()

    private val items: Flow<List<PlaylistItem>?> = route.map { it.open }.distinctUntilChanged().flatMapLatest { id ->
        if (id == null) flowOf(null) else playlists.playlistItems(id).map<List<PlaylistItem>, List<PlaylistItem>?> { it }.onStart { emit(null) }
    }

    private val sync = combine(syncing, syncError) { busy, error -> busy to error }

    private val dialogs = combine(lists, dialogKey, smartKey) { (all, chips), dialog, smart -> decodeDialog(dialog, all, chips) to decodeSmart(smart, all) }

    // why: the open playlist's rows are hidden by the gate as the stored list of that playlist, so the verdict follows the page that is open
    private val hiddenBy: Flow<HiddenBy?> = route.map { it.open }.distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(null) else gate.hiddenBy(StoredList.Playlist(id)) }

    private val chrome = combine(itemStatus.statuses(), installed.sources(), density, contentsDensity, hiddenBy, ::Chrome)

    private val core = combine(lists, route, items, sync, dialogs) { (all, chips), r, rows, (busy, error), (dialog, smart) ->
        PlaylistsUiState(all, chips, r.open, r.folder, rows, busy, error, dialog, smart)
    }

    val uiState: StateFlow<PlaylistsUiState> = combine(core, chrome, history.watched().onStart { emit(emptyMap()) }) { s, c, watched ->
        s.copy(
            itemUis = s.items.orEmpty().associate { "${it.entry.source}/${it.entry.itemId}" to c.statuses.of(it.entry.toPlayItem()) },
            sources = c.sources,
            density = c.density,
            contentsDensity = c.contentsDensity,
            hiddenBy = c.hiddenBy,
            resume = resumeOf(s, watched),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), PlaylistsUiState(density = density.value, contentsDensity = contentsDensity.value))

    /** Shows playlist [id]'s page; null is the grid. */
    fun open(id: Long?) {
        openId.value = id
        syncError.value = null
    }

    /** Picks the folder chip [id]; null is All. */
    fun pickFolder(id: Long?) {
        folderId.value = id
    }

    fun showDialog(dialog: PlaylistDialog?) {
        dialogKey.value = encode(dialog)
    }

    fun editSmart(target: SmartTarget?) {
        smartKey.value = when (target) {
            null -> NONE
            SmartTarget.New -> NEW
            is SmartTarget.Edit -> EDIT + target.playlist.id
        }
    }

    /** The editor saved playlist [id]: back to the page, showing it. */
    fun smartDone(id: Long) {
        editSmart(null)
        open(id)
    }

    fun create(name: String) {
        viewModelScope.launch { playlists.createPlaylist(name) }
    }

    fun rename(playlist: Playlist, name: String) {
        viewModelScope.launch { playlists.renamePlaylist(playlist.id, name) }
    }

    fun delete(playlist: Playlist) {
        viewModelScope.launch { playlists.deletePlaylist(playlist.id) }
    }

    /** Copies [playlist] under [name] and shows the copy. */
    fun clone(playlist: Playlist, name: String) {
        viewModelScope.launch { openId.value = playlists.clonePlaylist(playlist.id, name) }
    }

    fun removeItem(playlistId: Long, source: String, itemId: String) {
        viewModelScope.launch { playlists.removeFromPlaylist(playlistId, source, itemId) }
    }

    /** Downloads what the open playlist has left to download ([PlaylistsUiState.toDownload]). */
    fun downloadAll() {
        val items = uiState.value.toDownload
        viewModelScope.launch { items.forEach { val _ = menu.perform(it, ItemAction.Download(DownloadOffer.AVAILABLE, keepsFormat = true)) } }
    }

    fun removeUnmatched(playlistId: Long) {
        viewModelScope.launch { playlists.removeUnmatched(playlistId) }
    }

    /** Creates a folder and picks its chip. */
    fun createFolder(name: String) {
        viewModelScope.launch { folderId.value = playlists.createFolder(name) }
    }

    /** Creates a folder with [playlist] in it. */
    fun createFolderFor(playlist: Playlist, name: String) {
        viewModelScope.launch { playlists.setInFolder(playlists.createFolder(name), playlist.id, true) }
    }

    fun setInFolder(folderId: Long, playlist: Playlist, on: Boolean) {
        viewModelScope.launch { playlists.setInFolder(folderId, playlist.id, on) }
    }

    fun renameFolder(folder: PlaylistFolder, name: String) {
        viewModelScope.launch { playlists.renameFolder(folder.id, name) }
    }

    fun deleteFolder(folder: PlaylistFolder) {
        viewModelScope.launch { playlists.deleteFolder(folder.id) }
    }

    /** Syncs the open playlist with its source, unless a sync is running; a failure shows as [PlaylistsUiState.syncError]. */
    fun sync() {
        val id = openId.value
        if (id == null || syncing.value) return
        syncing.value = true
        syncError.value = null
        viewModelScope.launch {
            try {
                runCatchingExceptions {
                    playlists.syncPlaylist(id)
                }.onFailure { e ->
                    // why: a failed sync is shown on the page, never fatal
                    syncError.value = e.errorText()
                }
            } finally {
                syncing.value = false
            }
        }
    }

    /** Adds the playlist [link] points at as a synced one; null when no source knows the link. */
    suspend fun importLink(link: String): Long? {
        val found = playlists.resolvePlaylistLink(link) ?: return null
        return playlists.addSyncedPlaylist(found.first, found.second)
    }

    /** Stores the layout the View button picked for the playlists grid. */
    fun setDensity(d: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.PLAYLISTS.pref, d) }
    }

    /** Stores the layout the View button picked for an open playlist. */
    fun setContentsDensity(d: FeedDensity) {
        viewModelScope.launch { prefs.set(LayoutScreen.PLAYLIST.pref, d) }
    }

    /** Turns SFW mode off, the way out of a playlist it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    // why: Liked and Disliked collect what the user reacted to, mostly watched already, so there is no place in them to carry on from
    private fun resumeOf(s: PlaylistsUiState, watched: Map<String, HistoryEntry>): PlaylistResume? {
        val builtin = s.playlists?.firstOrNull { it.playlist.id == s.open }?.playlist?.builtin
        if (builtin == BuiltinPlaylist.LIKED || builtin == BuiltinPlaylist.DISLIKED) return null
        return s.items?.let { rows -> playlistResume(rows.map { it.entry.toPlayItem() }, watched) }
    }

    private class Chrome(val statuses: ItemStatuses, val sources: InstalledSources, val density: FeedDensity, val contentsDensity: FeedDensity, val hiddenBy: HiddenBy?)

    private data class Route(val open: Long?, val folder: Long?)

    private companion object {
        const val OPEN = "open"
        const val FOLDER = "folder"
        const val DIALOG = "dialog"
        const val SMART = "smart"
        const val NONE = ""
        const val NEW = "new"
        const val EDIT = "edit:"
        const val CREATE = "create"
        const val IMPORT = "import"
        const val CREATE_FOLDER = "create-folder"
        const val RENAME = "rename:"
        const val DELETE = "delete:"
        const val CLONE = "clone:"
        const val DOWNLOAD = "download:"
        const val PICK_FOLDERS = "pick-folders:"
        const val RENAME_FOLDER = "rename-folder:"
        const val DELETE_FOLDER = "delete-folder:"

        // why: the playlists stay on the page while nothing reads them through a configuration change, then stop
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state holds strings, not the sealed dialog with its playlist
        fun encode(d: PlaylistDialog?): String = when (d) {
            null -> NONE
            PlaylistDialog.Create -> CREATE
            PlaylistDialog.Import -> IMPORT
            PlaylistDialog.CreateFolder -> CREATE_FOLDER
            is PlaylistDialog.Rename -> RENAME + d.playlist.id
            is PlaylistDialog.Delete -> DELETE + d.playlist.id
            is PlaylistDialog.Clone -> CLONE + d.playlist.id
            is PlaylistDialog.Download -> DOWNLOAD + d.playlist.id
            is PlaylistDialog.PickFolders -> PICK_FOLDERS + d.playlist.id
            is PlaylistDialog.RenameFolder -> RENAME_FOLDER + d.folder.id
            is PlaylistDialog.DeleteFolder -> DELETE_FOLDER + d.folder.id
        }

        // why: a dialog whose playlist or folder is gone (deleted from elsewhere) is not shown
        fun decodeDialog(key: String, all: List<PlaylistSummary>, chips: List<FolderSummary>): PlaylistDialog? {
            fun playlist(prefix: String): Playlist? = key.removePrefix(prefix).toLongOrNull()?.let { id -> all.firstOrNull { it.playlist.id == id }?.playlist }

            fun folder(prefix: String): PlaylistFolder? = key.removePrefix(prefix).toLongOrNull()?.let { id -> chips.firstOrNull { it.folder.id == id }?.folder }
            return when {
                key == CREATE -> PlaylistDialog.Create
                key == IMPORT -> PlaylistDialog.Import
                key == CREATE_FOLDER -> PlaylistDialog.CreateFolder
                key.startsWith(RENAME_FOLDER) -> folder(RENAME_FOLDER)?.let(PlaylistDialog::RenameFolder)
                key.startsWith(DELETE_FOLDER) -> folder(DELETE_FOLDER)?.let(PlaylistDialog::DeleteFolder)
                key.startsWith(RENAME) -> playlist(RENAME)?.let(PlaylistDialog::Rename)
                key.startsWith(DELETE) -> playlist(DELETE)?.let(PlaylistDialog::Delete)
                key.startsWith(CLONE) -> playlist(CLONE)?.let(PlaylistDialog::Clone)
                key.startsWith(DOWNLOAD) -> playlist(DOWNLOAD)?.let(PlaylistDialog::Download)
                key.startsWith(PICK_FOLDERS) -> playlist(PICK_FOLDERS)?.let(PlaylistDialog::PickFolders)
                else -> null
            }
        }

        fun decodeSmart(key: String, all: List<PlaylistSummary>): SmartTarget? = when {
            key == NEW -> SmartTarget.New
            key.startsWith(EDIT) -> key.removePrefix(EDIT).toLongOrNull()?.let { id -> all.firstOrNull { it.playlist.id == id }?.let { SmartTarget.Edit(it.playlist) } }
            else -> null
        }
    }
}
