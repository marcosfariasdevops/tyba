package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthYear
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FeedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GatedTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneMainOnly
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneDirective
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.weekdayDate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetPanel
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterAction
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorPane
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.MediaChips
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetName
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.family
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.quickFamily
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.rememberFilterTap
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.shownMedia
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.slug
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_no_subs
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_open_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_daily_each
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_empty_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_estimate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_hidden_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_hidden_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_hidden_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_hidden_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_list
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_month
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_sched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_search_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_show_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_show_again_named
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_started
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_today
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_tomorrow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_usual
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_week
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val SKELETON_GROUPS = 3
private const val TAG = "upcoming"

/** The narrowest pane whose bar holds the filter button; a narrower one has it at the end of the media chips. */
private val FilterInBar = 600.dp

/**
 * Upcoming, the Feed's release calendar (docs/ui.md): [viewModel]'s agenda or month under a bar that starts with the Feed's [modes]. The release picked, the day
 * picked or the filters take the supporting pane from the expanded width class; below it they are a sheet, and the day's releases follow the grid.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun UpcomingScreen(onPlay: (PlayItem) -> Unit, onOpenSubscriptions: () -> Unit, modifier: Modifier = Modifier, viewModel: UpcomingViewModel = koinViewModel(), modes: @Composable () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val shell = LocalShell.current
    val nav = shell.nav
    val expanded = shell.window.atLeastExpanded
    val actions = remember(viewModel) { viewModel.actions() }
    val events = rememberUpcomingEvents(actions, onPlay)
    val look = remember(state.sources, state.art, state.newUploads) { UpcomingLook(state.sources.installed.orEmpty(), state.art, state.newUploads) }
    val name = rememberFacetNames(look.installed)
    val filtersOpen = state.filters.draft != null
    var tap by rememberFilterTap(filtersOpen)
    val editor: @Composable ColumnScope.() -> Unit = { UpcomingFilterPanel(state.filters, tap, viewModel.filters::edit, name) }
    val month = state.view == UpcomingView.MONTH
    // why: the agenda's pane is never empty beside a list, so until a release is picked it tells of the next one
    val aside = state.details ?: if (month) null else state.agenda.firstNotNullOfOrNull { it.expected.firstOrNull() }
    val beside = expanded && (filtersOpen || month || aside != null)
    val paneShape = if (beside) MaterialTheme.shapes.large else RectangleShape
    SidePaneScaffold(
        paneDirective(shell.window, partitions = if (expanded) 2 else 1, spacer = Spacing.sm),
        if (beside) SidePaneBeside else SidePaneMainOnly,
        TAG,
        if (filtersOpen) "$TAG-filter-pane" else "$TAG-pane",
        modifier.fillMaxSize().background(if (beside) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),
        main = {
            Surface(Modifier.fillMaxSize(), shape = paneShape) {
                UpcomingMain(actions, state, look, events, name, aside.takeIf { expanded }, onOpenSubscriptions, modes)
            }
        },
        side = {
            if (filtersOpen) {
                FilterEditorPane(TAG, tap, { tap = it }, viewModel.filters::apply, viewModel.filters::reset, viewModel.filters::cancel, margin = PaddingValues(), shape = paneShape, content = editor)
            } else {
                Surface(Modifier.fillMaxSize(), shape = paneShape) { UpcomingPane(state, aside, look, events, viewModel::close) }
            }
        },
    )
    if (!expanded) {
        val details = state.details
        when {
            filtersOpen -> FilterEditorSheet(TAG, tap, { tap = it }, viewModel.filters::apply, viewModel.filters::reset, viewModel.filters::cancel, content = editor)

            details != null -> DetailsSheet(viewModel::close) { hide ->
                // why: a page opens over the sheet's place, and it would come back open over the list
                val own = UpcomingEvents(events.onOpen, events.onPlay, { hide { events.onWork(it) } }, events.onNotify, { hide(events.onNotifySettings) }, { hide { events.onHide(it) } })
                UpcomingDetails(details, look, own)
            }
        }
    }
    SideEffect(nav.upcomingFocus) {
        nav.upcomingFocus?.let(viewModel::focus)
        nav.upcomingFocus = null
    }
}

/** What the list, the month and their bar do through [viewModel], and the words of its search. */
@Stable
private class UpcomingActions(private val viewModel: UpcomingViewModel) {
    val query: String get() = viewModel.query
    val filters: FacetFilters = viewModel.filters
    val hiddenBy: Flow<HiddenBy?> = viewModel.hiddenBy
    val search: (String) -> Unit = viewModel::search
    val show: (UpcomingView) -> Unit = viewModel::show
    val turn: (Int) -> Unit = viewModel::turn
    val showToday: () -> Unit = viewModel::showToday
    val pickDay: (LocalDate) -> Unit = viewModel::pickDay
    val open: (Expected) -> Unit = viewModel::open
    val setNotify: (Subscription, Boolean) -> Unit = viewModel::setNotify
    val setShown: (Subscription, Boolean) -> Unit = viewModel::setShown
    val clearFilters: () -> Unit = viewModel::clearFilters
    val showEverything: () -> Unit = viewModel::showEverything
    val turnSfwOff: () -> Unit = viewModel::turnSfwOff
}

