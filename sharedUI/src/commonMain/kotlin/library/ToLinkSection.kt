package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.FindEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.LinkedWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.Looking
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.RefusedFinds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.RemovedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.WorkFind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barInsets
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_done_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_filter_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_filter_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_filter_found
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_filter_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_find_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_found
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_imported_as
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_link_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_linked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_looking
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_none_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_none_note_tap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_not_these
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_not_this
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_of
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_other_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_other_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_removed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_same_entry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_same_page
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_search_hand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_select
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_select_found
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_type_series
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.to_link_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CollectionHeading
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.scoreText
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackStatusLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_select_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selected
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selection_clear
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The size a card keeps for its checkbox, so the covers of all of them stand in one line. */
private val CheckboxSlot = 48.dp

/** The title of what the row offers, else of the work as it was imported, masked under SFW mode's blur. */
private val ToLinkRow.title: String get() = (offered?.target?.title ?: work.title).let { if (blurred) it.masked() else it }

/** What the page asks of its ViewModel, about the works of these ids or this row. */
private class ToLinkEvents(
    val toggle: (String) -> Unit,
    val link: (Set<String>) -> Unit,
    val refuse: (Set<String>) -> Unit,
    val remove: (ToLinkRow) -> Unit,
    val open: (ToLinkRow) -> Unit,
    val search: (String) -> Unit,
    val others: (String) -> Unit,
    val filter: (ToLinkFilter) -> Unit,
    val selectFound: () -> Unit,
    val clear: () -> Unit,
    val findExtensions: () -> Unit,
)

/** Library › To link (docs/library.md): the imported works without a source, linked many at once to what the extensions have, or one by one to what a search finds. */
@Composable
internal fun ToLinkScreen(width: Dp, bar: SectionBar, viewModel: ToLinkViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val wide = width >= WideRows
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val nav = LocalShell.current.nav
    val undo = stringResource(CoreRes.string.player_undo)
    var othersOf by rememberSaveable { mutableStateOf<String?>(null) }
    val linked: suspend (LinkedWorks) -> Unit = { done -> notices.showSuspending(getPluralString(Res.plurals.to_link_linked, done.count, done.count), undo) { viewModel.undo(done) } }
    val refused: suspend (RefusedFinds, Int) -> Unit = { finds, n -> notices.showSuspending(getPluralString(Res.plurals.to_link_refused, n, n), undo) { viewModel.offerAgain(finds) } }
    val removed: suspend (RemovedWork, String) -> Unit = { work, title -> notices.showSuspending(getString(Res.string.to_link_removed, title), undo) { viewModel.restore(work) } }
    val events = ToLinkEvents(
        toggle = viewModel::toggle,
        link = { ids -> viewModel.linkFound(ids, linked) },
        refuse = { ids -> scope.launch { refused(viewModel.refuse(ids), ids.size) } },
        remove = { row -> scope.launch { viewModel.remove(row.id)?.let { removed(it, row.title) } } },
        open = { row -> row.offered?.target?.let { nav.openSeries(SeriesRoute(it.source, it.seriesId, it.title, it.poster)) } },
        search = viewModel::choose,
        others = { othersOf = it },
        filter = viewModel::setFilter,
        selectFound = viewModel::selectFound,
        clear = viewModel::clearSelection,
        findExtensions = { nav.openSettings(SettingsSection.AVAILABLE) },
    )
    val choosing = state.choosing
    if (choosing == null) {
        ToLinkList(bar, wide, state, events)
    } else {
        ToLinkSearchPage(choosing, state, wide, viewModel.search, onBack = viewModel::stopChoosing, onFindExtensions = events.findExtensions) { target, from, blurred ->
            viewModel.ask(choosing.id, target, from, blurred)
        }
    }
    state.all.orEmpty().firstOrNull { it.id == othersOf && it.finds.size > 1 }?.let { row ->
        OtherSourcesDialog(row, state.names, { othersOf = null }) { find ->
            othersOf = null
            viewModel.ask(row.id, find.target, find.sourceKey, row.blurred, find.year)
        }
    }
    val pick = state.pick
    val asked = state.all.orEmpty().firstOrNull { it.id == pick?.workId }
    if (pick != null && asked != null) LinkDialog(asked, pick, state.names[pick.from] ?: pick.from, viewModel::dismissPick) { viewModel.linkPick(linked) }
}

