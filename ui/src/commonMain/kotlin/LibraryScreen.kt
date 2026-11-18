package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.core.library.clearQueue
import io.gitlab.marcosfariasdev.tyba.core.library.moveInQueue
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class LibrarySection(val label: StringResource) {
    QUEUE(Res.string.queue_title),
    HISTORY(Res.string.history_title),
    PLAYLISTS(Res.string.playlists_title),
    DOWNLOADS(Res.string.downloads_title),
}

// why: `device.` keeps it out of backups, like the layout choices
private const val SECTION_SETTING = "device.library.section"

@Composable
fun LibraryScreen(library: Library, onPlay: (PlayItem) -> Unit) {
    val scope = rememberCoroutineScope()
    // why: null until the stored section is read, so the screen never opens on Queue and then jumps
    val stored by remember {
        library.db.settings().observe(SECTION_SETTING).map { v -> LibrarySection.entries.firstOrNull { it.name == v } ?: LibrarySection.QUEUE }
    }.collectAsState(null)
    val section = stored
    if (section == null) {
        Column(Modifier.fillMaxSize()) { AppBar(stringResource(Res.string.nav_library)) }
        return
    }
    val sectionState = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val tabs = @Composable { SectionTabs(section) { scope.launch { library.db.settings().put(Setting(SECTION_SETTING, it.name)) } } }
        sectionState.SaveableStateProvider(section.name) {
            when (section) {
                LibrarySection.QUEUE -> QueueSection(library, width, tabs)
                LibrarySection.HISTORY -> HistorySection(library, onPlay, width, tabs)
                LibrarySection.PLAYLISTS -> PlaylistsSection(library, onPlay, width, tabs)
                LibrarySection.DOWNLOADS -> DownloadsSection(library, onPlay, width, tabs)
            }
        }
    }
}

@Composable
private fun SectionTabs(selected: LibrarySection, onSelect: (LibrarySection) -> Unit) {
    Row(
        Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.textMax).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        val last = LibrarySection.entries.lastIndex
        LibrarySection.entries.forEachIndexed { i, s ->
            ToggleButton(
                s == selected, { onSelect(s) }, Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    last -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                // why: four segments at 360dp leave no room for the default 16dp side padding around "Downloads"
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
    var confirmClear by remember { mutableStateOf(false) }
    val layout = GridLayout(FeedDensity.LIST, width)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.nav_library)) {
            IconAction(Icons.Default.ClearAll, stringResource(Res.string.queue_clear), { confirmClear = true }, enabled = !loaded.isNullOrEmpty())
        }
        tabs()
        val entries = loaded
        val current = nowPlaying?.item
        when {
            entries == null -> MediaGrid(layout) { loadingSkeletons(layout) }
            entries.isEmpty() && current == null -> EmptyState(Icons.AutoMirrored.Filled.QueueMusic, stringResource(Res.string.queue_empty))
            else -> MediaGrid(layout, gridState) {
                if (current != null) item(key = "now") {
                    MediaRow(
                        current, { player.expanded = true },
                        status = stringResource(Res.string.queue_now_playing), statusColor = MaterialTheme.colorScheme.primary, queueActions = false,
                    )
                }
                sectionHeader("next", layout) { stringResource(Res.string.queue_up_next) }
                if (entries.isEmpty()) sectionNote("none", layout) { stringResource(Res.string.queue_empty) }
                itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
                    val item = remember(e) { e.toPlayItem() }
                    MediaRow(
                        item, { scope.launch { library.removeFromQueue(e.id); player.open(item) } }, Modifier.animateItem(),
                        actions = listOf(ItemAction(stringResource(Res.string.queue_remove), Icons.Default.Close) { scope.launch { library.removeFromQueue(e.id) } }),
                        queueActions = false,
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
    }

    if (confirmClear) ConfirmDialog(
        title = stringResource(Res.string.queue_clear_title),
        confirmLabel = stringResource(Res.string.common_clear),
        destructive = true,
        onConfirm = { scope.launch { library.clearQueue() } },
        onDismiss = { confirmClear = false },
    )
}
