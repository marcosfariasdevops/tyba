package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_any_date
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear_filters
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_count_of
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_description
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_empty_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_error
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_error_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_filters
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_none_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_none_filters
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_none_filters_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_pair
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_provider
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_search
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_type
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.HistoryOrder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DelayedSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalVoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoicePanel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextAndVoice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.searchTrailing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLanguageName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_what
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_today
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_yesterday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_newest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_oldest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** The search and the filters, which stay in view, over the entries by day or what stands in their place. [wide]: the details are beside the list, not in its place. */
@Composable
internal fun HistoryList(state: TranslationHistoryState, events: TranslationHistoryEvents, listState: LazyListState, wide: Boolean, onWhat: () -> Unit) {
    val gate = LocalContentGate.current
    val sfw = LocalSfwSwitch.current
    val rows = remember(state.page, gate) { state.page.entries.filter { gate.visibilityOf(it) != ContentVisibility.HIDE } }
    val none = state.page.entries.isEmpty()
    when {
        state.failed -> EmptyState(
            Icons.Default.Warning,
            stringResource(SettingsRes.string.ai_history_error_body),
            actionLabel = stringResource(CoreRes.string.error_try_again),
            onAction = events::retry,
            title = stringResource(SettingsRes.string.ai_history_error),
        )

        state.page.total == 0 && !state.loading -> EmptyState(
            Icons.Default.Translate,
            stringResource(SettingsRes.string.ai_history_empty_body),
            actionLabel = stringResource(CoreRes.string.ai_what),
            onAction = onWhat,
            title = stringResource(SettingsRes.string.ai_history_empty),
        )

        else -> Column(Modifier.fillMaxSize()) {
            SearchField(state.filter.query, events::search, Modifier.padding(horizontal = LocalGridMargin.current))
            FilterChips(state, events, wide)
            when {
                // why: with no filter only a page that is still to be read again is empty here
                none && (state.loading || state.filter == HistoryFilter()) -> DelayedSkeleton { HistorySkeleton(wide) }

                none -> NothingFound(state.filter, events)

                // why: with more to read, a row the gate lets through may still come
                rows.isEmpty() && !state.page.hasMore -> GateOrEmpty(gate.emptiedBy(state.page.entries, { it.source }, { it.contentRating }, { it.creatorId }, { true }), { sfw.set(false) }) {}

                else -> {
                    LoadingBar(state.loading)
                    Entries(state, rows, events, listState, wide)
                }
            }
        }
    }
}

