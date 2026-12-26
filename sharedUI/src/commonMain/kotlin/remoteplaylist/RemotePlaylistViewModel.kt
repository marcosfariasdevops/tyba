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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistResume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.playlistResume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WALK_TO_END_MAX_PAGES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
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
 * What a source playlist's page draws (docs/library.md). [items] is what the content gate leaves of the loaded ones, null until the first page answers,
 * [partial] says that it hides some and [hiddenBy] that it hides them all; [covers] are the pictures of the first ones it shows in clear; [cursor] is the next page's, null on the last;
 * [stalled] says that the last pages added nothing, which stops the paging too; [busy] is a page loading, [loadingAll] every page left, and [saving] a save running; [saved] is the library's copy of this playlist, null while it is not saved;
 * [error] is the text of the last failed load or save, and [moreError] that of a further page that failed, shown at the end of the rows; [loadFailed] is whether either load failed, which stops paging; [density] is the page's layout,
 * [sources] the installed extensions, which name its source, and [resume] where the playlist goes on among [items].
 */
@Immutable
internal data class RemotePlaylistUiState(
    val items: List<RemoteEntry>? = null,
    val partial: Boolean = false,
    val hiddenBy: HiddenBy? = null,
    val covers: List<String?> = emptyList(),
    val cursor: String? = null,
    val stalled: Boolean = false,
    val busy: Boolean = false,
    val loadingAll: Boolean = false,
    val saving: Boolean = false,
    val saved: Playlist? = null,
    val error: String? = null,
    val moreError: String? = null,
    val loadFailed: Boolean = false,
    val density: FeedDensity = LayoutScreen.REMOTE_PLAYLIST.default,
    val sources: InstalledSources = InstalledSources(),
    val resume: PlaylistResume? = null,
)

/** The loaded entries as the content gate leaves them: the header and its actions go by the same [shown] ones as the rows. */
private class GatedEntries(val shown: List<RemoteEntry>, val partial: Boolean, val hiddenBy: HiddenBy?, val covers: List<String?>)

private fun gated(all: List<RemoteEntry>, gate: ContentGate): GatedEntries {
    val verdicts = all.map { it to gate.visibility(it.ui.item) }
    val shown = verdicts.filter { it.second != ContentVisibility.HIDE }.map { it.first }
    // why: the page is not masked for one of its items, so a cover the gate blurs on its row is left out of the header
    val covers = verdicts.filter { it.second == ContentVisibility.SHOW }.take(PREVIEW_COUNT).map { it.first.ui.item.thumbnail }
    return GatedEntries(shown, shown.size < all.size, gate.emptiedBy(all.map { it.ui.item }), covers)
}

/**
 * A source playlist, paged through [channels], each item with its status from [itemStatus], and saved to the library as a synced playlist through
 * [playlists]; [gate] hides items from the list and from what the page plays, [actions] are the items' menu and [history] says where it goes on. The
 * playlist is the destination's [route], a Koin parameter ([remotePlaylistParameters]); the first page loads when the ViewModel is made.
 */
