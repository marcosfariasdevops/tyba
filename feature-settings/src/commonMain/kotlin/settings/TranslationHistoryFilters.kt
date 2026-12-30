package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_any
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_date
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_days
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_filters
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_no_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_pick_dates
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_provider
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_show
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_work
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_works_books
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_works_comics
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_works_music
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_works_podcasts
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_works_series
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_works_videos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.translatorName
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetGroup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_descriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_titles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_reset
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_today
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.stringResource

/** The editor of the filters in the pane beside the list; the list changes once they are applied. */
@Composable
internal fun HistoryFilterPane(draft: HistoryFilter, state: TranslationHistoryState, events: TranslationHistoryEvents) = FilterEditor(draft, state, events, events::closeFilters, events::applyDraft, Modifier.fillMaxSize().padding(top = Spacing.md), fill = true)

/** The same editor in a sheet, on a page with room for one pane. A dismissal ends the sheet's own animation before the sheet leaves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryFilterSheet(draft: HistoryFilter, state: TranslationHistoryState, events: TranslationHistoryEvents) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val hide = { then: () -> Unit ->
        scope.launch {
            sheet.hide()
            then()
        }
        Unit
    }
    BackHandler { hide(events::closeFilters) }
    ModalBottomSheet({ hide(events::closeFilters) }, Modifier.testTag("history-filter-sheet"), sheet) {
        FilterEditor(draft, state, events, { hide(events::closeFilters) }, { hide(events::applyDraft) }, Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun FilterEditor(draft: HistoryFilter, state: TranslationHistoryState, events: TranslationHistoryEvents, onClose: () -> Unit, onApply: () -> Unit, modifier: Modifier = Modifier, fill: Boolean = false) = Column(modifier.fillMaxWidth().testTag("history-filters")) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(SettingsRes.string.ai_history_filters), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        IconAction(Icons.Default.Close, stringResource(CoreRes.string.common_close), onClose)
    }
    Column(Modifier.weight(1f, fill).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg)) { Facets(draft, state, events::draft) }
    Row(Modifier.fillMaxWidth().padding(Spacing.lg), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        TextButton({ events.draft(HistoryFilter(query = draft.query)) }, Modifier.heightIn(min = Sizes.touchTarget)) { Text(stringResource(CoreRes.string.filter_reset)) }
        Button(onApply, Modifier.heightIn(min = Sizes.touchTarget).testTag("history-filter-apply")) { Text(stringResource(SettingsRes.string.ai_history_show, state.draftCount ?: state.page.matching)) }
    }
}

/** What the history can be filtered by; a part with nothing to choose from is left out, unless it holds a filter that can be taken back. */
@Composable
private fun Facets(draft: HistoryFilter, state: TranslationHistoryState, onDraft: (HistoryFilter) -> Unit) {
    val facets = state.facets
    FacetGroup(stringResource(SettingsRes.string.ai_history_date)) { DateChips(draft.dates) { onDraft(draft.copy(dates = it)) } }
    Facet(stringResource(SettingsRes.string.ai_history_provider), facets.providers.map { it.id }, draft.providerId, { id -> translatorName(id, facets.providers.firstOrNull { it.id == id }?.name ?: id) }) { onDraft(draft.copy(providerId = it)) }
    Facet(stringResource(SettingsRes.string.ai_history_model), facets.models, draft.model, { it }) { onDraft(draft.copy(model = it)) }
    val keys = facets.keys.map { KeyFilter.Named(it) } + if (facets.keyless) listOf(KeyFilter.None) else emptyList()
    Facet(stringResource(SettingsRes.string.ai_history_key), keys, draft.key, { keyLabel(it) }) { onDraft(draft.copy(key = it)) }
    Facet(stringResource(SettingsRes.string.ai_history_text), TranslatedField.entries, draft.field, { fieldsLabel(it) }) { onDraft(draft.copy(field = it)) }
    Facet(stringResource(SettingsRes.string.ai_history_work), WorkGroup.entries.filter { it in facets.works }, draft.work, { workLabel(it) }) { onDraft(draft.copy(work = it)) }
}