private fun UpcomingViewModel.actions() = UpcomingActions(this)

@Composable
private fun rememberUpcomingEvents(actions: UpcomingActions, onPlay: (PlayItem) -> Unit): UpcomingEvents {
    val nav = LocalShell.current.nav
    val notices = LocalNotices.current
    val hidden = stringResource(Res.string.feed_upcoming_hidden_done)
    val undo = stringResource(CoreRes.string.player_undo)
    return remember(actions, onPlay, nav, notices, hidden, undo) {
        UpcomingEvents(
            onOpen = actions.open,
            onPlay = { onPlay(it.toPlayItem()) },
            onWork = nav::openSubscription,
            onNotify = actions.setNotify,
            onNotifySettings = { nav.openSettings(SettingsSection.NOTIFICATIONS) },
            onHide = { follow ->
                actions.setShown(follow, false)
                notices.showLatest("upcoming-hidden", hidden, undo) { actions.setShown(follow, true) }
            },
        )
    }
}

/** What Upcoming calls the values of its filters: how sure a date is, the switch, and what every list calls the rest. */
@Composable
private fun rememberFacetNames(installed: List<InstalledExtension>): @Composable (FacetValue) -> String = remember(installed) {
    { value ->
        when {
            value == startedFacet -> stringResource(Res.string.feed_upcoming_started)
            value.kind == FacetKind.CONFIDENCE -> Confidence.entries.firstOrNull { it.name == value.id }?.let { stringResource(it.label) } ?: value.id
            else -> facetName(value, installed)
        }
    }
}

private val Confidence.label: StringResource
    get() = when (this) {
        Confidence.SCHEDULED -> Res.string.feed_upcoming_sched
        Confidence.USUAL_DAY -> Res.string.feed_upcoming_usual
        Confidence.ESTIMATE -> Res.string.feed_upcoming_estimate
    }

/** The body of the filter editor: the facets, then the switch that narrows to what the user goes on with and the one that opens up the daily row. */
@Composable
private fun UpcomingFilterPanel(state: FacetFilterState, tap: Polarity, onSet: (FacetValue, Polarity?) -> Unit, name: @Composable (FacetValue) -> String) {
    val draft = state.draft ?: return
    FacetPanel(state.offers, draft, tap, TAG, onSet, name = name)
    val status = draft.included[FacetKind.STATUS].orEmpty()
    Column(Modifier.padding(top = Spacing.md)) {
        FilterSwitch(stringResource(Res.string.feed_upcoming_started), startedFacet in status, "$TAG-filter-started") { onSet(startedFacet, if (it) Polarity.INCLUDE else null) }
        FilterSwitch(stringResource(Res.string.feed_upcoming_daily_each), dailyFacet in status, "$TAG-filter-daily") { onSet(dailyFacet, if (it) Polarity.INCLUDE else null) }
    }
}

