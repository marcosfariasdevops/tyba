package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ratingOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.upNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PLAYED_ALPHA
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePane
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwipeToRemove
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberLazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.removeWithUndo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderShift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.slots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_already
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_open_file
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_broken
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_drm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_fixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_clear_played
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_now_playing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_removed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_up_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_title
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.Buffer
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Library › Queue (docs/ui.md): the entries played and up next, with now playing beside or inside them. Its state is [viewModel]'s; an entry's
 * tap plays it through [onPlay], and now playing's opens the player through [onShowPlayer].
 */
@Composable
internal fun QueueScreen(onPlay: (PlayItem) -> Unit, onShowPlayer: () -> Unit, width: Dp, bar: SectionBar, viewModel: QueueViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // why: null until the first query answers, so the first frame is a skeleton and not "the queue is empty"
    val loaded = state.entries
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val removed = stringResource(CoreRes.string.queue_removed)
    val undo = stringResource(CoreRes.string.player_undo)
    val layout = gridLayout(FeedDensity.LIST, width, multiColumnList = false)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, gridState)

    Column(Modifier.fillMaxSize()) {
        AppBar(bar.title, bar.onBack) {
            OverflowAction { close ->
                OverflowItem(stringResource(CoreRes.string.queue_clear_played), Icons.Default.DeleteSweep, enabled = (loaded?.pointerIndex() ?: -1) > 0) {
                    close()
                    viewModel.clearPlayed()
                }
                OverflowItem(stringResource(Res.string.queue_clear), Icons.Default.ClearAll, enabled = !loaded.isNullOrEmpty()) {
                    close()
                    viewModel.askClear(true)
                }
            }
        }
        val entries = loaded
        // why: the page of what plays may be rated stricter than its row, as the mini player knows
        val current = nowPlaying?.rated()
        when {
            entries == null -> MediaGrid(layout) { loadingSkeletons(layout, delayed = true) }

            entries.isEmpty() && current == null -> GateOrEmpty(state.hiddenBy, viewModel::turnSfwOff) { EmptyState(Icons.AutoMirrored.Filled.QueueMusic, stringResource(CoreRes.string.queue_empty)) }

            else -> {
                val pointer = entries.pointerIndex()
                val pointerIsCurrent = current != null && entries.getOrNull(pointer)?.let { it.source == current.source && it.itemId == current.itemId } == true
                val playedRows = entries.take(if (pointerIsCurrent) pointer else pointer + 1)
                val upNextRows = entries.upNext()
                val indexOf = remember(entries) { entries.withIndex().associate { (i, e) -> e.id to i } }
                val rowOf = remember(state.rows) { state.rows.orEmpty().associateBy { it.entry.id } }
                val reorder = rememberLazyReorder(gridState::slots) { from, onto ->
                    indexOf[onto]?.let { to -> viewModel.move(from as Long, to) }
                }
                fun LazyGridScope.queueRows(l: GridLayout, rows: List<QueueEntry>, dim: Boolean) {
                    items(rows, key = { it.id }) { e ->
                        val i = indexOf.getValue(e.id)
                        val ui = rowOf.getValue(e.id).ui
                        val rating = nowPlaying.ratingOf(e)
                        val shown = remember(ui, rating) { MediaItemUi(ui.item.copy(contentRating = rating), ui.status, ui.queued, ui.pinnedThumbnail) }
                        val move: (Int) -> Unit = { by -> viewModel.move(e.id, i + by) }
                        Box(Modifier.reorderShift(reorder, e.id)) {
                            SwipeToRemove({ removeWithUndo(notices, scope, removed, undo, { viewModel.removeEntry(e.id) }, { viewModel.restore(e, i) }) }) {
                                MediaRow(
                                    shown,
                                    viewModel.menu,
                                    {
                                        scope.launch {
                                            viewModel.playFromQueue(e.id)
                                            onPlay(ui.item)
                                        }
                                    },
                                    Modifier.itemMotion(this@items).moveKeys(i > 0, i < entries.lastIndex, move).then(if (dim) Modifier.alpha(PLAYED_ALPHA) else Modifier),
                                    actions = listOf(ItemAction(stringResource(CoreRes.string.queue_remove), Icons.Default.Close) { viewModel.remove(e.id) }),
                                    queueActions = false,
                                    thumbnail = l.thumbnail,
                                    large = l.cardRows,
                                    trailing = { DragGrip(reorder.dragged == e.id, Modifier.reorderHandle(reorder, e.id, l.columns == 1)) },
                                    moveActions = moveActions(i > 0, i < entries.lastIndex, move),
                                )
                            }
                        }
                    }
                }
                val played: LazyGridScope.(GridLayout) -> Unit = { l -> queueRows(l, playedRows, dim = true) }
                val upNext: LazyGridScope.(GridLayout) -> Unit = { l ->
                    sectionHeader("next", l) { stringResource(CoreRes.string.queue_up_next) }
                    if (upNextRows.isEmpty()) sectionNote("none", l) { stringResource(CoreRes.string.queue_empty) }
                    queueRows(l, upNextRows, dim = false)
                }
                // why: the Queue sits inside Library's detail pane, and Material's directive reads the window, so the pane's own width decides whether now playing is a supporting pane beside the queue or a row in it
                if (current != null) {
                    SidePane(
                        width,
                        "queue",
                        "queue-now-playing-pane",
                        fallback = {
                            MediaGrid(layout, gridState) {
                                played(layout)
                                item(key = "now") {
                                    MediaRow(
                                        MediaItemUi(current),
                                        viewModel.menu,
                                        onShowPlayer,
                                        status = stringResource(CoreRes.string.queue_now_playing),
                                        statusColor = MaterialTheme.colorScheme.primary,
                                        queueActions = false,
                                        thumbnail = layout.thumbnail,
                                        large = layout.cardRows,
                                    )
                                }
                                upNext(layout)
                            }
                        },
                        main = { mainWidth ->
                            val l = gridLayout(FeedDensity.LIST, mainWidth, multiColumnList = false)
                            MediaGrid(l, gridState) {
                                played(l)
                                upNext(l)
                            }
                        },
                        side = {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.sm)) {
                                SectionHeader(stringResource(CoreRes.string.queue_now_playing))
                                MediaCard(MediaItemUi(current), viewModel.menu, onShowPlayer, large = true, queueActions = false)
                            }
                        },
                    )
                } else {
                    MediaGrid(layout, gridState) {
                        played(layout)
                        upNext(layout)
                    }
                }
            }
        }
    }

    if (state.confirmClear) {
        ConfirmDialog(
            title = stringResource(Res.string.queue_clear_title),
            confirmLabel = stringResource(CoreRes.string.common_clear),
            destructive = true,
            onConfirm = viewModel::clear,
            onDismiss = { viewModel.askClear(false) },
        )
    }
}
