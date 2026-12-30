package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_groups_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_groups_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_search
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.includes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.subscriptionsOnScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipChannelsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupTickRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.memberKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.visibility
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterBar
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilteredList
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.SuggestedLinksDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.SuggestedLinksEntry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Subscriptions (docs/ui.md): the channels and media links, narrowed by the search and the filters. Its state is [viewModel]'s. */
@Composable
fun SubscriptionsScreen(onManageGroups: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SubscriptionsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val events = SubscriptionsEvents(
        viewModel::search, viewModel::openGroups, viewModel::closeGroups, viewModel::saveGroups, viewModel::pickLink,
        viewModel::showSuggestions, viewModel::askUnsubscribe, viewModel::unsubscribe, viewModel::toggleAlwaysArchive,
        viewModel::inspect, viewModel::setDensity, viewModel::refresh, viewModel::setNotify, viewModel::setShowInInbox,
        viewModel::dismissSuggestion, viewModel::onScreen, viewModel::sortBy,
    )
    SubscriptionsContent(state, viewModel.query, viewModel.filters, events, onManageGroups, onBack, modifier)
}

/** Where the grid of follows stands when its rows, their order or the suggested links above them change. */
private class ListPlace {
    /** The person pressed or scrolled the list, so nothing may move under the finger or the cursor any more. */
    var held = false
    private var sort: SubscriptionSort? = null
    private var suggested = false

    /** Takes the list as held once it has left its start: a wheel, a key and the scrollbar scroll it with no press on it. */
    suspend fun watch(grid: LazyGridState) {
        snapshotFlow { grid.canScrollBackward }.first { it }
        held = true
    }

    /** Keeps the start of the list in view through a change; [suggests] is whether the suggested links have their entry above the first follow. */
    fun keep(grid: LazyGridState, order: SubscriptionSort, suggests: Boolean) {
        val top = grid.firstVisibleItemScrollOffset == 0 && grid.firstVisibleItemIndex == 0
        val below = grid.firstVisibleItemScrollOffset == 0 && suggested && grid.firstVisibleItemIndex == 1
        // why: the suggested links come after the list, and pushing it down would put another follow under a finger about to press; they wait above the first one
        val waits = suggests && ((top && !suggested && held) || below)
        // why: the grid follows the entry at its top by key, so a new order would carry the page off with it; one left further down stays where it is
        if (sort != null && sort != order) {
            grid.requestScrollToItem(0)
        } else if (top || below) {
            grid.requestScrollToItem(if (waits) 1 else 0)
        }
        sort = order
        suggested = suggests
    }
}

/** Calls [onPress] for each press in this, without taking it. */
private fun Modifier.onPressed(onPress: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onPress()
    }
}