@Composable
private fun FilterSwitch(label: String, on: Boolean, tag: String, onSet: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Switch, onValueChange = onSet).testTag(tag).padding(vertical = Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f).padding(end = Spacing.lg), style = MaterialTheme.typography.bodyLarge)
    Switch(on, null)
}

@Composable
private fun UpcomingMain(
    actions: UpcomingActions,
    state: UpcomingUiState,
    look: UpcomingLook,
    events: UpcomingEvents,
    name: @Composable (FacetValue) -> String,
    selected: Expected?,
    onOpenSubscriptions: () -> Unit,
    modes: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = maxWidth
    val margin = LocalShell.current.window.windowMargin
    val search = rememberBarSearch(actions.query, actions.search)
    val searching = rememberSearchToggle(search)
    val scroll = rememberBarScroll(if (searching.open) BarKind.Search else BarKind.Small, FeedRoute)
    val chips = state.narrowing.let { if (it.quickFamily == null) it else it.clear(FacetKind.MEDIA) }
    val names = (chips.included.values + chips.excluded.values).flatten().associateWith { name(it) }
    val applied = chips.summary { names.getValue(it) }.map { AppliedFilter(it.value, it.value.slug, it.label, it.polarity == Polarity.EXCLUDE) }
    val filterInBar = width >= FilterInBar
    val filterAction: @Composable () -> Unit = { FilterAction(applied.size, state.filters.draft != null, TAG, actions.filters::toggleEditor) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        AppBar(
            stringResource(CoreRes.string.nav_feed),
            scroll = scroll,
            lead = modes,
            filters = {
                Column {
                    Row(Modifier.fillMaxWidth().padding(end = if (filterInBar) margin else (margin - 12.dp).coerceAtLeast(0.dp)), Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            val families = state.filters.offers[FacetKind.MEDIA].orEmpty().mapNotNull { it.family }
                            if (families.isNotEmpty()) {
                                MediaChips(families, state.filters.picks.quickFamily, custom = FacetKind.MEDIA in chips.included || FacetKind.MEDIA in chips.excluded, TAG, actions.filters::pickMedia, actions.filters::toggleEditor, shownMedia = chips.shownMedia, startMargin = margin)
                            }
                        }
                        ViewButtons(state.view, actions.show)
                        if (!filterInBar) filterAction()
                    }
                    AppliedFilters(applied, TAG, actions.filters::remove, actions.clearFilters)
                }
            },
            search = search.spec(stringResource(Res.string.feed_upcoming_search), toggle = searching),
        ) {
            if (filterInBar) filterAction()
            OverflowAction { close ->
                OverflowItem(stringResource(CoreRes.string.nav_subscriptions), Icons.Outlined.Subscriptions) {
                    close()
                    onOpenSubscriptions()
                }
                OverflowItem(stringResource(Res.string.feed_upcoming_hidden_open, state.hidden.size), Icons.Outlined.VisibilityOff, enabled = state.hidden.isNotEmpty()) {
                    close()
                    showHidden = true
                }
            }
        }
        Box(Modifier.fillMaxSize().barScroll(scroll)) {
            when {
                state.following == false -> EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_subs), actionLabel = stringResource(Res.string.feed_empty_open_subscriptions), onAction = onOpenSubscriptions)
                state.view == UpcomingView.MONTH -> MonthPage(actions, state, look, events, width)
                state.calendar == null -> AgendaSkeleton(margin, datesBeside(width))
                state.agenda.isEmpty() -> NothingUpcoming(actions, applied.isNotEmpty() || state.filters.picks.quickFamily != null)
                else -> Agenda(state, look, events, datesBeside(width - margin * 2), margin, selected)
            }
        }
    }
    if (showHidden) HiddenDialog(state.hidden, look.installed, { actions.setShown(it, true) }) { showHidden = false }
}

