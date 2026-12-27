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
import androidx.compose.foundation.lazy.grid.LazyGridState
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.groupBySource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.looksLikeSetupError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_no_results
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_results_head
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_search_everywhere
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_see_all_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_channels_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_channels_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_hide_subscribed
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A search's results below the field: the channel strip, then a list grouped by source, each group's first rows and "See all N" for that source's own results
 * ([onSeeAll]). [keys] are the sources asked; with one the group shows every row. [where] names the place in the header, which offers "Search everywhere"
 * while the search is narrower than every source ([everything]). [filters] narrow the results loaded so far, until the next search.
 * While sources are still out ([SearchState.arriving]) what is on screen stays where it is: a late source's group and the placeholders come below.
 */
@Composable
internal fun SearchResults(
    session: SearchField,
    st: SearchState,
    view: BrowseView,
    keys: List<String>,
    everything: List<String>,
    where: String,
    env: ShelfEnv,
    density: FeedDensity,
    onDensity: (FeedDensity) -> Unit,
    hideSubscribed: Boolean,
    onHideSubscribed: (Boolean) -> Unit,
    onSfwOff: () -> Unit,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
    prefs: PrefStore? = null,
    filters: FacetFilters,
    onSeeAll: (String) -> Unit,
) {
    val end by session.search.end.collectAsStateWithLifecycle()
    val more by session.search.more.collectAsStateWithLifecycle()
    val margin = LocalGridMargin.current
    val shell = LocalShell.current
    // why: after process death the search runs again, so its first frame has no words yet and must not drop the filters that were restored
    SideEffect(st.searched) { if (st.searched.isNotEmpty()) filters.over(st.searched) }
    val layout = gridLayout(density, env.width)
    val shapeKey = "search/${keys.singleOrNull() ?: "all"}"
    val lastShape = if (prefs != null) rememberPref(prefs, lastCardShapePref(shapeKey)) else null
    val writtenFor = remember(shapeKey, st.searched) { mutableStateOf(false) }
    LaunchedEffect(shapeKey, st.searched, st.results, st.loading) {
        val results = st.results
        if (lastShape == null || st.loading || results.isNullOrEmpty() || writtenFor.value) return@LaunchedEffect
        val majority = majorityCardShape(results.map { it.item.cardShape }) ?: return@LaunchedEffect
        writtenFor.value = true
        if (lastShape.value != majority) prefs?.set(lastCardShapePref(shapeKey), majority)
    }
    val shape = lastShape?.value ?: CardShape.LANDSCAPE
    val list = st.results?.let { if (hideSubscribed) withoutSubscribed(it, env.subs) else it }
    val gate = LocalContentGate.current
    val gateHid = list?.let { gate.emptiedBy(it, { r -> r.source }, { r -> r.item.contentRating }, { r -> r.item.creator?.id }) }
    // why: a result the gate blurs or hides does not name its channel, so the strip does not name it either
    val channels = list?.let { all -> searchChannels(all.filter { gate.visibility(it.source, it.item.contentRating, it.item.creator?.id) == ContentVisibility.SHOW }, env.subs, st.searched, keys, hideSubscribed) }.orEmpty()
    var channelsOnly by remember(st.searched) { mutableStateOf(false) }
    val canWiden = !session.widened && keys.size < everything.size
    val widen = {
        session.only = null
        session.widened = true
    }
    // why: that all results so far are hidden or blurred is worth saying only once every source has answered
    val waiting = view == BrowseView.LOADING || (st.arriving && channels.isEmpty() && (gateHid != null || list.isNullOrEmpty()))
    val rowsShown = !waiting && view == BrowseView.RESULTS && !channelsOnly && (gateHid == null || channels.isNotEmpty())
    val notices = remember { NoticeHeight() }
    Box(Modifier.aboveRows(session.grid, notices, st.failed, rowsShown)) {
        if (st.failed.isNotEmpty()) {
            val issues = st.failed.map { (s, msg) ->
                BrowseIssue(s, env.names[s] ?: s, env.icons[s], msg, looksLikeSetupError(msg), st.failedCauses[s])
            }
            BrowseSourceNotices(
                issues,
                onOpenSettings = { openExtensionSettings(shell, it) },
                onRetry = { source -> if (source in st.cursors) session.search.loadMore() else session.submit(st.searched) },
                extensions = extensions,
                device = device,
            )
        }
    }
    st.error?.let {
        BrowseInlineError(
            it,
            onRetry = { session.submit(st.searched) },
            tag = "search-error",
            errorCause = st.errorCause,
            extensions = extensions,
            device = device,
        )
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
            waiting -> MediaGrid(layout) { loadingSkeletons(layout, shape = shape) }

            view == BrowseView.NO_RESULTS -> EmptyState(
                Icons.Default.Search,
                stringResource(Res.string.browse_no_results),
                actionLabel = if (canWiden) stringResource(Res.string.browse_search_everywhere) else null,
                onAction = widen,
                actionIcon = Icons.Default.TravelExplore,
            )

            list == null -> {}

            gateHid != null && channels.isEmpty() -> GateOrEmpty(gateHid, onSfwOff) {}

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
                val growing = st.arriving && keys.size > 1
                FilteredResults(shown, keys, env.names, filters, env.width, growing) { results, mainWidth ->
                    val mainLayout = gridLayout(density, mainWidth)
                    val groups = groupBySource(results.rows, (st.groups + keys).distinct())
                    val tellSeries = results.rows.tellSeries()
                    // why: a source's own page starts without these filters, so while one is on every row it leaves is here and not behind "See all"
                    // why: a group that showed every row would shrink as the next source answers, so sources still out count as one more
                    val sources = groups.size + if (growing) 1 else 0
                    val perSource = if (results.narrowed) Int.MAX_VALUE else rowsPerSource(sources)
                    val strip = if (channels.isEmpty() || results.narrowed) null else stripPlace(channels.first(), groups, env.subs, st.searched)
                    MediaGrid(mainLayout, session.grid) {
                        item(key = "head", span = { GridItemSpan(maxLineSpan) }, contentType = "head") {
                            Column(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
                                if (results.narrowed) {
                                    LoadedCount(results, Modifier.padding(start = mainLayout.inset, end = Spacing.sm))
                                } else {
                                    Text(
                                        pluralStringResource(Res.plurals.browse_results_head, shown.size, shown.size, st.searched, where),
                                        Modifier.padding(start = mainLayout.inset, end = Spacing.sm),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(Modifier.fillMaxWidth().padding(start = mainLayout.inset, end = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(
                                        hideSubscribed,
                                        { onHideSubscribed(!hideSubscribed) },
                                        { Text(stringResource(Res.string.search_hide_subscribed)) },
                                        leadingIcon = if (hideSubscribed) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                                    )
                                    Spacer(Modifier.weight(1f))
                                    if (canWiden) {
                                        TextButton(widen) {
                                            Icon(Icons.Default.TravelExplore, null, Modifier.size(ButtonDefaults.IconSize))
                                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                            Text(stringResource(Res.string.browse_search_everywhere))
                                        }
                                    }
                                    ViewAction(LayoutScreen.SEARCH, density, env.width, onDensity)
                                }
                            }
                        }
                        val channelStrip = {
                            item(key = "channels", span = { GridItemSpan(maxLineSpan) }, contentType = "channels") {
                                ChannelStrip(channels) { channelsOnly = true }
                            }
                        }
                        if (groups.isEmpty() && strip != null) channelStrip()
                        groups.forEachIndexed { i, (source, rows) ->
                            if (i == strip) channelStrip()
                            item(key = "h/$source", span = { GridItemSpan(maxLineSpan) }, contentType = "group") {
                                val name = env.names[source] ?: source
                                Row(Modifier.fillMaxWidth().padding(start = mainLayout.inset, end = Spacing.sm, top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                                    ExtensionIcon(name, env.icons[source], 24.dp)
                                    Spacer(Modifier.width(Spacing.sm))
                                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    if (sources > 1 && !results.narrowed) TextButton({ onSeeAll(source) }) { Text(stringResource(Res.string.browse_see_all_n, rows.size)) }
                                }
                            }
                            sourcedItems(rows.take(perSource), mainLayout, env, showSource = false, seriesBadge = tellSeries)
                        }
                        if (results.narrowed) {
                            if (more) narrowedTail(end, session.search::loadMore)
                            return@MediaGrid
                        }
                        val before = 1 + (if (strip != null) 1 else 0) + groups.sumOf { (_, rows) -> 1 + rows.take(perSource).size }
                        pagedTail(session.search, more, end, before, mainLayout, shape = shape)
                    }
                }
            }
        }
    }
}

/** How tall the notices over the results are, the failures they tell and whether the results were shown then. */
private class NoticeHeight {
    var height = 0
    var overRows = false
    var failed = emptyMap<String, String>()
}

/**
 * Notices of [failed] over the rows of [grid]: when they come or go while the rows are on screen, the grid scrolls by as much, so they cover the first rows
 * instead of moving all. A slow source fails when the results of the others are already being read, and a card must not move from under a finger. A card of
 * notices that the person opens or closes moves the rows as anything that opens does.
 */
private fun Modifier.aboveRows(grid: LazyGridState, notices: NoticeHeight, failed: Map<String, String>, rowsShown: Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val change = placeable.height - notices.height
    // why: reading the scroll here must not measure the notices again as the list scrolls
    Snapshot.withoutReadObservation {
        if (change != 0 && failed != notices.failed && notices.overRows && rowsShown && !grid.isScrollInProgress) {
            grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset + change)
        }
    }
    notices.height = placeable.height
    notices.overRows = rowsShown
    notices.failed = failed
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}
