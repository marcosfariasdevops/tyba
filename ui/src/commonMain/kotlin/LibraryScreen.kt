package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.enumPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffold
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.ui.graphics.vector.ImageVector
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

/** What a section's bar shows: its title, and a Back arrow where the sections are a separate page. */
internal class SectionBar(val title: String, val onBack: (() -> Unit)?)

// why: ADR 0046 follows Material's list-detail layout: the sections are the list pane and the chosen section is the detail pane, side by side on two-pane windows and one after the other (list, then detail, Back to the list) on one
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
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
    val scope = rememberCoroutineScope()
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val multiPane = directive.maxHorizontalPartitions > 1
    // why: Library opens on its start section, with the list one Back away
    val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>(
        scaffoldDirective = directive,
        initialDestinationHistory = listOf(
            ThreePaneScaffoldDestinationItem<Nothing>(ListDetailPaneScaffoldRole.List),
            ThreePaneScaffoldDestinationItem<Nothing>(ListDetailPaneScaffoldRole.Detail),
        ),
    )
    val select = { s: LibrarySection ->
        picked = s
        scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail) }
        Unit
    }
    BackHandler(enabled = navigator.canNavigateBack()) { scope.launch { navigator.navigateBack() } }
    val margin = LocalShell.current.window.windowMargin
    CompositionLocalProvider(LocalGridMargin provides margin) {
        ListDetailPaneScaffold(
            directive = directive,
            value = navigator.scaffoldValue,
            listPane = {
                AnimatedPane(Modifier.preferredWidth(Sizes.sideNav).testTag("library-list-pane")) {
                    Column(Modifier.fillMaxSize()) {
                        AppBar(stringResource(Res.string.nav_library))
                        SectionList(section, margin, select)
                    }
                }
            },
            detailPane = {
                AnimatedPane(Modifier.testTag("library-detail-pane")) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val width = maxWidth
                        val bar = SectionBar(
                            stringResource(section.label),
                            if (multiPane) null else ({ scope.launch { navigator.navigateBack() }; Unit }),
                        )
                        sectionState.SaveableStateProvider(section.name) {
                            when (section) {
                                LibrarySection.UPDATES -> UpdatesSection(library, onPlay, width, bar)
                                LibrarySection.QUEUE -> QueueSection(library, width, bar)
                                LibrarySection.HISTORY -> HistorySection(library, onPlay, width, bar)
                                LibrarySection.BOOKMARKS -> BookmarksSection(library, width, bar)
                                LibrarySection.PLAYLISTS -> PlaylistsSection(library, onPlay, width, bar)
                                LibrarySection.DOWNLOADS -> DownloadsSection(library, onPlay, width, bar)
                            }
                        }
                    }
                }
            },
            paneExpansionState = rememberPaneExpansionState(keyProvider = navigator.scaffoldValue, anchors = LibraryPaneAnchors),
            paneExpansionDragHandle = { state ->
                val interaction = remember { MutableInteractionSource() }
                VerticalDragHandle(
                    Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("library-pane-handle"),
                    interactionSource = interaction,
                )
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
private fun SectionList(selected: LibrarySection, margin: Dp, onSelect: (LibrarySection) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = margin - Spacing.sm, vertical = Spacing.md).selectableGroup(),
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

private val NowPlayingBeside = ThreePaneScaffoldValue(PaneAdaptedValue.Expanded, PaneAdaptedValue.Expanded, PaneAdaptedValue.Hidden)

// why: the now-playing pane snaps to the same widths as the Feed's View pane and the player's panel
private val QueuePaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromEnd(Sizes.sidePanel),
    PaneExpansionAnchor.Offset.fromEnd(480.dp),
    PaneExpansionAnchor.Offset.fromEnd(Sizes.sidePanelMax),
)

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
                OverflowItem(stringResource(Res.string.queue_clear_played), Icons.Default.DeleteSweep, enabled = (loaded?.pointerIndex() ?: -1) > 0) { close(); scope.launch { library.clearPlayed() } }
                OverflowItem(stringResource(Res.string.queue_clear), Icons.Default.ClearAll, enabled = !loaded.isNullOrEmpty()) { close(); confirmClear = true }
            }
        }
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
                // why: the Queue sits inside Library's detail pane, and Material's directive reads the window, so the pane's own width decides whether now playing is a supporting pane beside the queue or a row in it
                if (current != null && paneSizeClass(width).atLeastExpanded) {
                    val directive = calculatePaneScaffoldDirective(paneAdaptiveInfo(width)).copy(maxHorizontalPartitions = 2)
                    SupportingPaneScaffold(
                        directive = directive,
                        value = remember { NowPlayingBeside },
                        mainPane = {
                            AnimatedPane(Modifier.testTag("queue-main-pane")) {
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    val l = gridLayout(FeedDensity.LIST, maxWidth, multiColumnList = false)
                                    MediaGrid(l, gridState) { played(l); upNext(l) }
                                }
                            }
                        },
                        supportingPane = {
                            AnimatedPane(Modifier.preferredWidth(Sizes.sidePanel).testTag("queue-now-playing-pane")) {
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.sm)) {
                                    SectionHeader(stringResource(Res.string.queue_now_playing))
                                    MediaCard(current, { player.expanded = true }, large = true, queueActions = false)
                                }
                            }
                        },
                        paneExpansionState = rememberPaneExpansionState(keyProvider = NowPlayingBeside, anchors = QueuePaneAnchors),
                        paneExpansionDragHandle = { state ->
                            val interaction = remember { MutableInteractionSource() }
                            VerticalDragHandle(
                                Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("queue-pane-handle"),
                                interactionSource = interaction,
                            )
                        },
                    )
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