internal class RemotePlaylistViewModel(
    private val channels: ChannelRepository,
    private val playlists: PlaylistRepository,
    itemStatus: ItemStatusUseCase,
    actions: ItemActions,
    layout: LayoutDensityUseCase,
    sources: InstalledSourcesUseCase,
    gate: ContentGateUseCase,
    private val prefs: PrefStore,
    history: HistoryRepository,
    private val route: RemotePlaylistRoute,
) : ViewModel() {
    private val paging = MutableStateFlow(Paging())
    private val density = layout.density(LayoutScreen.REMOTE_PLAYLIST)

    private val saved = playlists.playlists()
        .map { ps -> ps.firstOrNull { it.playlist.remoteSource == route.source && it.playlist.remoteId == route.playlistId }?.playlist }
        .distinctUntilChanged()

    private val entries: Flow<GatedEntries?> = combine(paging.map { it.items }.distinctUntilChanged(), itemStatus.statuses().onStart { emit(itemStatus.statusesNow()) }, gate.gate()) { items, statuses, g ->
        items?.map { RemoteEntry(statuses.of(it.toPlayItem(route.source)), it.publishedAtMillis) }?.let { gated(it, g) }
    }

    val uiState: StateFlow<RemotePlaylistUiState> = combine(paging, entries, saved, density, sources.sources().onStart { emit(InstalledSources()) }) { p, e, s, d, i ->
        RemotePlaylistUiState(
            items = e?.shown,
            partial = e?.partial == true,
            hiddenBy = e?.hiddenBy,
            covers = e?.covers.orEmpty(),
            cursor = p.cursor,
            stalled = p.stalled,
            busy = p.loading,
            loadingAll = p.all,
            saving = p.saving,
            saved = s,
            error = p.loadError?.takeUnless { p.moreFailed } ?: p.saveError,
            moreError = p.loadError?.takeIf { p.moreFailed },
            loadFailed = p.loadError != null,
            density = d,
            sources = i,
        )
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

    /** Loads the page after the last one, when there is one; after [EMPTY_PAGES_MAX] pages that added nothing only [loadAll] goes on. */
    fun loadMore() {
        if (!paging.value.stalled) load(more = true)
    }

    /** Asks again for the further page that failed, also when the pages before it added nothing. */
    fun retryMore() = load(more = true)

    /**
     * Loads every page left, for a search or an order over all of the playlist. A failure stops it and keeps what was loaded; another call goes on from there.
     * One call loads at most [WALK_TO_END_MAX_PAGES] pages, so a source that never ends does not hold the page.
     */
    fun loadAll() {
        val s = paging.value
        if (s.all || s.cursor == null) return
        // why: a page already on its way goes on with the rest once it lands
        paging.update { it.copy(allLeft = WALK_TO_END_MAX_PAGES) }
        if (!s.loading) load(more = true)
    }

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
        if (paging.value.loading || (more && paging.value.cursor == null)) return
        paging.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            var firstPage: List<Item>? = null
            try {
                runCatchingExceptions {
                    val from = if (more) paging.value.cursor else null
                    val page = channels.remotePlaylist(route.source, route.playlistId, from)
                    if (!more) firstPage = page.items
                    paging.update { s ->
                        val followed = if (from == null) emptySet() else s.followed + from
                        // why: a source whose cursors cycle would be read, and its pages repeated, forever; the page's items are kept, its cursor is dropped
                        val next = page.nextCursor?.takeIf { it !in followed }
                        val before = if (more) s.items.orEmpty() else emptyList()
                        // why: a source may list an item twice, and the page's rows are told apart by their ids
                        val items = (before + page.items).distinctBy { it.id }
                        s.copy(
                            items = items,
                            cursor = next,
                            emptyPages = if (items.size > before.size) 0 else (if (more) s.emptyPages else 0) + 1,
                            followed = followed,
                            allLeft = if (next == null) 0 else (s.allLeft - 1).coerceAtLeast(0),
                        )
                    }
                }.onFailure { e ->
                    // why: a failed page is shown, never fatal
                    paging.update { it.copy(loadError = e.errorText(), moreFailed = more, allLeft = 0) }
                }
            } finally {
                // why: a first page that failed still leaves the error state with an empty list, never the skeleton
                paging.update { s -> s.copy(loading = false, items = s.items ?: emptyList()) }
            }
            val arrived = firstPage
            if (!more && arrived != null && arrived.isNotEmpty()) {
                majorityCardShape(arrived.map { it.cardShape })?.let { shape -> prefs.set(lastCardShapePref("remoteplaylist/${route.source}"), shape) }
            }
            if (paging.value.all) load(more = true)
        }
    }

    private data class Paging(
        val items: List<Item>? = null,
        val cursor: String? = null,
        val loading: Boolean = false,
        /** The cursors already read from, since the first page. */
        val followed: Set<String> = emptySet(),
        /** How many of the last pages added no item. */
        val emptyPages: Int = 0,
        /** How many more pages [loadAll] may ask for, one after the other; 0 while it does not run. */
        val allLeft: Int = 0,
        val saving: Boolean = false,
        val loadError: String? = null,
        val moreFailed: Boolean = false,
        val saveError: String? = null,
    ) {
        val all: Boolean get() = allLeft > 0
        val stalled: Boolean get() = emptyPages >= EMPTY_PAGES_MAX
    }

    private companion object {
        // why: the state keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a page that adds nothing leaves the end of the list in view, which asks for the next one, forever when the source always names another
        const val EMPTY_PAGES_MAX = 5
    }
}