/** The agenda or the month, as two connected icon buttons. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ViewButtons(view: UpcomingView, onShow: (UpcomingView) -> Unit) = Row(Modifier.selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    UpcomingView.entries.forEach { v ->
        val agenda = v == UpcomingView.AGENDA
        val label = stringResource(if (agenda) Res.string.feed_upcoming_list else Res.string.feed_upcoming_month)
        Tip(label) {
            ToggleButton(
                checked = v == view,
                onCheckedChange = { onShow(v) },
                modifier = Modifier.widthIn(min = 48.dp).testTag("$TAG-view-${v.name.lowercase()}").semantics { role = Role.RadioButton },
                shapes = if (agenda) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = Spacing.md),
            ) { Icon(if (agenda) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.CalendarMonth, label) }
        }
    }
}

/** The heading of a part of the agenda. */
@Composable
private fun AgendaSection.heading(): String = when (span) {
    AgendaSpan.Today -> stringResource(Res.string.feed_upcoming_today, weekdayDate(date))
    AgendaSpan.Tomorrow -> stringResource(Res.string.feed_upcoming_tomorrow, weekdayDate(date))
    AgendaSpan.Day -> weekdayDate(date)
    AgendaSpan.Week -> stringResource(Res.string.feed_upcoming_week, localizedMonthDay(date))
    AgendaSpan.LaterInMonth -> stringResource(Res.string.feed_upcoming_later, localizedMonthYear(date))
    AgendaSpan.Month -> localizedMonthYear(date).replaceFirstChar { it.uppercase() }
}

@Composable
private fun Agenda(state: UpcomingUiState, look: UpcomingLook, events: UpcomingEvents, beside: Boolean, margin: Dp, selected: Expected?) {
    val list = rememberLazyListState()
    ScrollToTopOnReselect(FeedRoute, list)
    // why: the days whose daily follows are listed; the filters' switch lists them for every day
    var openDays by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val groups = remember(state.agenda, openDays) { state.agenda.map { it to releaseRows(it.expected, it.released, it.daily, it.date.toString() in openDays) } }
    ShowPicked(state.details, groups, list)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("$TAG-agenda"), list, PaddingValues(start = margin, end = margin, bottom = Spacing.xl), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            groups.forEach { (section, rows) ->
                val at = section.date.toString()
                item(key = "heading/${section.span}/$at", contentType = "heading") { ReleaseHeading(section.heading()) }
                itemsIndexed(rows, key = { _, row -> "$at/${row.key}" }, contentType = { _, row -> row::class.simpleName }) { i, row ->
                    ReleaseRowOf(row, look, events, groupedShape(i, rows.size), beside, section.dated, selected, onDaily = { openDays = if (at in openDays) openDays - at else openDays + at })
                }
            }
        }
        ListScrollbar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** Brings the release that was opened from another page into view; one picked here is there already. */
@Composable
private fun ShowPicked(details: Expected?, groups: List<Pair<AgendaSection, List<GroupRow>>>, list: LazyListState) {
    val key = details?.let { GroupRow.Next(it).key }
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        val items = groups.flatMap { (section, rows) -> listOf(null) + rows.map { "${section.date}/${it.key}" } }
        val at = items.indexOfFirst { it != null && it.endsWith("/$key") }
        if (at >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == at }) list.scrollToItem((at - 1).coerceAtLeast(0))
    }
}

@Composable
private fun AgendaSkeleton(margin: Dp, beside: Boolean) {
    if (!rememberSkeletonDelay().value) return
    Column(Modifier.fillMaxSize().padding(horizontal = margin), Arrangement.spacedBy(2.dp)) {
        repeat(SKELETON_GROUPS) { group ->
            SkeletonLines(MaterialTheme.typography.titleSmall, Modifier.padding(top = Spacing.lg, bottom = Spacing.sm), 0.3f)
            val rows = SKELETON_GROUPS - group
            repeat(rows) { ReleaseRowSkeleton(groupedShape(it, rows), beside) }
        }
    }
}