@Composable
private fun ToLinkList(bar: SectionBar, wide: Boolean, state: ToLinkUiState, events: ToLinkEvents) {
    val selecting = state.selected.isNotEmpty()
    BackHandler(selecting, events.clear)
    Column(Modifier.fillMaxSize()) {
        if (selecting) SelectionTopBar(state.selected, wide, events) else PageBar(bar, wide, state, events)
        if (state.total > 0) FilterChips(state, events.filter)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.all == null -> {}
                state.total == 0 -> EmptyState(Icons.Default.Check, stringResource(Res.string.to_link_done_body), Modifier.testTag("to-link-done"), title = stringResource(Res.string.to_link_done))
                state.rows.isEmpty() && state.looking == null -> EmptyState(Icons.Outlined.LinkOff, stringResource(Res.string.to_link_filter_empty))
                else -> Works(state, wide, events)
            }
        }
        if (selecting && !wide) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(Spacing.lg), Arrangement.spacedBy(Spacing.md, Alignment.End), Alignment.CenterVertically) { SelectionButtons(state.selected, events) }
            }
        }
    }
}

@Composable
private fun PageBar(bar: SectionBar, wide: Boolean, state: ToLinkUiState, events: ToLinkEvents) = AppBar(bar.title, bar.onBack) {
    if (state.total == 0) return@AppBar
    if (wide && state.rows.any { it.finds.isNotEmpty() }) {
        TextButton(events.selectFound, Modifier.testTag("to-link-select-found")) {
            Icon(Icons.Default.Check, null, Modifier.padding(end = Spacing.sm))
            Text(stringResource(Res.string.to_link_select_found))
        }
    }
    OverflowAction { close ->
        OverflowItem(stringResource(Res.string.to_link_find_extensions), Icons.Default.Extension) {
            close()
            events.findExtensions()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(selected: Set<String>, wide: Boolean, events: ToLinkEvents) = TopAppBar(
    title = { Text(pluralStringResource(CoreRes.plurals.series_selected, selected.size, selected.size), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    navigationIcon = { IconAction(Icons.Default.Close, stringResource(CoreRes.string.series_selection_clear), events.clear) },
    actions = {
        IconAction(Icons.Default.SelectAll, stringResource(Res.string.to_link_select_found), events.selectFound)
        if (wide) SelectionButtons(selected, events)
    },
    windowInsets = barInsets(),
    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
)

@Composable
private fun SelectionButtons(selected: Set<String>, events: ToLinkEvents) {
    TextButton({ events.refuse(selected) }, Modifier.testTag("to-link-refuse")) { Text(stringResource(Res.string.to_link_not_these)) }
    Button({ events.link(selected) }, Modifier.padding(end = Spacing.sm).testTag("to-link-link")) {
        Icon(Icons.Outlined.Link, null, Modifier.padding(end = Spacing.sm))
        Text(stringResource(Res.string.to_link_link_count, selected.size))
    }
}

@Composable
private fun FilterChips(state: ToLinkUiState, onPick: (ToLinkFilter) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    ToLinkFilter.entries.forEach { chip ->
        val label = when (chip) {
            ToLinkFilter.ALL -> stringResource(Res.string.to_link_filter_all, state.total)
            ToLinkFilter.FOUND -> stringResource(Res.string.to_link_filter_found, state.found)
            ToLinkFilter.NO_SOURCE -> stringResource(Res.string.to_link_filter_none, state.total - state.found)
            ToLinkFilter.SERIES -> stringResource(CoreRes.string.feed_kind_series)
            ToLinkFilter.COMICS -> stringResource(CoreRes.string.feed_kind_comics)
        }
        val on = chip == state.filter
        FilterChip(on, { onPick(chip) }, { Text(label) }, Modifier.testTag("to-link-filter-${chip.name}"), leadingIcon = if (on) ({ Icon(Icons.Default.Check, null) }) else null)
    }
}

@Composable
private fun Works(state: ToLinkUiState, wide: Boolean, events: ToLinkEvents) {
    val list = rememberLazyListState()
    val (found, none) = state.rows.partition { it.finds.isNotEmpty() }
    val looking = state.looking
    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(horizontal = LocalGridMargin.current, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (looking != null) item("looking") { LookingLine(looking) }
        if (found.isNotEmpty()) {
            item("found") {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    CollectionHeading(stringResource(Res.string.to_link_found, found.size), Modifier.weight(1f))
                    if (!wide && state.selected.isEmpty()) TextButton(events.selectFound, Modifier.testTag("to-link-select-found")) { Text(stringResource(CoreRes.string.series_select_all)) }
                }
            }
            items(found, key = { it.id }) { row -> row.offered?.let { FoundCard(row, it, state, wide, events) } }
        }
        if (none.isNotEmpty()) {
            item("none") {
                Column(Modifier.padding(top = Spacing.sm), Arrangement.spacedBy(Spacing.xs)) {
                    CollectionHeading(stringResource(Res.string.to_link_none, none.size))
                    Text(stringResource(if (wide) Res.string.to_link_none_note else Res.string.to_link_none_note_tap), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(none, key = { it.id }) { NoSourceCard(it, wide, selecting = state.selected.isNotEmpty(), events) }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { ListScrollbar(list, Modifier.fillMaxHeight()) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LookingLine(looking: Looking) = Column(Modifier.fillMaxWidth().padding(bottom = Spacing.sm).testTag("to-link-looking"), Arrangement.spacedBy(Spacing.sm)) {
    Text(
        pluralStringResource(Res.plurals.to_link_looking, looking.extensions, looking.extensions, looking.done, looking.total),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LinearWavyProgressIndicator({ if (looking.total == 0) 0f else looking.done.toFloat() / looking.total }, Modifier.fillMaxWidth())
}

/** A card of the page. A long press picks it where [onLongClick] is given. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkCard(tag: String, role: Role, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable RowScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth().testTag(tag),
    shape = MaterialTheme.shapes.large,
    color = color,
) {
    Row(
        Modifier.combinedClickable(enabled = enabled, role = role, onLongClick = onLongClick, onClick = onClick).padding(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        content = content,
    )
}

/** A work that a source has: the series offered for it, what the import brought and why it is the same. */
@Composable
private fun FoundCard(row: ToLinkRow, find: WorkFind, state: ToLinkUiState, wide: Boolean, events: ToLinkEvents) {
    val on = row.id in state.selected
    val selecting = state.selected.isNotEmpty()
    val colors = MaterialTheme.colorScheme
    val pick = { events.toggle(row.id) }
    WorkCard("to-link-found", if (selecting) Role.Checkbox else Role.Button, { if (selecting) pick() else events.open(row) }, pick, color = if (on) colors.secondaryContainer else colors.surfaceContainer) {
        if (wide) Checkbox(on, { pick() }, Modifier.size(CheckboxSlot).testTag("to-link-check").semantics { contentDescription = row.title })
        Cover(find, row.blurred)
        Column(Modifier.weight(1f)) {
            Text(row.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val source = listOfNotNull(
                stringOf(find.target.type).takeIf { wide },
                state.names[find.sourceKey] ?: find.sourceKey,
                (row.finds.size - 1).takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.to_link_other_sources, it, it) },
            ).joinToString(" · ")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xl)) {
                Text(source, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Text(importedLine(row.work, row.scale), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Text(evidenceLine(row, find), style = MaterialTheme.typography.bodySmall, color = colors.tertiary)
        }
        when {
            selecting -> if (!wide) Checkbox(on, { pick() }, Modifier.testTag("to-link-check").semantics { contentDescription = row.title })

            else -> {
                if (wide) {
                    TextButton({ events.refuse(setOf(row.id)) }) { Text(stringResource(Res.string.to_link_not_this)) }
                    FilledTonalButton({ events.link(setOf(row.id)) }, Modifier.testTag("to-link-one")) { Text(stringResource(Res.string.to_link_link)) }
                }
                FoundMenu(row, events)
            }
        }
    }
}

@Composable
private fun FoundMenu(row: ToLinkRow, events: ToLinkEvents) = RowMenu { close ->
    MenuItem("link", stringResource(Res.string.to_link_link), Icons.Outlined.Link, close) { events.link(setOf(row.id)) }
    if (row.finds.size > 1) MenuItem("others", stringResource(Res.string.to_link_other_source), Icons.Default.Extension, close) { events.others(row.id) }
    MenuItem("search", stringResource(Res.string.to_link_search_hand), Icons.Default.Search, close) { events.search(row.id) }
    MenuItem("refuse", stringResource(Res.string.to_link_not_this), Icons.Default.Close, close) { events.refuse(setOf(row.id)) }
    MenuItem("select", stringResource(Res.string.to_link_select), Icons.Default.Check, close) { events.toggle(row.id) }
    MenuItem("remove", stringResource(Res.string.to_link_remove), Icons.Outlined.Delete, close) { events.remove(row) }
}

@Composable
private fun RowMenu(items: @Composable ColumnScope.(close: () -> Unit) -> Unit) = Box(Modifier.testTag("to-link-more")) { OverflowAction(items = items) }

@Composable
private fun MenuItem(tag: String, label: String, icon: ImageVector, close: () -> Unit, onClick: () -> Unit) = Box(Modifier.testTag("to-link-menu-$tag")) {
    OverflowItem(label, icon) {
        close()
        onClick()
    }
}

/** A work that no source has: what the import brought, with the way to look for it by hand. */
@Composable
private fun NoSourceCard(row: ToLinkRow, wide: Boolean, selecting: Boolean, events: ToLinkEvents) = WorkCard("to-link-none", Role.Button, { events.search(row.id) }, enabled = !selecting) {
    if (wide) Spacer(Modifier.width(CheckboxSlot))
    ImportedWork(row, wide, Modifier.weight(1f))
    if (!selecting) {
        if (wide) {
            FilledTonalButton({ events.search(row.id) }, Modifier.testTag("to-link-search")) {
                Icon(Icons.Default.Search, null, Modifier.padding(end = Spacing.sm))
                Text(stringResource(Res.string.to_link_search))
            }
        }
        RowMenu { close ->
            MenuItem("search", stringResource(Res.string.to_link_search_hand), Icons.Default.Search, close) { events.search(row.id) }
            MenuItem("remove", stringResource(Res.string.to_link_remove), Icons.Outlined.Delete, close) { events.remove(row) }
        }
    }
}

/** The work as the import brought it: its kind as an icon, its title and where the user is in it, with where it came from when [wide]. */
@Composable
internal fun ImportedWork(row: ToLinkRow, wide: Boolean, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
    val colors = MaterialTheme.colorScheme
    val type = row.work.type
    Box(Modifier.size(48.dp).background(colors.surfaceContainerHighest, MaterialTheme.shapes.small), Alignment.Center) {
        val icon = when (type) {
            ContentType.COMIC -> Icons.Outlined.AutoAwesomeMosaic
            ContentType.BOOK -> Icons.AutoMirrored.Outlined.MenuBook
            else -> Icons.Outlined.Tv
        }
        Icon(icon, null, tint = colors.onSurfaceVariant)
    }
    Column(Modifier.weight(1f)) {
        Text(if (row.blurred) row.work.title.masked() else row.work.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val line = importedLine(row.work, row.scale)
        Text(
            if (wide) listOf(stringOf(type), line, stringResource(Res.string.to_link_from, row.work.app)).joinToString(" · ") else line,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun Cover(find: WorkFind, blurred: Boolean) = Thumbnail(
    find.target.poster,
    find.target.type,
    Modifier.width(48.dp).sfwBlur(blurred),
    shape = MaterialTheme.shapes.small,
    aspect = 2f / 3f,
    blurred = blurred,
    itemSource = find.target.source,
)

/** The other series found for the work of [row], in the user's order of sources; one picked is asked about before it is linked. */
@Composable
private fun OtherSourcesDialog(row: ToLinkRow, names: Map<String, String>, onDismiss: () -> Unit, onPick: (WorkFind) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.to_link_other_source)) },
    text = {
        LazyColumn(Modifier.heightIn(max = 400.dp).testTag("to-link-others")) {
            items(row.finds.drop(1), key = { it.sourceKey }) { find ->
                ListItem(
                    { Text(if (row.blurred) find.target.title.masked() else find.target.title) },
                    Modifier.clickable(role = Role.Button) { onPick(find) },
                    supportingContent = { Text(names[find.sourceKey] ?: find.sourceKey) },
                    leadingContent = { Cover(find, row.blurred) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    },
    confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
)

/** What a work of [type] is called alone. */
@Composable
internal fun stringOf(type: ContentType): String = stringResource(if (type == ContentType.VIDEO) Res.string.to_link_type_series else typeLabel(type))

/** Where the user is in [work], as the other app had it: its status, how far, and the score in the [scale] of its type. */
@Composable
private fun importedLine(work: PendingWork, scale: ScoreScale): String {
    val total = work.total
    val progress = when {
        work.progress == 0 -> null
        total != null -> stringResource(Res.string.to_link_of, work.progress, total)
        else -> stringResource(if (work.type.readable) Res.string.to_link_read else Res.string.to_link_watched, work.progress)
    }
    return listOfNotNull(trackStatusLabel(work.status, null), progress, work.score?.let { starred(it, scale) }).joinToString(" · ")
}

/** The score as a line of text says it, with a star where the [scale] draws none itself. */
internal fun starred(score: Int, scale: ScoreScale): String = scoreText(score, scale).let { if (scale == ScoreScale.STARS_5 || scale == ScoreScale.FACES_3) it else "★$it" }

/** Why the series offered is the work, with the name it was imported under when that is another one. */
@Composable
private fun evidenceLine(row: ToLinkRow, find: WorkFind): String {
    val why = when (val e = find.evidence) {
        is FindEvidence.SameId -> stringResource(Res.string.to_link_same_entry, catalogueName(e.scheme))
        FindEvidence.SamePage -> stringResource(Res.string.to_link_same_page, row.work.app)
    }
    val name = row.work.title.takeIf { !row.blurred && !it.equals(find.target.title, ignoreCase = true) }
    return listOfNotNull(why, name?.let { stringResource(Res.string.to_link_imported_as, it) }).joinToString(" · ")
}

private fun catalogueName(scheme: String): String = TrackerService.entries.firstOrNull { it.scheme == scheme }?.title ?: if (scheme == "mangaupdates") "MangaUpdates" else scheme