/** What Subscriptions asks of its ViewModel; each is one of [SubscriptionsViewModel]'s functions. */
class SubscriptionsEvents(
    val onQuery: (String) -> Unit,
    val onGroups: (List<SubKey>, Long?) -> Unit,
    val onCloseGroups: () -> Unit,
    val onSaveGroups: (List<SubKey>, Set<Long>, Long?) -> Unit,
    val onPickLink: (SubKey?) -> Unit,
    val onSuggestions: (Boolean) -> Unit,
    val onAskUnsubscribe: (Subscription?) -> Unit,
    val onUnsubscribe: (Subscription) -> Unit,
    val onAlwaysArchive: (Subscription) -> Unit,
    val onInspect: (ChipInspect?) -> Unit,
    val onSetDensity: (FeedDensity) -> Unit,
    val onRefresh: () -> Unit,
    val onNotify: (Subscription, NotifyMode) -> Unit,
    val onShowInInbox: (Subscription, Boolean) -> Unit,
    val onDismissSuggestion: (LinkSuggestion) -> Unit,
    val onScreen: (List<Subscription>) -> Unit,
    val onSort: (SubscriptionSort) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscriptionsContent(
    state: SubscriptionsUiState,
    query: String,
    filters: FacetFilters,
    events: SubscriptionsEvents,
    onManageGroups: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    // why: null until loaded, so the first frame is not "no subscriptions"
    val loaded = state.subscriptions
    val groups = state.choices?.groups
    val memberships = state.memberships
    val extensions = state.sources.installed.orEmpty()
    val grouped = state.grouped
    val shell = LocalShell.current
    val gate = LocalContentGate.current
    val sfw = LocalSfwSwitch.current
    val suggested = remember(state.suggestions, gate) { state.suggestions.orEmpty().count { gate.visibility(it) != ContentVisibility.HIDE } }
    val d = state.density
    val gridState = rememberLazyGridState()

    val subs = loaded.orEmpty()
    val rows = remember(state.rows, gate) { state.rows.filter { gate.visibility(it) != ContentVisibility.HIDE } }
    val leftOut = state.rows.size - rows.size
    val facetLabel: @Composable (FacetValue) -> String = { subscriptionFacetName(it, groups.orEmpty(), extensions) }
    // why: under heavy load (after a big import) avatars come only for the channels on screen, once scrolling settles
    val latestRows by rememberUpdatedState(rows)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key } }.distinctUntilChanged().collectLatest { keys ->
            delay(300)
            val on = subscriptionsOnScreen(latestRows, keys.toSet())
            events.onScreen(on)
        }
    }

    val place = remember { ListPlace() }
    LaunchedEffect(gridState) { place.watch(gridState) }
    SideEffect(rows, state.sort, suggested > 0) { if (loaded != null) place.keep(gridState, state.sort, suggested > 0) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        val search = rememberBarSearch(query, events.onQuery)
        val scroll = rememberBarScroll(BarKind.Search)
        var room by remember { mutableStateOf<Dp?>(null) }
        Column(Modifier.fillMaxSize()) {
            AppBar(stringResource(CoreRes.string.nav_subscriptions), onBack, search = search.spec(stringResource(SubscriptionsRes.string.subs_search)), scroll = scroll) {
                SubscriptionsActions(state.sort, d, gridWidth(room ?: width), events.onSort, events.onSetDensity, onManageGroups)
            }
            FacetFilteredList(
                filters,
                state.filter,
                width,
                "subs",
                name = facetLabel,
                chipModifier = { value -> Modifier.inspectable(value, groups.orEmpty(), events.onInspect) },
                onRoom = { room = it },
            ) { mainWidth ->
                // why: only the list moves the bar; the editor's pane scrolling it away would change the pane's own height under the scroll
                Column(Modifier.fillMaxSize().barScroll(scroll)) {
                    FacetFilterBar(filters, state.filter, "subs", name = facetLabel)
                    RefreshBox(state.refreshing, events.onRefresh) {
                        when {
                            loaded == null -> {
                                val shown = rememberSkeletonDelay()
                                FollowGrid(d, mainWidth, rememberLazyGridState()) { items(SKELETONS, key = { it }) { if (shown.value) FollowSkeleton(d.list) } }
                            }

                            state.rows.isEmpty() && !state.narrowed -> EmptyState(Icons.Outlined.Subscriptions, stringResource(SubscriptionsRes.string.subs_empty), actionLabel = stringResource(CoreRes.string.nav_settings), onAction = { shell.nav.openSettings(SettingsSection.TRANSFER) })

                            state.rows.isEmpty() -> NoMatchState(Icons.Outlined.Subscriptions, {
                                events.onQuery("")
                                filters.clear()
                            })

                            // why: the filters and the search read names the gate hides, so what they leave may all be hidden
                            rows.isEmpty() -> GateOrEmpty(gate.followsHiddenBy(state.rows.flatMap { it.memberKeys }), { sfw.set(false) }) {}

                            else -> Box(Modifier.fillMaxSize().onPressed { place.held = true }) {
                                FollowGrid(d, mainWidth, gridState) {
                                    if (suggested > 0) item(key = "suggested", span = { GridItemSpan(maxLineSpan) }, contentType = "suggested") { SuggestedLinksEntry(suggested) { events.onSuggestions(true) } }
                                    items(rows, key = { it.key }, contentType = { "follow" }) { row -> SubscriptionEntry(row, state, events) }
                                    if (leftOut > 0) item(key = "left-out", span = { GridItemSpan(maxLineSpan) }, contentType = "left-out") { LeftOutNote(leftOut, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) }
                                }
                                ListScrollbar(gridState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                            }
                        }
                    }
                }
            }
        }
    }

    state.linkFor?.let { key -> subs.firstOrNull { it.key == key }?.let { sub -> AddToMediaLinkScreen(sub.asMember()) { events.onPickLink(null) } } }
    if (state.suggesting) state.suggestions?.let { SuggestedLinksDialog(it, state.sources, events.onDismissSuggestion) { events.onSuggestions(false) } }

    state.groupsFor?.let { keys ->
        val model = grouped
        fun matches(g: Group) = model != null && keys.any { k -> k in model.matchedOf(g.id) && g.includes(k.source, true) }
        val link = state.groupsLink
        var selected by remember(keys, link) {
            mutableStateOf(if (link != null) model?.groupsOfMediaLink(link).orEmpty().map { it.id }.toSet() else keys.flatMap { k -> memberships[k].orEmpty().map { it.id } }.toSet())
        }
        AlertDialog(
            onDismissRequest = events.onCloseGroups,
            title = { Text(stringResource(SubscriptionsRes.string.subs_groups_title), Modifier.semantics { heading() }) },
            text = {
                if (groups.isNullOrEmpty()) {
                    Text(stringResource(SubscriptionsRes.string.subs_groups_none))
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        groups.orEmpty().forEach { g ->
                            GroupTickRow(g, g.allChannels || g.id in selected, matches(g)) { selected = if (it) selected + g.id else selected - g.id }
                        }
                    }
                }
            },
            confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, { events.onSaveGroups(keys, selected, link) }) },
            dismissButton = { TextButton(events.onCloseGroups) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
    }

    state.unsubFor?.let { sub ->
        ConfirmDialog(
            title = stringResource(CoreRes.string.subs_unsub_title),
            text = stringResource(CoreRes.string.subs_unsub_body, gate.drawn(sub).name),
            confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { events.onUnsubscribe(sub) },
            onDismiss = { events.onAskUnsubscribe(null) },
        )
    }

    state.inspecting?.let { target ->
        ChipChannelsDialog(
            grouped = grouped,
            categoriesOf = state.inspectCategories,
            target = target,
            onDismiss = { events.onInspect(null) },
            onManage = { shell.nav.openGroups(it) },
        )
    }
}