/** Why the agenda has nothing: the search, the filters, the content gate, or nothing that has a date yet. */
@Composable
private fun NothingUpcoming(actions: UpcomingActions, narrowed: Boolean) {
    val searched = actions.query.trim()
    when {
        searched.isNotEmpty() -> EmptyState(Icons.Default.Search, stringResource(Res.string.feed_upcoming_search_empty, searched))

        narrowed -> NoMatchState(Icons.Default.FilterList, actions.showEverything)

        else -> GateOrEmpty(actions.hiddenBy.collectAsStateWithLifecycle(null).value, actions.turnSfwOff) {
            EmptyState(Icons.Outlined.CalendarMonth, stringResource(Res.string.feed_upcoming_empty), title = stringResource(Res.string.feed_upcoming_empty_title))
        }
    }
}

@Composable
private fun MonthPage(actions: UpcomingActions, state: UpcomingUiState, look: UpcomingLook, events: UpcomingEvents, width: Dp) {
    val window = LocalShell.current.window
    val margin = window.windowMargin
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = margin, end = margin, bottom = Spacing.xl)) {
            MonthBar(state, actions.turn, actions.showToday, Modifier.padding(vertical = Spacing.xs))
            MonthGrid(state, width - margin * 2, actions.pickDay)
            if (!window.atLeastExpanded) {
                ReleaseHeading(weekdayDate(state.day))
                DayReleases(state, look, events, datesBeside(width - margin * 2), slot = true)
                MonthLegend(state, Modifier.padding(top = Spacing.xl))
            }
        }
        ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** The supporting pane: the release picked, else the day picked on the grid, whose release leads to its details and back. */
@Composable
private fun UpcomingPane(state: UpcomingUiState, release: Expected?, look: UpcomingLook, events: UpcomingEvents, onClose: () -> Unit) {
    val scroll = rememberScrollState()
    val month = state.view == UpcomingView.MONTH
    BackHandler(enabled = state.details != null, onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(Spacing.lg)) {
            if (release != null) {
                if (month) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), onClose, Modifier.testTag("$TAG-day-back"))
                UpcomingDetails(release, look, events, Modifier.padding(top = if (month) 0.dp else Spacing.sm))
            } else {
                Text(weekdayDate(state.day), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                state.calendar?.days?.firstOrNull { it.date == state.day }?.let { countLine(it) }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                DayReleases(state, look, events, beside = false, slot = false, Modifier.padding(top = Spacing.lg))
                MonthLegend(state, Modifier.padding(top = Spacing.xl))
            }
        }
        ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** The release picked, on a sheet below the expanded width class. [content] gets a function that hides the sheet before it runs another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(onClose: () -> Unit, content: @Composable (hide: (() -> Unit) -> Unit) -> Unit) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onClose, Modifier.testTag("$TAG-sheet"), sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl)) {
            content { then ->
                scope.launch {
                    sheet.hide()
                    onClose()
                    then()
                }
            }
        }
    }
}

/** The follows hidden from Upcoming, each with the way back. */
@Composable
private fun HiddenDialog(hidden: List<Subscription>, installed: List<InstalledExtension>, onShow: (Subscription) -> Unit, onDismiss: () -> Unit) = AdaptiveDialog(
    stringResource(Res.string.feed_upcoming_hidden_title),
    onDismiss,
    confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_done)) } },
    tag = "$TAG-hidden",
) {
    val gate = LocalContentGate.current
    if (hidden.isEmpty()) Text(stringResource(Res.string.feed_upcoming_hidden_none))
    LazyColumn {
        items(hidden, key = { "${it.source}/${it.creatorId}" }) { follow ->
            val blurred = gate.visibility(follow) != ContentVisibility.SHOW
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
                val drawn = gate.drawn(follow)
                Avatar(drawn.name, drawn.avatar, source = follow.source)
                Column(Modifier.weight(1f)) {
                    GatedTitle(follow.name, blurred, MaterialTheme.typography.bodyLarge)
                    Text(sourceLabel(follow.source, installed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val spoken = stringResource(Res.string.feed_upcoming_show_again_named, drawn.name)
                TextButton({ onShow(follow) }, Modifier.testTag("$TAG-show-again-${follow.source}/${follow.creatorId}").semantics { contentDescription = spoken }) { Text(stringResource(Res.string.feed_upcoming_show_again)) }
            }
        }
    }
}
