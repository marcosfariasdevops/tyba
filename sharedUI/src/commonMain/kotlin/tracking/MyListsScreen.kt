package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreateExtendedFab
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FabClearance
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistNameDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Choice
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.ChoiceChips
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_blocked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_by_hand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_by_rules
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_count_by_hand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_count_by_rules
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_no_match
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_others
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_pinned
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_ready
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_sort_changed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_sort_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_sort_size
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_unpin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_works
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_create
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The narrowest card of a list: its three covers and a name, two across a phone. */
private val ListCardMin = 160.dp

/** What the cards of My lists do: open a list by its card or its name, make one, pin it, and save a ready-made one. */
internal class MyListsEvents(val open: (WorkList) -> Unit, val openNamed: (String) -> Unit, val create: suspend (String) -> String, val pin: (WorkList, Boolean) -> Unit, val save: (WorkList) -> Unit)

/**
 * Library's My lists (docs/ui.md): the user's lists of works and the ready-made ones as cards with covers, the pinned ones first, under a search, a sort and chips for what fills them. [lists] is null
 * until the works are known, and [collection] tells what is known of the works on the covers.
 */
@Composable
internal fun MyListsScreen(lists: List<WorkList>?, collection: TrackingUiState, bar: SectionBar, events: MyListsEvents, viewModel: MyListsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val search = rememberBarSearch(viewModel.query, viewModel::search)
    val searching = rememberSearchToggle(search)
    val scroll = rememberBarScroll(if (searching.open) BarKind.Search else BarKind.Small, LibraryRoute)
    val grid = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, grid)
    val shown = remember(lists, state.query, state.sort, state.filter) { lists?.filledBy(state.filter)?.named(state.query)?.inOrder(state.sort) }
    val hasLists = !lists.isNullOrEmpty()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AppBar(
                bar.title,
                bar.onBack,
                search = if (hasLists) search.spec(stringResource(Res.string.tracking_search, bar.title.replaceFirstChar { it.lowercase() }), toggle = searching) else null,
                scroll = scroll,
                under = { FillChips(lists.orEmpty(), state.filter, viewModel::fillBy) },
            ) { if (hasLists) ListSortAction(state.sort, viewModel::sortBy) }
            Box(Modifier.fillMaxSize().barScroll(scroll)) {
                when {
                    lists == null || shown == null -> Unit

                    lists.isEmpty() -> EmptyState(LibrarySection.LISTS.icon, stringResource(Res.string.lists_none))

                    shown.isEmpty() -> EmptyState(
                        LibrarySection.LISTS.icon,
                        stringResource(Res.string.lists_no_match),
                        actionLabel = stringResource(CoreRes.string.filter_clear),
                        onAction = { viewModel.search("") },
                        actionIcon = Icons.Default.ClearAll,
                    )

                    else -> ListGrid(shown, collection, grid, events)
                }
            }
        }
        CreateExtendedFab(stringResource(Res.string.lists_new), { viewModel.creating(true) })
    }
    if (state.creating) {
        PlaylistNameDialog(
            stringResource(Res.string.lists_new),
            "",
            stringResource(CoreRes.string.playlists_create),
            Icons.Default.Add,
            { name -> scope.launch { events.openNamed(events.create(name)) } },
            { viewModel.creating(false) },
            label = stringResource(Res.string.lists_name),
        )
    }
}

/** The chips that part the lists by what fills them, once there are lists of both sorts. */
@Composable
private fun FillChips(lists: List<WorkList>, picked: ListFilter, onPick: (ListFilter) -> Unit) {
    val hand = lists.count { it.kind == WorkListKind.HAND }
    if (hand == 0 || hand == lists.size) return
    val margin = LocalGridMargin.current
    val choices = listOf(
        Choice(ListFilter.ALL, stringResource(CoreRes.string.feed_kind_all), "lists-filter-ALL", lists.size),
        Choice(ListFilter.HAND, stringResource(Res.string.lists_by_hand), "lists-filter-HAND", hand, Icons.Outlined.Checklist),
        Choice(ListFilter.RULES, stringResource(Res.string.lists_by_rules), "lists-filter-RULES", lists.size - hand, Icons.Outlined.AutoAwesome),
    )
    ChoiceChips(choices, picked, onPick, startMargin = margin, endMargin = margin)
}