/** Opens the channels of the group or category [value] on a long press or a right click of its row in the filters; any other value has none to show. */
@Composable
private fun Modifier.inspectable(value: FacetValue, groups: List<Group>, onInspect: (ChipInspect?) -> Unit): Modifier {
    val target = when (value.kind) {
        FacetKind.GROUP -> groups.firstOrNull { groupFacet(it.id) == value }?.let { ChipInspect.UserGroup(it) }
        FacetKind.SOURCE_CATEGORY -> ChipInspect.AutoCategory(value.id)
        else -> null
    } ?: return this
    return chipInspectable(target, stringResource(CoreRes.string.groups_channels)) { onInspect(target) }
}

// why: more than any window shows; the grid composes only those in view
private const val SKELETONS = 40

/** What the columns of the follows' grid fit into, out of the [width] of the page: without its margins, and less the more the text is enlarged, which asks for wider cards. */
@Composable
@ReadOnlyComposable
private fun gridWidth(width: Dp): Dp = ((width - LocalGridMargin.current * 2 + Spacing.lg) / LocalDensity.current.fontScale.coerceIn(1f, 1.5f)).coerceAtLeast(0.dp)

/** The grid of the follows in the layout [density], cards or rows, over the [width] of the page. */
@Composable
private fun FollowGrid(density: FeedDensity, width: Dp, state: LazyGridState, content: LazyGridScope.() -> Unit) {
    // why: a row has no container, so its avatar stands on the edge the cards do
    val edge = if (density.list) (LocalGridMargin.current - CARD_INSET).coerceAtLeast(0.dp) else LocalGridMargin.current
    val compact = LocalCompactWindow.current
    LazyVerticalGrid(
        GridCells.Fixed(LayoutScreen.SUBSCRIPTIONS.columnsFor(density, gridWidth(width).value.toInt(), compact)),
        Modifier.fillMaxSize(),
        state,
        contentPadding = PaddingValues(start = edge, top = Spacing.sm, end = edge, bottom = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(
            when {
                density.list -> 0.dp
                compact -> Spacing.sm
                else -> Spacing.md
            },
        ),
        content = content,
    )
}