@Composable
private fun NothingFound(filter: HistoryFilter, events: TranslationHistoryEvents) {
    val query = filter.query.trim()
    if (query.isEmpty()) {
        EmptyState(
            Icons.Default.Search,
            stringResource(SettingsRes.string.ai_history_none_filters_body),
            actionLabel = stringResource(SettingsRes.string.ai_history_clear_filters),
            onAction = { events.applyFilter(HistoryFilter()) },
            title = stringResource(SettingsRes.string.ai_history_none_filters),
        )
    } else {
        EmptyState(
            Icons.Default.Search,
            stringResource(SettingsRes.string.ai_history_none_body),
            actionLabel = stringResource(CoreRes.string.search_clear),
            onAction = { events.applyFilter(filter.copy(query = "")) },
            title = stringResource(SettingsRes.string.ai_history_none, query),
        )
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    val input = rememberTextAndVoice(query, onValueChange = onQuery)
    Column(modifier) {
        TextField(
            input.text.shown(query),
            input.text::typed,
            Modifier.fillMaxWidth().testTag("history-search"),
            placeholder = { Text(stringResource(SettingsRes.string.ai_history_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = searchTrailing(input.voice, LocalVoiceTyping.current != null, query, { onQuery("") }),
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = container,
                unfocusedContainerColor = container,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        VoicePanel(input.voice, Modifier.padding(top = Spacing.sm))
    }
}

/** The filters in use, each with a way to remove it, then the ones that can be set, which open the editor. */
@Composable
private fun FilterChips(state: TranslationHistoryState, events: TranslationHistoryEvents, wide: Boolean) {
    val filter = state.filter
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
        Arrangement.spacedBy(Spacing.sm),
        Alignment.CenterVertically,
    ) {
        filter.dates?.let { AppliedChip(datesLabel(it)) { events.applyFilter(filter.copy(dates = null)) } }
        filter.providerId?.let { id -> AppliedChip(state.facets.providers.firstOrNull { it.id == id }?.name ?: id) { events.applyFilter(filter.copy(providerId = null)) } }
        filter.model?.let { AppliedChip(it) { events.applyFilter(filter.copy(model = null)) } }
        filter.key?.let { AppliedChip(keyLabel(it)) { events.applyFilter(filter.copy(key = null)) } }
        filter.field?.let { AppliedChip(fieldsLabel(it)) { events.applyFilter(filter.copy(field = null)) } }
        filter.work?.let { AppliedChip(workLabel(it)) { events.applyFilter(filter.copy(work = null)) } }
        // why: with every part set no other chip opens the editor
        val full = filter.dates != null && filter.providerId != null && filter.model != null && filter.key != null && filter.work != null
        if (!wide || full) {
            FilterChip(
                false,
                events::editFilters,
                { Text(stringResource(SettingsRes.string.ai_history_filters)) },
                Modifier.testTag("history-filter-chip"),
                trailingIcon = { Icon(Icons.Default.Tune, null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
        if (filter.dates == null) OpenChip(stringResource(SettingsRes.string.ai_history_any_date), events::editFilters)
        if (filter.providerId == null) OpenChip(stringResource(SettingsRes.string.ai_history_provider), events::editFilters)
        if (filter.model == null) OpenChip(stringResource(SettingsRes.string.ai_history_model), events::editFilters)
        if (filter.key == null) OpenChip(stringResource(SettingsRes.string.ai_history_key), events::editFilters)
        if (filter.work == null) OpenChip(stringResource(SettingsRes.string.ai_history_type), events::editFilters)
    }
}

@Composable
private fun OpenChip(label: String, onClick: () -> Unit) = FilterChip(false, onClick, { Text(label) }, trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) })

@Composable
private fun AppliedChip(label: String, onRemove: () -> Unit) {
    val remove = stringResource(CoreRes.string.filter_remove, label)
    val content = MaterialTheme.colorScheme.onSecondaryContainer
    InputChip(
        false,
        onRemove,
        { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        Modifier.semantics { contentDescription = remove },
        trailingIcon = { Icon(Icons.Default.Close, null, Modifier.size(InputChipDefaults.IconSize)) },
        colors = InputChipDefaults.inputChipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, labelColor = content, trailingIconColor = content),
        border = null,
    )
}

@Composable
private fun Entries(state: TranslationHistoryState, rows: List<TranslationHistory>, events: TranslationHistoryEvents, listState: LazyListState, wide: Boolean) {
    val zone = systemTimeZone()
    val days = remember(rows, zone) { rows.groupBy { localDateOf(it.createdAtMillis, zone) }.toList() }
    val margin = LocalGridMargin.current
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("history-list"),
            listState,
            contentPadding = PaddingValues(start = margin, end = margin, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item("count") { CountRow(state, hidden = state.page.entries.size - rows.size, events::order) }
            days.forEach { (date, entries) -> day(date, entries, state, zone, wide, events::open) }
            if (state.page.hasMore) {
                item("more") {
                    SideEffect(state.page.entries.size) { events.loadMore() }
                    Box(Modifier.fillMaxWidth().padding(Spacing.lg).testTag("history-more"), Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
        ListScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

private fun LazyListScope.day(date: LocalDate, entries: List<TranslationHistory>, state: TranslationHistoryState, zone: TimeZone, wide: Boolean, onOpen: (String) -> Unit) {
    item("day-$date") {
        Text(
            dayLabel(date, state.today),
            Modifier.padding(top = Spacing.md, bottom = Spacing.xs).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
        EntryRow(entry, zone, index, entries.size, wide, picked = wide && entry.id == state.openedId) { onOpen(entry.id) }
    }
}

@Composable
private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(CoreRes.string.history_today)
    today.minus(1, DateTimeUnit.DAY) -> stringResource(CoreRes.string.history_yesterday)
    else -> localizedDate(date, TextLength.MEDIUM)
}

/** How many entries there are, and of those how many the filters find; the ones the gate [hidden] are not told. */
@Composable
private fun CountRow(state: TranslationHistoryState, hidden: Int, onOrder: (HistoryOrder) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val found = state.page.matching - hidden
    val total = state.page.total - hidden
    val text = if (state.page.matching == state.page.total) pluralStringResource(SettingsRes.plurals.ai_history_count, total, total) else pluralStringResource(SettingsRes.plurals.ai_history_count_of, total, found, total)
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface), contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
            Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize))
            Text(orderLabel(state.order))
        }
        DropdownMenu(open, { open = false }) {
            HistoryOrder.entries.forEach { order ->
                DropdownMenuItem(
                    { Text(orderLabel(order)) },
                    {
                        open = false
                        onOrder(order)
                    },
                    Modifier.semantics { selected = order == state.order },
                    trailingIcon = if (order == state.order) ({ Icon(Icons.Default.Check, null) }) else null,
                )
            }
        }
    }
}

@Composable
private fun orderLabel(order: HistoryOrder): String = stringResource(if (order == HistoryOrder.NEWEST) CoreRes.string.series_entries_newest else CoreRes.string.series_entries_oldest)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EntryRow(entry: TranslationHistory, zone: TimeZone, index: Int, count: Int, wide: Boolean, picked: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val blurred = LocalContentGate.current.visibilityOf(entry) != ContentVisibility.SHOW
    val time = localizedTime(Instant.fromEpochMilliseconds(entry.createdAtMillis).toLocalDateTime(zone).time, TextLength.SHORT)
    val field = stringResource(if (entry.isTitle) SettingsRes.string.ai_history_title else SettingsRes.string.ai_history_description)
    val line = "$field · ${stringResource(SettingsRes.string.ai_history_pair, sourceLanguageName(entry.sourceLanguage), languageName(entry.targetLanguage))}"
    SegmentedListItem(
        onClick = onOpen,
        // why: Material gives a list of one its small corners, as if it had neighbours
        shapes = if (picked || count == 1) ListItemDefaults.shapes(shape = MaterialTheme.shapes.large) else ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.fillMaxWidth().heightIn(min = if (wide) ROW_WIDE else ROW_NARROW).then(if (wide) Modifier.semantics { selected = picked } else Modifier),
        leadingContent = { Box(Modifier.width(ROW_ART), Alignment.Center) { HistoryArt(entry, ROW_ART, blurred) } },
        supportingContent = {
            Column {
                Text(line, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!wide) Text("${entry.model} · $time", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = if (wide) {
            (
                {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(entry.model, style = MaterialTheme.typography.labelMedium, color = if (picked) scheme.onSecondaryContainer else scheme.onSurface)
                        Text(time, style = MaterialTheme.typography.bodySmall)
                    }
                }
                )
        } else {
            null
        },
        colors = if (picked) {
            ListItemDefaults.segmentedColors(scheme.secondaryContainer, scheme.onSecondaryContainer, supportingContentColor = scheme.onSecondaryContainer, trailingContentColor = scheme.onSecondaryContainer)
        } else {
            ListItemDefaults.segmentedColors(containerColor = scheme.surfaceContainer)
        },
    ) {
        Text(if (blurred) entry.shownTitle.masked() else entry.shownTitle, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The cover of an entry's work in the shape its type has, in a frame [width] wide: a frame of video, a square of sound, or a cover as tall as the frame is wide. */
@Composable
internal fun HistoryArt(entry: TranslationHistory, width: Dp, blurred: Boolean, modifier: Modifier = Modifier) {
    val type = entry.workType ?: ContentType.VIDEO
    val (part, aspect) = when {
        type == ContentType.MUSIC || type == ContentType.PODCAST || type == ContentType.AUDIOBOOK -> 6f / 7 to 1f
        type == ContentType.COMIC || type == ContentType.BOOK || entry.workKind == "series" -> 5f / 7 to 5f / 7
        else -> 1f to 16f / 9
    }
    // why: a stream that was live when its title was translated may be over
    Thumbnail(listOfNotNull(entry.workCover), if (type == ContentType.LIVE) ContentType.VIDEO else type, modifier.width(width * part), shape = MaterialTheme.shapes.small, aspect = aspect, itemSource = entry.source, decorative = true, blurred = blurred, typeBadge = false)
}

/** Measures like the first rows of the list; keep in step when they change. */
@Composable
private fun HistorySkeleton(wide: Boolean) = Column(Modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current, vertical = Spacing.sm).testTag("history-skeleton"), Arrangement.spacedBy(2.dp)) {
    repeat(6) { SkeletonBlock(Modifier.fillMaxWidth().height(if (wide) ROW_WIDE else ROW_NARROW), MaterialTheme.shapes.large) }
}

private val ROW_ART = 56.dp
private val ROW_WIDE = 72.dp
private val ROW_NARROW = 88.dp
