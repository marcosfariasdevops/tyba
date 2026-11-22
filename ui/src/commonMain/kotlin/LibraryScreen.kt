package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.enumPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.clearQueue
import io.gitlab.marcosfariasdev.tyba.core.library.clearPlayed
import io.gitlab.marcosfariasdev.tyba.core.library.pointerIndex
import io.gitlab.marcosfariasdev.tyba.core.library.playFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.upNext
import io.gitlab.marcosfariasdev.tyba.core.library.QueueEntry
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.ui.draw.alpha
import io.gitlab.marcosfariasdev.tyba.ui.player.SwipeToRemove
import io.gitlab.marcosfariasdev.tyba.ui.player.removeWithUndo
import io.gitlab.marcosfariasdev.tyba.ui.player.PLAYED_ALPHA
import io.gitlab.marcosfariasdev.tyba.core.library.moveInQueue
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import androidx.compose.material.icons.filled.Notifications
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class LibrarySection(val label: StringResource, val icon: ImageVector) {
    UPDATES(Res.string.updates_tab, Icons.Default.Notifications),
    HISTORY(Res.string.history_title, Icons.Default.History),
    QUEUE(Res.string.queue_title, Icons.AutoMirrored.Filled.QueueMusic),
    BOOKMARKS(Res.string.bookmarks_title, Icons.Default.Flag),
    PLAYLISTS(Res.string.playlists_title, Icons.AutoMirrored.Filled.PlaylistPlay),
    DOWNLOADS(Res.string.downloads_title, Icons.Default.Download),
}

// why: `device.` keeps it out of backups, like the layout choices
private const val START_SECTION_SETTING = "device.library.start"

/** The section Library opens on when the app starts; picking another tab lasts until the app closes. */
internal val StartSectionPref = enumPref(START_SECTION_SETTING, PrefScope.DEVICE, LibrarySection.HISTORY)

@Composable
fun LibraryScreen(library: Library, onPlay: (PlayItem) -> Unit) {
    // why: null until the start section is read, so the screen never opens on one section and then jumps
    val start by remember { library.pref(StartSectionPref) }.collectAsState(null as LibrarySection?)
    var picked by rememberSaveable { mutableStateOf<LibrarySection?>(null) }
    val section = picked ?: start
    if (section == null) {
        Column(Modifier.fillMaxSize()) { AppBar(stringResource(Res.string.nav_library)) }
        return
    }
    val sectionState = rememberSaveableStateHolder()
    val select = { s: LibrarySection -> picked = s }
    // why: on a large window the sections are a side list, so each section's filters and actions get the full row
    val side = LocalShell.current.window.atLeastLarge
    Row(Modifier.fillMaxSize()) {
        if (side) {
            SectionList(section, select)
            VerticalDivider()
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val width = maxWidth
            val tabs = @Composable { if (!side) SectionTabs(section, select) }
            sectionState.SaveableStateProvider(section.name) {
                when (section) {
                    LibrarySection.UPDATES -> UpdatesSection(library, onPlay, width, tabs)
                    LibrarySection.QUEUE -> QueueSection(library, width, tabs)
                    LibrarySection.HISTORY -> HistorySection(library, onPlay, width, tabs)
                    LibrarySection.BOOKMARKS -> BookmarksSection(library, width, tabs)
                    LibrarySection.PLAYLISTS -> PlaylistsSection(library, onPlay, width, tabs)
                    LibrarySection.DOWNLOADS -> DownloadsSection(library, onPlay, width, tabs)
                }
            }
        }
    }
}

