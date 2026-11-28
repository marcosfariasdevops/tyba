package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.markAllUpdatesRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.markUpdateRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.updateRounds
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_mark_all_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_new
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val roundFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

/** The uploads that notified, or would have, grouped by the refresh round that saw them; opening one marks it read. */
@Composable
internal fun UpdatesSection(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar) {
    // why: null until the first query answers, so the first frame is a skeleton and not "no updates"
    val rounds by remember { library.updateRounds() }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.HISTORY) }.collectAsState(null)
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)
    val unread = rounds?.sumOf { it.unread } ?: 0

    val scroll = rememberBarScroll()
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(bar.title, bar.onBack, scroll = scroll) {
            BarAction(Icons.Default.DoneAll, stringResource(Res.string.updates_mark_all_read), { scope.launch { library.markAllUpdatesRead() } }, enabled = unread > 0)
        }
        val current = rounds
        val layout = density?.let { gridLayout(it, width) }
        RoundRefreshBox(library) {
            when {
                layout == null -> {}

                current == null -> MediaGrid(layout) { loadingSkeletons(layout) }

                current.isEmpty() -> EmptyState(Icons.Default.Notifications, stringResource(Res.string.updates_empty))

                else -> MediaGrid(layout, gridState) {
                    current.forEach { round ->
                        sectionHeader("round/${round.atMillis}", layout) { roundFormat.format(Instant.ofEpochMilli(round.atMillis).atZone(ZoneId.systemDefault())) }
                        items(round.entries, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { e ->
                            val item = remember(e) { e.toPlayItem() }
                            MediaEntry(
                                item,
                                {
                                    scope.launch { library.markUpdateRead(e.source, e.itemId) }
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
