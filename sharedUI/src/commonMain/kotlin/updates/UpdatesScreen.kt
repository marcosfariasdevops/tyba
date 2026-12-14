package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedui.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_mark_all_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_new
import io.gitlab.marcosfariasdev.tyba.sharedui.sectionHeader
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

/** The uploads that notified, or would have, grouped by the refresh round that saw them; opening one marks it read. Its state is [viewModel]'s. */
// why: library still feeds the parts Updates shares with other screens (the View button and layout, the content gate); they leave it as those features move (#716)
@Composable
internal fun UpdatesScreen(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar, viewModel: UpdatesViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val rounds = state.rounds
    val density = rememberDensity(library.prefs, LayoutScreen.HISTORY)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)
    val unread = state.unread

    val scroll = rememberBarScroll()
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(bar.title, bar.onBack, scroll = scroll) {
            BarAction(Icons.Default.DoneAll, stringResource(Res.string.updates_mark_all_read), viewModel::markAllRead, enabled = unread > 0)
        }
        val current = rounds
        val layout = gridLayout(density, width)
        RefreshBox(state.running, viewModel::refresh) {
            when {
                current == null -> MediaGrid(layout) { loadingSkeletons(layout) }

                current.isEmpty() -> GateOrEmpty(library, StoredList.Updates) { EmptyState(Icons.Default.Notifications, stringResource(Res.string.updates_empty)) }

                else -> MediaGrid(layout, gridState) {
                    current.forEach { round ->
                        sectionHeader("round/${round.atMillis}", layout) { localizedDateTime(Instant.fromEpochMilliseconds(round.atMillis), TimeZone.currentSystemDefault(), TextLength.MEDIUM, TextLength.SHORT) }
                        items(round.entries, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { e ->
                            val item = remember(e) { e.toPlayItem() }
                            MediaEntry(
                                item,
                                {
                                    viewModel.markRead(e.source, e.itemId)
                                    onPlay(item)
                                },
                                layout,
                                badge = if (e.readAtMillis == null) stringResource(Res.string.updates_new) else null,
                            )
                        }
                    }
                }
            }
        }
    }
}