/** The [values] of one part of the filters, of which one at most is [picked]; a click on that one lifts it. */
@Composable
private fun <T : Any> Facet(title: String, values: List<T>, picked: T?, label: @Composable (T) -> String, onPick: (T?) -> Unit) {
    val shown = if (picked == null || picked in values) values else values + picked
    if (shown.isEmpty()) return
    FacetGroup(title) { shown.forEach { value -> ValueChip(label(value), value == picked) { onPick(value.takeIf { it != picked }) } } }
}

@Composable
private fun DateChips(dates: HistoryDates?, onPick: (HistoryDates?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    ValueChip(stringResource(SettingsRes.string.ai_history_any), dates == null) { onPick(null) }
    PERIODS.forEach { ValueChip(datesLabel(it), dates == it) { onPick(it) } }
    ValueChip(if (dates is HistoryDates.Between) datesLabel(dates) else stringResource(SettingsRes.string.ai_history_pick_dates), dates is HistoryDates.Between) { picking = true }
    if (picking) DatesDialog(dates as? HistoryDates.Between, onPick) { picking = false }
}

@Composable
private fun ValueChip(label: String, picked: Boolean, onClick: () -> Unit) = FilterChip(
    picked,
    onClick,
    { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = if (picked) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatesDialog(dates: HistoryDates.Between?, onPick: (HistoryDates) -> Unit, onDismiss: () -> Unit) {
    // why: the picker works in UTC millis of the day's start, so the dates convert at UTC both ways
    val picker = rememberDateRangePickerState(dates?.first?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds(), dates?.last?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds())
    val first = picker.selectedStartDateMillis
    DatePickerDialog(
        onDismiss,
        confirmButton = {
            TextButton(
                {
                    if (first != null) onPick(HistoryDates.Between(localDateOf(first, TimeZone.UTC), localDateOf(picker.selectedEndDateMillis ?: first, TimeZone.UTC)))
                    onDismiss()
                },
                enabled = first != null,
            ) { Text(stringResource(CoreRes.string.common_done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    ) { DateRangePicker(picker, Modifier.weight(1f)) }
}

@Composable
internal fun datesLabel(dates: HistoryDates): String = when (dates) {
    is HistoryDates.Last -> if (dates.days == 1) stringResource(CoreRes.string.history_today) else stringResource(SettingsRes.string.ai_history_days, dates.days)
    is HistoryDates.Between -> listOf(dates.first, dates.last).distinct().map { localizedDate(it, TextLength.MEDIUM) }.joinToString(" – ")
}

@Composable
internal fun keyLabel(key: KeyFilter): String = when (key) {
    is KeyFilter.Named -> key.alias
    KeyFilter.None -> stringResource(SettingsRes.string.ai_history_no_key)
}

@Composable
internal fun fieldsLabel(field: TranslatedField): String = stringResource(if (field == TranslatedField.TITLE) CoreRes.string.ai_titles else CoreRes.string.ai_descriptions)

@Composable
internal fun workLabel(work: WorkGroup): String = stringResource(
    when (work) {
        WorkGroup.VIDEOS -> SettingsRes.string.ai_history_works_videos
        WorkGroup.SERIES -> SettingsRes.string.ai_history_works_series
        WorkGroup.COMICS -> SettingsRes.string.ai_history_works_comics
        WorkGroup.BOOKS -> SettingsRes.string.ai_history_works_books
        WorkGroup.PODCASTS -> SettingsRes.string.ai_history_works_podcasts
        WorkGroup.MUSIC -> SettingsRes.string.ai_history_works_music
    },
)

private val PERIODS = listOf(HistoryDates.Last(1), HistoryDates.Last(7), HistoryDates.Last(30))
