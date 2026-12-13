package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.runtime.collectAsState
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
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookRejection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.importLocalBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.clearPlayed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.clearQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.moveInQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playFromQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.queue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.upNext
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PLAYED_ALPHA
import io.gitlab.marcosfariasdev.tyba.sharedui.player.SwipeToRemove
import io.gitlab.marcosfariasdev.tyba.sharedui.player.removeWithUndo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_already
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_open_file
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_broken
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_drm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_refused_fixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear_played
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_now_playing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_removed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_up_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_tab
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.source
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.io.ByteArrayInputStream
import java.io.InputStream

internal enum class LibrarySection(val label: StringResource, val icon: ImageVector) {
    /** docs/library.md: the tracking lists; which status shows is the screen's own state. */
    TRACKING(Res.string.tracking_title, Icons.Outlined.CollectionsBookmark),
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

/** What a section's bar shows: its title, and a Back arrow where the sections are a separate page. */
internal class SectionBar(val title: String, val onBack: (() -> Unit)?)

// why: ADR 0014 follows Material's list-detail layout: the sections are the list pane and the chosen section is the detail pane, side by side on two-pane windows and one after the other (list, then detail, Back to the list) on one
@Composable
fun LibraryScreen(library: Library, onPlay: (PlayItem) -> Unit, modifier: Modifier = Modifier) {
    // why: the stored start section is already loaded on the first frame, so Library opens on it in one layout, with no empty bar first (#433)
    val start = rememberPref(library, StartSectionPref).value
    var picked by rememberSaveable { mutableStateOf<LibrarySection?>(null) }
    var trackStatus by rememberSaveable { mutableStateOf(TrackStatus.CURRENT) }
    var trackTag by rememberSaveable { mutableStateOf<String?>(null) }
    val section = picked ?: start
    val sectionState = rememberSaveableStateHolder()
    // why: Library opens on its start section, with the list one Back away
    var onSection by rememberSaveable { mutableStateOf(true) }
    val select = { s: LibrarySection ->
        picked = s
        onSection = true
    }
    val margin = LocalShell.current.window.windowMargin
    CompositionLocalProvider(LocalGridMargin provides margin) {
        ListDetail(
            selected = if (onSection) section else null,
            onSelect = { s -> if (s == null) onSection = false else select(s) },
            tag = "library",
            modifier = modifier,
            listWidth = Sizes.sideNav,
            anchors = LibraryPaneAnchors,
            list = {
                Column(Modifier.fillMaxSize()) {
                    val nav = LocalShell.current.nav
                    val openBookFile = rememberBookFilePicker(library) { hash, title -> nav.openSeries(SeriesRoute(LOCAL_SOURCE, hash, title)) }
                    AppBar(stringResource(Res.string.nav_library)) {
                        SfwAction(library)
                        OverflowAction { close ->
                            OverflowItem(stringResource(Res.string.local_open_file), Icons.Default.AutoStories) {
                                close()
                                openBookFile()
                            }
                        }
                    }
                    SectionList(library, section, trackStatus, trackTag, margin, select, {
                        trackStatus = it
                        trackTag = null
                        select(LibrarySection.TRACKING)
                    }) {
                        trackTag = it
                        select(LibrarySection.TRACKING)
                    }
                }
            },
            detail = { key, pane ->
                val shown = key ?: section
                val bar = SectionBar(stringResource(shown.label), pane.back)
                val width = pane.width
                sectionState.SaveableStateProvider(shown.name) {
                    when (shown) {
                        LibrarySection.TRACKING -> TrackingSection(library, trackStatus, trackTag, width, SectionBar(bar.title, pane.back)) { trackTag = it }
                        LibrarySection.UPDATES -> UpdatesSection(library, onPlay, width, bar)
                        LibrarySection.QUEUE -> QueueSection(library, width, bar)
                        LibrarySection.HISTORY -> HistorySection(library, onPlay, width, bar)
                        LibrarySection.BOOKMARKS -> BookmarksSection(library, width, bar)
                        LibrarySection.PLAYLISTS -> PlaylistsSection(library, onPlay, width, bar)
                        LibrarySection.DOWNLOADS -> DownloadsSection(library, onPlay, width, bar)
                    }
                }
            },
        )
    }
}

// why: the list pane's width snaps to the side list's width or a wider one
private val LibraryPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromStart(Sizes.sideNav),
    PaneExpansionAnchor.Offset.fromStart(320.dp),
)

