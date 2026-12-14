package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBySource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.looksLikeSetupError
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelBubble
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.HideSubscribedInSearchPref
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.group
import io.gitlab.marcosfariasdev.tyba.sharedui.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_no_results
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_results_head
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_search_everywhere
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_see_all_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_channels_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_channels_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_hide_subscribed
import io.gitlab.marcosfariasdev.tyba.sharedui.searchChannels
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.span
import io.gitlab.marcosfariasdev.tyba.sharedui.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.withoutSubscribed
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A search's results below the field: the channel strip, then a list grouped by source, each group's first rows and "See all N" for that source's own results
 * ([onSeeAll]). [keys] are the sources asked; with one the group shows every row. [where] names the place in the header, which offers "Search everywhere"
 * while the search is narrower than every source ([everything]).
 */
@Composable
internal fun SearchResults(
    session: BrowseViewModel,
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
    val library = LocalPlayerUi.current.library
    val shell = LocalShell.current
    val density = rememberDensity(library.prefs, LayoutScreen.SEARCH)
    val layout = gridLayout(density, env.width)
    val hide = rememberPref(library.prefs, HideSubscribedInSearchPref)
    if (st.failed.isNotEmpty()) {
        val issues = st.failed.map { (s, msg) ->
            BrowseIssue(s, env.names[s] ?: s, env.icons[s], msg, looksLikeSetupError(msg))
        }
        BrowseSourceNotices(issues, onOpenSettings = { openExtensionSettings(shell, it) })
    }
    st.error?.let {
        BrowseInlineError(it, onRetry = { session.submit(st.searched) }, tag = "search-error")
    }
    val list = st.results?.let { if (hide.value) withoutSubscribed(it, env.subs) else it }
    val gateHid = list?.let { LocalContentGate.current.emptiedBy(it, { r -> r.source }, { r -> r.item.contentRating }) }
    val channels = list?.let { searchChannels(it, env.subs, st.searched, keys, hide.value) }.orEmpty()
    var channelsOnly by remember(st.searched) { mutableStateOf(false) }
    val canWiden = !session.widened && keys.size < everything.size
    val widen = {
        session.only = null
        session.widened = true
    }
    // why: loading more pages also sets loading, so the indicator shows only for a pull
    var pulled by remember { mutableStateOf(false) }
    DisposableEffect(st.loading) {
        if (!st.loading) pulled = false
        onDispose {}
    }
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
                actionIcon = Icons.Default.TravelExplore,
            )

            list == null -> {}

            gateHid != null && channels.isEmpty() -> GateOrEmpty(library, gateHid) {}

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
                val shown = list.withoutHiddenSourced()
                val groups = groupBySource(shown, keys)
                MediaGrid(layout, session.grid) {
                    item(key = "head", span = { GridItemSpan(maxLineSpan) }, contentType = "head") {
                        Column(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
                            Text(
                                pluralStringResource(Res.plurals.browse_results_head, shown.size, shown.size, st.searched, where),
                                Modifier.padding(start = layout.inset, end = Spacing.sm),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(Modifier.fillMaxWidth().padding(start = layout.inset, end = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    hide.value,
                                    { hide.set(!hide.value) },
                                    { Text(stringResource(Res.string.search_hide_subscribed)) },
                                    leadingIcon = if (hide.value) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                                )
                                Spacer(Modifier.weight(1f))
                                if (canWiden) {
                                    TextButton(widen) {
                                        Icon(Icons.Default.TravelExplore, null, Modifier.size(ButtonDefaults.IconSize))
                                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                        Text(stringResource(Res.string.browse_search_everywhere))
                                    }
                                }
                                ViewAction(library, LayoutScreen.SEARCH, density, env.width)
                            }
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
