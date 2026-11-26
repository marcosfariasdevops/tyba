package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBySource
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A search's results below the field: the channel strip, then a list grouped by source, each group's first rows and "See all N" for that source's own results
 * ([onSeeAll]). [keys] are the sources asked; with one the group shows every row. [where] names the place in the header, which offers "Search everywhere"
 * while the search is narrower than every source ([everything]).
 */
@Composable
internal fun SearchResults(
    session: BrowseSession,
    st: SearchState,
    view: BrowseView,
    keys: List<String>,
    everything: List<String>,
    where: String,
    env: ShelfEnv,
    onSeeAll: (String) -> Unit,
) {
    val end by session.search.end.collectAsState()
    val more by session.search.more.collectAsState()
    val margin = LocalGridMargin.current
    val layout = gridLayout(FeedDensity.LIST, env.width)
    st.failed.forEach { (s, msg) ->
        Text(
            stringResource(Res.string.browse_source_failed, env.names[s] ?: s, msg),
            Modifier.padding(horizontal = margin),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    st.error?.let { Text(stringResource(Res.string.browse_failed, it), Modifier.padding(margin), color = MaterialTheme.colorScheme.error) }
    val list = st.results
    val channels = list?.let { searchChannels(it, env.subs, st.searched, keys) }.orEmpty()
    var channelsOnly by remember(st.searched) { mutableStateOf(false) }
    val canWiden = !session.widened && keys.size < everything.size
    val widen = {
        session.only = null
        session.widened = true
    }
    // why: loading more pages also sets loading, so the indicator shows only for a pull
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(st.loading) { if (!st.loading) pulled = false }
    RefreshBox(pulled && st.loading, {
        pulled = true
        session.submit(st.searched)
    }) {
        when {
            view == BrowseView.LOADING -> MediaGrid(layout) { loadingSkeletons(layout) }

            view == BrowseView.NO_RESULTS -> EmptyState(
                Icons.Default.Search,
                stringResource(Res.string.browse_no_results),
                actionLabel = if (canWiden) stringResource(Res.string.browse_search_everywhere) else null,
                onAction = widen,
            )

            list == null -> {}

            channelsOnly -> MediaGrid(layout) {
                item(key = "channels-head", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(start = margin, end = Spacing.sm, top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.search_channels_count, channels.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton({ channelsOnly = false }) { Text(stringResource(Res.string.search_channels_back)) }
                    }
                }
                items(channels, key = { "ch/${it.source}/${it.creatorId}" }) { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ChannelBubble(it, 88.dp) } }
            }

            else -> {
                val groups = groupBySource(list, keys)
                MediaGrid(layout, session.grid) {
                    item(key = "head", span = { GridItemSpan(maxLineSpan) }, contentType = "head") {
                        Row(Modifier.fillMaxWidth().padding(start = layout.inset, end = Spacing.sm, top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                pluralStringResource(Res.plurals.browse_results_head, list.size, list.size, st.searched, where),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (canWiden) TextButton(widen) { Text(stringResource(Res.string.browse_search_everywhere)) }
                        }
                    }
                    if (channels.isNotEmpty()) {
                        item(key = "channels", span = { GridItemSpan(maxLineSpan) }, contentType = "channels") {
                            ChannelStrip(channels) { channelsOnly = true }
                        }
                    }
                    groups.forEach { (source, rows) ->
                        item(key = "h/$source", span = { GridItemSpan(maxLineSpan) }, contentType = "group") {
                            val name = env.names[source] ?: source
                            Row(Modifier.fillMaxWidth().padding(start = layout.inset, end = Spacing.sm, top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                                ExtensionIcon(name, env.icons[source], 24.dp)
                                Spacer(Modifier.width(Spacing.sm))
                                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                if (groups.size > 1) TextButton({ onSeeAll(source) }) { Text(stringResource(Res.string.browse_see_all_n, rows.size)) }
                            }
                        }
                        sourcedItems(rows.take(rowsPerSource(groups.size)), layout, env, showSource = false)
                    }
                    val before = 1 + (if (channels.isNotEmpty()) 1 else 0) + groups.sumOf { (_, rows) -> 1 + rows.take(rowsPerSource(groups.size)).size }
                    pagedTail(session.search, more, end, before, layout)
                }
            }
        }
    }
}