@Composable
private fun SectionList(
    library: Library,
    selected: LibrarySection,
    trackStatus: TrackStatus,
    trackTag: String?,
    margin: Dp,
    onSelect: (LibrarySection) -> Unit,
    onTrack: (TrackStatus) -> Unit,
    onTag: (String) -> Unit,
) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = margin - Spacing.sm, vertical = Spacing.md).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            TrackingListItems(library, trackStatus.takeIf { selected == LibrarySection.TRACKING }, trackTag, onTrack, onTag)
            LibrarySection.entries.filter { it != LibrarySection.TRACKING }.forEach { s ->
                NavigationDrawerItem(
                    label = { Text(stringResource(s.label)) },
                    selected = s == selected,
                    onClick = { onSelect(s) },
                    icon = { Icon(s.icon, null) },
                    modifier = Modifier.semantics { role = Role.RadioButton },
                )
            }
        }
        ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun QueueSection(library: Library, width: Dp, bar: SectionBar) {
    val player = LocalPlayerUi.current
    // why: null until the first query answers, so the first frame is a skeleton and not "the queue is empty"
    val loaded by remember { library.queue() }.collectAsState(null)
    val nowPlaying by player.controller.nowPlaying.collectAsState()
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val removed = stringResource(Res.string.queue_removed)
    val undo = stringResource(Res.string.player_undo)
    var confirmClear by remember { mutableStateOf(false) }
    val layout = gridLayout(FeedDensity.LIST, width, multiColumnList = false)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    Column(Modifier.fillMaxSize()) {
        AppBar(bar.title, bar.onBack) {
            OverflowAction { close ->
                OverflowItem(stringResource(Res.string.queue_clear_played), Icons.Default.DeleteSweep, enabled = (loaded?.pointerIndex() ?: -1) > 0) {
                    close()
                    scope.launch { library.clearPlayed() }
                }
                OverflowItem(stringResource(Res.string.queue_clear), Icons.Default.ClearAll, enabled = !loaded.isNullOrEmpty()) {
                    close()
                    confirmClear = true
                }
            }
        }
        val entries = loaded
        val current = nowPlaying?.item
        when {
            entries == null -> MediaGrid(layout) { loadingSkeletons(layout) }

            entries.isEmpty() && current == null -> GateOrEmpty(library, StoredList.Queue) { EmptyState(Icons.AutoMirrored.Filled.QueueMusic, stringResource(Res.string.queue_empty)) }

            else -> {
                val pointer = entries.pointerIndex()
                val pointerIsCurrent = current != null && entries.getOrNull(pointer)?.let { it.source == current.source && it.itemId == current.itemId } == true
                val playedRows = entries.take(if (pointerIsCurrent) pointer else pointer + 1)
                val upNextRows = entries.upNext()
                val indexOf = remember(entries) { entries.withIndex().associate { (i, e) -> e.id to i } }
                val reorder = rememberLazyReorder(gridState::slots) { from, onto ->
                    indexOf[onto]?.let { to -> scope.launch { library.moveInQueue(from as Long, to) } }
                }
                fun LazyGridScope.queueRows(l: GridLayout, rows: List<QueueEntry>, dim: Boolean) {
                    items(rows, key = { it.id }) { e ->
                        val i = indexOf.getValue(e.id)
                        val item = remember(e) { e.toPlayItem() }
                        val move: (Int) -> Unit = { by -> scope.launch { library.moveInQueue(e.id, i + by) } }
                        Box(Modifier.reorderShift(reorder, e.id)) {
                            SwipeToRemove({ removeWithUndo(library, notices, scope, e, i, removed, undo) }) {
                                MediaRow(
                                    item,
                                    {
                                        scope.launch {
                                            library.playFromQueue(e.id)
                                            player.open(item)
                                        }
                                    },
                                    Modifier.itemMotion(this@items).moveKeys(i > 0, i < entries.lastIndex, move).then(if (dim) Modifier.alpha(PLAYED_ALPHA) else Modifier),
                                    actions = listOf(ItemAction(stringResource(Res.string.queue_remove), Icons.Default.Close) { scope.launch { library.removeFromQueue(e.id) } }),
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
                    sectionHeader("next", l) { stringResource(Res.string.queue_up_next) }
                    if (upNextRows.isEmpty()) sectionNote("none", l) { stringResource(Res.string.queue_empty) }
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
                                        current,
                                        { player.expanded = true },
                                        status = stringResource(Res.string.queue_now_playing),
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
                                SectionHeader(stringResource(Res.string.queue_now_playing))
                                MediaCard(current, { player.expanded = true }, large = true, queueActions = false)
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

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(Res.string.queue_clear_title),
            confirmLabel = stringResource(Res.string.common_clear),
            destructive = true,
            onConfirm = { scope.launch { library.clearQueue() } },
            onDismiss = { confirmClear = false },
        )
    }
}

private val BOOK_FILE_EXTENSIONS = setOf("epub", "fb2", "md", "markdown", "txt")

/** What importing a book file came to: the notice to show, and the imported work's id and title when it is on this device. */
internal class BookFileImport(val message: String, val hash: String?, val title: String?)

/** Imports the book file in [input] (an EPUB, FB2, Markdown or text file, docs/reader.md); a refused book is a notice, not a failure. */
internal suspend fun importBookFile(library: Library, input: InputStream, fileName: String? = null): BookFileImport = try {
    val book = library.importLocalBook(input.source(), fileName)
    BookFileImport(getString(if (book.alreadyThere) Res.string.local_already else Res.string.local_added, book.title), book.hash, book.title)
} catch (e: BookRejected) {
    val reason = when (e.reason) {
        BookRejection.DRM -> Res.string.local_refused_drm
        BookRejection.FIXED_LAYOUT -> Res.string.local_refused_fixed
        else -> Res.string.local_refused_broken
    }
    BookFileImport(getString(reason), null, null)
}

/**
 * Open a book file: a function that opens the file picker for an `.epub`, `.fb2`, `.md` or `.txt` file, imports the pick, tells the user how it went and calls [onOpen]
 * with the work's id and title. The file is read once and its place forgotten (docs/reader.md).
 */
@Composable
internal fun rememberBookFilePicker(library: Library, onOpen: (hash: String, title: String) -> Unit): () -> Unit {
    val notices = LocalNotices.current
    val runner = rememberActionRunner()
    val open by rememberUpdatedState(onOpen)
    val picker = rememberFilePickerLauncher(type = FileKitType.File(extensions = BOOK_FILE_EXTENSIONS)) { file ->
        if (file != null) {
            runner.run {
                val result = importBookFile(library, ByteArrayInputStream(file.readBytes()), file.name)
                notices.show(result.message)
                result.hash?.let { open(it, result.title.orEmpty()) }
            }
        }
    }
    return { picker.launch() }
}