@Composable
private fun SectionList(selected: LibrarySection, onSelect: (LibrarySection) -> Unit) {
    Column(
        Modifier.width(Sizes.sideNav).fillMaxHeight().verticalScroll(rememberScrollState()).padding(Spacing.md).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        LibrarySection.entries.forEach { s ->
            NavigationDrawerItem(
                label = { Text(stringResource(s.label)) }, selected = s == selected, onClick = { onSelect(s) },
                icon = { Icon(s.icon, null) }, modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

@Composable
private fun SectionTabs(selected: LibrarySection, onSelect: (LibrarySection) -> Unit) {
    Row(
        Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.textMax).fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        val last = LibrarySection.entries.lastIndex
        LibrarySection.entries.forEachIndexed { i, s ->
            ToggleButton(
                s == selected, { onSelect(s) }, Modifier.weight(1f).semantics { role = Role.Tab },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    last -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                // why: six segments at 360dp leave no room for the default 16dp side padding around "Downloads"
                contentPadding = PaddingValues(horizontal = Spacing.xs),
            ) { Text(stringResource(s.label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun QueueSection(library: Library, width: Dp, tabs: @Composable () -> Unit) {
    val player = LocalPlayerUi.current
    // why: null until the first query answers, so the first frame is a skeleton and not "the queue is empty"
    val loaded by remember { library.queue() }.collectAsState(null)
    val nowPlaying by player.controller.nowPlaying.collectAsState()
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val removed = stringResource(Res.string.queue_removed)
    val undo = stringResource(Res.string.player_undo)
    var confirmClear by remember { mutableStateOf(false) }
    val layout = GridLayout(FeedDensity.LIST, width, multiColumnList = false)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.nav_library)) {
            BarAction(Icons.Default.DeleteSweep, stringResource(Res.string.queue_clear_played), { scope.launch { library.clearPlayed() } }, enabled = (loaded?.pointerIndex() ?: -1) > 0)
            BarAction(Icons.Default.ClearAll, stringResource(Res.string.queue_clear), { confirmClear = true }, enabled = !loaded.isNullOrEmpty())
        }
        tabs()
        val entries = loaded
        val current = nowPlaying?.item
        when {
            entries == null -> MediaGrid(layout) { loadingSkeletons(layout) }
            entries.isEmpty() && current == null -> EmptyState(Icons.AutoMirrored.Filled.QueueMusic, stringResource(Res.string.queue_empty))
            else -> {
                val pointer = entries.pointerIndex()
                val pointerIsCurrent = current != null && entries.getOrNull(pointer)?.let { it.source == current.source && it.itemId == current.itemId } == true
                val playedRows = entries.take(if (pointerIsCurrent) pointer else pointer + 1)
                val upNextRows = entries.upNext()
                fun LazyGridScope.queueRows(l: GridLayout, rows: List<QueueEntry>, dim: Boolean) {
                    items(rows, key = { it.id }) { e ->
                        val i = entries.indexOf(e)
                        val item = remember(e) { e.toPlayItem() }
                        SwipeToRemove({ removeWithUndo(library, notices, scope, e, i, removed, undo) }) {
                            MediaRow(
                                item, { scope.launch { library.playFromQueue(e.id); player.open(item) } },
                                itemMotion().then(if (dim) Modifier.alpha(PLAYED_ALPHA) else Modifier),
                                actions = listOf(ItemAction(stringResource(Res.string.queue_remove), Icons.Default.Close) { scope.launch { library.removeFromQueue(e.id) } }),
                                queueActions = false, thumbnail = l.thumbnail, large = l.cardRows,
                                trailing = {
                                    ReorderButtons(
                                        canUp = i > 0, canDown = i < entries.lastIndex,
                                        onUp = { scope.launch { library.moveInQueue(e.id, i - 1) } },
                                        onDown = { scope.launch { library.moveInQueue(e.id, i + 1) } },
                                    )
                                },
                            )
                        }
                    }
                }
                val played: LazyGridScope.(GridLayout) -> Unit = { l -> queueRows(l, playedRows, dim = true) }
                val upNext: LazyGridScope.(GridLayout) -> Unit = { l ->
                    sectionHeader("next", l) { stringResource(Res.string.queue_up_next) }
                    if (upNextRows.isEmpty()) sectionNote("none", l) { stringResource(Res.string.queue_empty) }
                    queueRows(l, upNextRows, dim = false)
                }
                if (current != null && width >= Sizes.twoPane) Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(Spacing.sm)) {
                        SectionHeader(stringResource(Res.string.queue_now_playing))
                        MediaCard(
                            current, { player.expanded = true }, Modifier.widthIn(max = Sizes.singleCardMax),
                            large = true, queueActions = false,
                        )
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val l = GridLayout(FeedDensity.LIST, maxWidth, multiColumnList = false)
                        MediaGrid(l, gridState) { played(l); upNext(l) }
                    }
                } else MediaGrid(layout, gridState) {
                    played(layout)
                    if (current != null) item(key = "now") {
                        MediaRow(
                            current, { player.expanded = true },
                            status = stringResource(Res.string.queue_now_playing), statusColor = MaterialTheme.colorScheme.primary, queueActions = false,
                            thumbnail = layout.thumbnail, large = layout.cardRows,
                        )
                    }
                    upNext(layout)
                }
            }
        }
    }

    if (confirmClear) ConfirmDialog(
        title = stringResource(Res.string.queue_clear_title),
        confirmLabel = stringResource(Res.string.common_clear),
        destructive = true,
        onConfirm = { scope.launch { library.clearQueue() } },
        onDismiss = { confirmClear = false },
    )
}
