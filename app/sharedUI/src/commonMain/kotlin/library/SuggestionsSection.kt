package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.Work
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSuggestion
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barInsets
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.removeWithUndo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_again_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_comic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_empty_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_from_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_join
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_join_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_keep
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_kept
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_kept_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_kept_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_linked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_links
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_same_id
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_same_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_select
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.suggestions_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_select_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selected
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selection_clear
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** From this width of the page its rows have room for their two buttons beside them. */
internal val WideRows = 600.dp

/** The title as the page and its notices say it, masked under SFW mode's blur. */
private val SuggestionRow.title: String get() = if (blurred) suggestion.into.title.masked() else suggestion.into.title

/** What the page asks of its ViewModel about the rows of these ids. */
private class SuggestionEvents(val toggle: (String) -> Unit, val join: (Set<String>) -> Unit, val keep: (Set<String>) -> Unit, val again: (SuggestionRow) -> Unit, val open: (Work) -> Unit)

/** Library › Suggestions (docs/library.md): every "same work?" suggestion, joined or kept separate one or many at once. */
@Composable
internal fun SuggestionsScreen(width: Dp, bar: SectionBar, viewModel: SuggestionsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val wide = width >= WideRows
    val selecting = state.selected.isNotEmpty()
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val nav = LocalShell.current.nav
    val kept = stringResource(Res.string.suggestions_kept_done)
    val undo = stringResource(CoreRes.string.player_undo)
    val events = SuggestionEvents(
        toggle = viewModel::toggle,
        join = viewModel::join,
        keep = { ids ->
            var removed = emptyList<WorkSuggestion>()
            removeWithUndo(notices, scope, kept, undo, { removed = viewModel.keepSeparate(ids) }, { viewModel.suggestAgain(removed) })
        },
        again = { row ->
            scope.launch {
                val message = getString(Res.string.suggestions_again_done, row.title)
                removeWithUndo(notices, this, message, undo, { viewModel.suggestAgain(listOf(row.suggestion)) }, { viewModel.keepSeparate(row.suggestion) })
            }
        },
        open = { work -> nav.openSeries(SeriesRoute(work.home.source, work.home.seriesId, work.title, work.sources.firstOrNull()?.poster)) },
    )
    BackHandler(selecting, viewModel::clearSelection)
    Column(Modifier.fillMaxSize()) {
        if (selecting) SelectionTopBar(state.selected, wide, events, viewModel::selectAll, viewModel::clearSelection) else PageBar(bar, wide, state, viewModel::selectAll)
        FilterChips(state.filter, viewModel::setFilter)
        val rows = state.rows
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                rows == null -> {}
                rows.isEmpty() && state.filter == SuggestionFilter.KEPT -> EmptyState(Icons.Outlined.LinkOff, stringResource(Res.string.suggestions_kept_empty))
                rows.isEmpty() -> EmptyState(Icons.Outlined.Link, stringResource(Res.string.suggestions_empty_body), title = stringResource(Res.string.suggestions_empty))
                else -> SuggestionList(rows, state, wide, events)
            }
        }
        if (selecting && !wide) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(Spacing.lg), Arrangement.spacedBy(Spacing.md, Alignment.End), Alignment.CenterVertically) {
                    SelectionButtons(state.selected, events)
                }
            }
        }
    }
}