@Composable
private fun ListSortAction(sort: ListSort, onSort: (ListSort) -> Unit) = SortAction(
    listOf(
        SortChoice(ListSort.CHANGED, stringResource(Res.string.lists_sort_changed), "lists-sort-changed"),
        SortChoice(ListSort.NAME, stringResource(Res.string.lists_sort_name), "lists-sort-name"),
        SortChoice(ListSort.SIZE, stringResource(Res.string.lists_sort_size), "lists-sort-size"),
    ),
    sort,
    onSort,
)

@Composable
private fun ListGrid(lists: List<WorkList>, collection: TrackingUiState, state: LazyGridState, events: MyListsEvents) = Box(Modifier.fillMaxSize()) {
    val margin = LocalGridMargin.current
    val (ready, own) = lists.partition { it.kind == WorkListKind.READY }
    val (pinned, others) = own.partition { it.pinned }
    LazyVerticalGrid(
        GridCells.Adaptive(ListCardMin * fontGrowth()),
        Modifier.fillMaxSize(),
        state,
        contentPadding = PaddingValues(start = margin, end = margin, top = Spacing.sm, bottom = FabClearance),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        // why: with no pinned list there are not two groups to name
        if (pinned.isNotEmpty()) item("pinned", { GridItemSpan(maxLineSpan) }, contentType = "heading") { CollectionHeading(stringResource(Res.string.lists_pinned)) }
        items(pinned, key = { it.id }, contentType = { "list" }) { ListCard(it, collection, events) }
        if (pinned.isNotEmpty() && others.isNotEmpty()) item("others", { GridItemSpan(maxLineSpan) }, contentType = "heading") { CollectionHeading(stringResource(Res.string.lists_others), Modifier.padding(top = Spacing.sm)) }
        items(others, key = { it.id }, contentType = { "list" }) { ListCard(it, collection, events) }
        if (ready.isNotEmpty()) item("ready", { GridItemSpan(maxLineSpan) }, contentType = "heading") { CollectionHeading(stringResource(Res.string.lists_ready), Modifier.padding(top = Spacing.sm)) }
        items(ready, key = { it.id }, contentType = { "list" }) { ListCard(it, collection, events) }
    }
    ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
}

/** A list's covers, its name, how many works it holds and what fills it; a right click pins it or lets it go, or saves a ready-made one. */
@Composable
private fun ListCard(list: WorkList, collection: TrackingUiState, events: MyListsEvents) = ContextMenuBox({ close ->
    if (list.kind == WorkListKind.READY) {
        OverflowItem(stringResource(Res.string.lists_save), Icons.Outlined.BookmarkAdd) {
            close()
            events.save(list)
        }
    } else {
        PinItem(list.pinned) { pinned ->
            close()
            events.pin(list, pinned)
        }
    }
}) { right ->
    Surface({ events.open(list) }, right.fillMaxWidth().testTag("list-card"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.md)) {
            ListCovers(list, collection)
            Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(list.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (list.pinned) Icon(Icons.Default.PushPin, stringResource(Res.string.lists_pinned), Modifier.padding(start = Spacing.xs).size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (list.kind == WorkListKind.HAND) Icons.Outlined.Checklist else Icons.Outlined.AutoAwesome, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(list.summary(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** How many works a list holds and what fills it, or that this device cannot show it. */
@Composable
private fun WorkList.summary(): String = if (blocked) {
    stringResource(Res.string.lists_blocked)
} else {
    stringResource(if (kind == WorkListKind.HAND) Res.string.lists_count_by_hand else Res.string.lists_count_by_rules, pluralStringResource(Res.plurals.tracking_count_works, count, count))
}

/** The covers side by side; a place with no work to fill it stays blank, so every card is as tall as the next. */
@Composable
private fun ListCovers(list: WorkList, collection: TrackingUiState) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    val gate = LocalContentGate.current
    val shape = MaterialTheme.shapes.small
    repeat(LIST_COVERS) { i ->
        val work = list.covers.getOrNull(i)
        if (work == null) {
            Box(Modifier.weight(1f).aspectRatio(CardShape.PORTRAIT.aspect).background(MaterialTheme.colorScheme.surfaceContainerHigh, shape))
        } else {
            WorkPoster(work, collection.covers[work.source to work.seriesId], collection.visibility(gate, work) == ContentVisibility.BLUR, Modifier.weight(1f), shape)
        }
    }
}

/** The menu entry that pins a list, or lets a [pinned] one go. */
@Composable
internal fun PinItem(pinned: Boolean, onPin: (Boolean) -> Unit) = OverflowItem(stringResource(if (pinned) Res.string.lists_unpin else Res.string.lists_pin), if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin) { onPin(!pinned) }
