package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moreSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHidden
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_tag_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_tag_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_failed
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * A series' genres and tags as chips (docs/library.md). A tag with an id opens its works when [browsable] (the source implements `tagged`);
 * the others only name the genre.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagChips(tags: List<Tag>, browsable: Boolean, modifier: Modifier = Modifier, open: (Tag) -> Unit) {
    if (tags.isEmpty()) return
    FlowRow(modifier.testTag("series-tags"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        tags.forEach { t ->
            if (browsable && t.id.isNotEmpty()) {
                val label = stringResource(Res.string.series_tag_open, t.name)
                AssistChip({ open(t) }, { Text(t.name) }, Modifier.semantics { contentDescription = label })
            } else {
                Surface(
                    Modifier.padding(vertical = Spacing.sm).height(32.dp),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Box(Modifier.padding(horizontal = Spacing.lg), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        Text(t.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** What the tag page asks of its ViewModel; each is one of [TagViewModel]'s functions, and [menu] is its items' menu. */
private class TagEvents(
    val onRefresh: () -> Unit,
    val onMore: () -> Unit,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
    val menu: ItemMenuEvents,
)

/** The tag page (docs/library.md): the works [route]'s source lists under the tag, from [viewModel]; a card's tap goes to [onPlay]. */
@Composable
internal fun TagScreen(route: TagRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: TagViewModel = koinViewModel(parameters = tagParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val events = remember(viewModel) { TagEvents(viewModel::refresh, viewModel::loadMore, viewModel::setDensity, viewModel::sfwOff, viewModel.menu) }
    TagContent(state, events, route, onPlay, onBack)
}

@Composable
private fun TagContent(state: TagUiState, events: TagEvents, route: TagRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit) {
    val density = state.density
    val items = state.items
    val cursor = state.cursor
    // why: onMore is a lambda parameter; the footer's effect calls the latest one
    val loadMore by rememberUpdatedState(events.onMore)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Small)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(route.name, onBack = onBack, scroll = scroll) { ViewAction(LayoutScreen.BROWSE, density, width, events.onDensity) }
            LoadingBar(state.busy)
            val d = density
            val layout = gridLayout(d, width)
            val shownItems = items?.withoutHidden({ it.item.source }, { it.item.contentRating })
            val shape = remember(items) { majorityCardShape(items.orEmpty().map { it.item.cardShape }) ?: CardShape.LANDSCAPE }
            RefreshBox(state.busy, events.onRefresh) {
                MediaGrid(layout) {
                    state.error?.let { msg ->
                        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                            Text(stringResource(CoreRes.string.series_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    val list = shownItems
                    when {
                        list == null -> if (state.error == null) loadingSkeletons(layout, shape = shape, delayed = true)

                        list.isEmpty() -> if (state.error == null) {
                            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                                GateOrEmpty(LocalContentGate.current.emptiedBy(items.orEmpty(), { it.item.source }, { it.item.contentRating }), events.onSfwOff) {
                                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.series_tag_empty), Modifier.heightIn(max = 320.dp))
                                }
                            }
                        }

                        else -> items(list, key = { it.item.itemId }, contentType = { "item" }) { ui ->
                            MediaEntry(ui, events.menu, { onPlay(ui.item) }, layout)
                        }
                    }
                    cursor?.let { more ->
                        if (items != null && state.error == null) {
                            // why: full width, so the trigger takes no grid cell and the first skeleton row starts in the first column
                            item(key = "more-trigger", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                                // why: coming into view pulls the next page, and again when it lands while the tail is still in view
                                DisposableEffect(more) {
                                    loadMore()
                                    onDispose {}
                                }
                                // why: a lazy item with no layout node misbehaves on the Android host; one pixel row keeps the trigger a real line
                                Box(Modifier.fillMaxWidth().height(1.dp))
                            }
                            moreSkeletons(layout, shape = shape)
                        }
                    }
                }
            }
        }
    }
}