@Composable
private fun PageBar(bar: SectionBar, wide: Boolean, state: SuggestionsUiState, onSelectAll: () -> Unit) {
    val selectable = state.filter != SuggestionFilter.KEPT && !state.rows.isNullOrEmpty()
    AppBar(bar.title, bar.onBack) {
        if (!selectable) return@AppBar
        if (wide) {
            TextButton(onSelectAll) {
                Icon(Icons.Default.Check, null, Modifier.padding(end = Spacing.sm))
                Text(stringResource(CoreRes.string.series_select_all))
            }
        } else {
            OverflowAction { close ->
                OverflowItem(stringResource(CoreRes.string.series_select_all), Icons.Default.SelectAll) {
                    close()
                    onSelectAll()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(selected: Set<String>, wide: Boolean, events: SuggestionEvents, onSelectAll: () -> Unit, onClear: () -> Unit) = TopAppBar(
    title = { Text(pluralStringResource(CoreRes.plurals.series_selected, selected.size, selected.size), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    navigationIcon = { IconAction(Icons.Default.Close, stringResource(CoreRes.string.series_selection_clear), onClear) },
    actions = {
        IconAction(Icons.Default.SelectAll, stringResource(CoreRes.string.series_select_all), onSelectAll)
        if (wide) SelectionButtons(selected, events)
    },
    windowInsets = barInsets(),
    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
)

@Composable
private fun SelectionButtons(selected: Set<String>, events: SuggestionEvents) {
    TextButton({ events.keep(selected) }, Modifier.testTag("suggestions-keep")) { Text(stringResource(Res.string.suggestions_keep)) }
    Button({ events.join(selected) }, Modifier.padding(end = Spacing.sm).testTag("suggestions-join")) {
        Icon(Icons.Outlined.Link, null, Modifier.padding(end = Spacing.sm))
        Text(stringResource(Res.string.suggestions_join_count, selected.size))
    }
}

@Composable
private fun FilterChips(picked: SuggestionFilter, onPick: (SuggestionFilter) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    SuggestionFilter.entries.forEach { chip ->
        val label = when (chip) {
            SuggestionFilter.ALL -> stringResource(CoreRes.string.feed_kind_all)
            SuggestionFilter.SERIES -> stringResource(CoreRes.string.feed_kind_series)
            SuggestionFilter.COMICS -> stringResource(CoreRes.string.feed_kind_comics)
            SuggestionFilter.LINKS -> stringResource(Res.string.suggestions_links)
            SuggestionFilter.KEPT -> stringResource(Res.string.suggestions_kept)
        }
        val on = chip == picked
        FilterChip(on, { onPick(chip) }, { Text(label) }, Modifier.testTag("suggestions-filter-${chip.name}"), leadingIcon = if (on) ({ Icon(Icons.Default.Check, null) }) else null)
    }
}

@Composable
private fun SuggestionList(rows: List<SuggestionRow>, state: SuggestionsUiState, wide: Boolean, events: SuggestionEvents) {
    val list = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(horizontal = LocalGridMargin.current, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(rows, key = { it.id }) { SuggestionCard(it, state, wide, events) }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { ListScrollbar(list, Modifier.fillMaxHeight()) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionCard(row: SuggestionRow, state: SuggestionsUiState, wide: Boolean, events: SuggestionEvents) {
    val s = row.suggestion
    val kept = state.filter == SuggestionFilter.KEPT
    val on = row.id in state.selected
    val selecting = state.selected.isNotEmpty()
    val ids = setOf(row.id)
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().testTag("suggestion-card"),
        shape = MaterialTheme.shapes.large,
        color = if (on) colors.secondaryContainer else colors.surfaceContainer,
    ) {
        Row(
            Modifier.combinedClickable(
                role = if (selecting) Role.Checkbox else Role.Button,
                onLongClick = if (kept) null else ({ events.toggle(row.id) }),
                onClick = { if (selecting) events.toggle(row.id) else events.open(s.into) },
            ).padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (wide && !kept) Checkbox(on, { events.toggle(row.id) }, Modifier.semantics { contentDescription = row.title })
            Covers(row)
            Column(Modifier.weight(1f)) {
                Text(row.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(sourcesLine(s, state.names, wide), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(evidenceLine(s), style = MaterialTheme.typography.bodySmall, color = colors.tertiary)
            }
            when {
                kept && wide -> TextButton({ events.again(row) }) { Text(stringResource(Res.string.suggestions_again)) }

                wide -> if (!selecting) {
                    TextButton({ events.keep(ids) }) { Text(stringResource(Res.string.suggestions_keep)) }
                    FilledTonalButton({ events.join(ids) }, Modifier.testTag("suggestion-join")) { Text(stringResource(Res.string.suggestions_join)) }
                }

                selecting -> Checkbox(on, { events.toggle(row.id) }, Modifier.semantics { contentDescription = row.title })

                else -> RowMenu(row, kept, events)
            }
        }
    }
}

/** A row's actions on a narrow page. */
@Composable
private fun RowMenu(row: SuggestionRow, kept: Boolean, events: SuggestionEvents) = Box(Modifier.testTag("suggestion-more")) {
    OverflowAction { close ->
        if (kept) {
            OverflowItem(stringResource(Res.string.suggestions_again), Icons.Outlined.Link) {
                close()
                events.again(row)
            }
            return@OverflowAction
        }
        OverflowItem(stringResource(Res.string.suggestions_join), Icons.Outlined.Link) {
            close()
            events.join(setOf(row.id))
        }
        OverflowItem(stringResource(Res.string.suggestions_keep), Icons.Outlined.LinkOff) {
            close()
            events.keep(setOf(row.id))
        }
        Box(Modifier.testTag("suggestion-select")) {
            OverflowItem(stringResource(Res.string.suggestions_select), Icons.Default.Check) {
                close()
                events.toggle(row.id)
            }
        }
    }
}

/** The two works' covers, one over the corner of the other. */
@Composable
private fun Covers(row: SuggestionRow) = Box(Modifier.size(68.dp, 72.dp)) {
    Cover(row.suggestion.into, row.blurred, Modifier.align(Alignment.TopStart))
    Cover(row.suggestion.other, row.blurred, Modifier.align(Alignment.BottomEnd))
}

@Composable
private fun Cover(work: Work, blurred: Boolean, modifier: Modifier) {
    val main = work.sources.firstOrNull { it.key == work.home } ?: work.sources.first()
    val type = work.type ?: ContentType.VIDEO
    Thumbnail(main.poster, type, modifier.width(40.dp).sfwBlur(blurred), shape = MaterialTheme.shapes.small, aspect = 2f / 3f, blurred = blurred, itemSource = main.key.source)
}

@Composable
private fun sourcesLine(s: WorkSuggestion, names: Map<String, String>, wide: Boolean): String {
    val from = if (WorkEvidence.MEDIA_LINK in s.evidence) {
        stringResource(Res.string.suggestions_from_link)
    } else {
        (s.into.sources + s.other.sources).map { names[it.key.source] ?: it.key.source }.joinToString(" + ")
    }
    if (!wide) return from
    return when (s.into.type) {
        ContentType.VIDEO -> stringResource(Res.string.suggestions_series, from)
        ContentType.COMIC -> stringResource(Res.string.suggestions_comic, from)
        else -> from
    }
}

@Composable
private fun evidenceLine(s: WorkSuggestion): String = stringResource(
    when (s.evidence.min()) {
        WorkEvidence.MEDIA_LINK -> Res.string.suggestions_linked
        WorkEvidence.CATALOGUE_ID -> Res.string.suggestions_same_id
        WorkEvidence.TITLE -> Res.string.suggestions_same_title
    },
)
