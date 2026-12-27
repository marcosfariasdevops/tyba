package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_after
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_any_date
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_apply
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_before
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_clear_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_date_error
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_details
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_error
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_filters
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_key_version
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_languages
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_more
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_original
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_pair
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_provider
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_remove_date
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_search
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_select
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_source
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_type
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListFilterField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_descriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_titles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Instant

/** The settings page already owns scrolling; the history grows one page at a time. */
@Composable
internal fun TranslationHistoryScreen(vm: TranslationHistoryViewModel, back: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf(state.filter.text) }
    var filters by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    val selected = state.page.entries.find { it.id == selectedId } ?: state.opened?.takeIf { it.id == selectedId }
    val nav = LocalShell.current.nav
    SideEffect(nav.translationFocus) {
        (nav.translationFocus as? TranslationFocus.History)?.let {
            nav.translationFocus = null
            if (it.entry != null) selectedId = it.entry
        }
    }
    LaunchedEffect(query) {
        delay(300)
        if (query != state.filter.text) vm.setFilter(state.filter.copy(text = query))
    }
    DisposableEffect(vm, selectedId) {
        vm.open(selectedId)
        onDispose {}
    }
    val scroll = LocalPageScroll.current
    // why: the list's place while one entry's details take its page
    var place by rememberSaveable { mutableStateOf<Int?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = paneSizeClass(maxWidth).atLeastMedium
        // why: the list and the details are drawn in the one scroll of the page, so details open at its top and the list gets its place back
        LaunchedEffect(selectedId, wide) {
            if (scroll == null || wide) return@LaunchedEffect
            if (selectedId != null) {
                scroll.scrollTo(0)
            } else {
                place?.let {
                    // why: the list is measured in this frame, and the scroll cannot go past what was measured
                    withFrameNanos {}
                    scroll.scrollTo(it)
                }
                place = null
            }
        }
        val open = { id: String ->
            if (!wide) place = scroll?.value
            selectedId = id
        }
        SubPage(stringResource(CoreRes.string.ai_history), { if (!wide && selectedId != null) selectedId = null else back() }) {
            if (wide) {
                HistoryPanes(
                    scroll,
                    selected?.id,
                    list = { HistoryList(state, selected?.id, query, { query = it }, { filters = true }, { clear = true }, open, vm::loadMore) },
                    details = {
                        if (selected != null) {
                            HistoryDetails(selected) { deleteId = selected.id }
                        } else {
                            Text(stringResource(SettingsRes.string.ai_history_select), Modifier.padding(Spacing.md))
                        }
                    },
                )
            } else if (selected != null) {
                HistoryDetails(selected) { deleteId = selected.id }
            } else {
                HistoryList(state, null, query, { query = it }, { filters = true }, { clear = true }, open, vm::loadMore)
            }
        }
    }
    if (filters) {
        HistoryFilterDialog(state, {
            vm.setFilter(it)
            selectedId = null
            filters = false
        }, { filters = false })
    }
    if (clear) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.ai_history_clear_confirm),
            text = stringResource(SettingsRes.string.ai_history_clear_body),
            confirmLabel = stringResource(SettingsRes.string.ai_history_clear),
            onConfirm = {
                vm.clear()
                selectedId = null
            },
            onDismiss = { clear = false },
            destructive = true,
        )
    }
    deleteId?.let { id ->
        ConfirmDialog(
            title = stringResource(SettingsRes.string.ai_history_delete_confirm),
            confirmLabel = stringResource(SettingsRes.string.ai_history_delete),
            onConfirm = {
                vm.delete(id)
                if (selectedId == id) selectedId = null
            },
            onDismiss = { deleteId = null },
            destructive = true,
        )
    }
}

/** The list beside the details, each with its own scroll and as tall as what is left of the page, so an entry far down the list shows beside it. */
@Composable
private fun HistoryPanes(page: ScrollState?, selectedId: String?, list: @Composable () -> Unit, details: @Composable () -> Unit) {
    var top by remember { mutableIntStateOf(0) }
    val height = page?.let { with(LocalDensity.current) { (it.viewportSize - top).toDp() - Spacing.sm - Spacing.xl }.coerceAtLeast(Sizes.formMax / 2) }
    val listScroll = rememberScrollState()
    val detailsScroll = key(selectedId) { rememberScrollState() }
    Row(
        Modifier.fillMaxWidth().onPlaced { top = it.positionInParent().y.roundToInt() }.then(if (height == null) Modifier else Modifier.height(height)),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f).then(if (height == null) Modifier else Modifier.verticalScroll(listScroll)).testTag("history-list")) { list() }
        Column(Modifier.weight(1f).then(if (height == null) Modifier else Modifier.verticalScroll(detailsScroll))) { details() }
    }
}

@Composable
private fun HistoryList(
    state: TranslationHistoryState,
    selectedId: String?,
    query: String,
    onQuery: (String) -> Unit,
    onFilters: () -> Unit,
    onClear: () -> Unit,
    onSelect: (String) -> Unit,
    onMore: () -> Unit,
) {
    ListFilterField(query, onQuery, stringResource(SettingsRes.string.ai_history_search))
    Row(Modifier.padding(horizontal = Spacing.md)) {
        TextButton(onFilters) { Text(stringResource(SettingsRes.string.ai_history_filters)) }
        TextButton(onClear, enabled = state.page.entries.isNotEmpty() || state.filter != TranslationFilter()) { Text(stringResource(SettingsRes.string.ai_history_clear)) }
    }
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.failed) {
        Text(stringResource(SettingsRes.string.ai_history_error), Modifier.padding(Spacing.md))
    } else if (!state.loading && state.page.entries.isEmpty()) {
        Text(stringResource(SettingsRes.string.ai_history_empty), Modifier.padding(Spacing.md))
    }
    val zone = systemTimeZone()
    val days = remember(state.page, zone) { state.page.entries.groupBy { Instant.fromEpochMilliseconds(it.createdAtMillis).toLocalDateTime(zone).date } }
    days.forEach { (date, entries) ->
        SectionHeader(localizedDate(date, TextLength.MEDIUM), GroupInset)
        SettingsGroup {
            entries.forEach { entry ->
                val time = localizedTime(Instant.fromEpochMilliseconds(entry.createdAtMillis).toLocalDateTime(zone).time, TextLength.SHORT)
                val picked = entry.id == selectedId
                SettingRow(entry.displayTitle(), "${fieldName(entry.field)} · ${languagePair(entry)}\n${entry.model} · $time", Modifier.semantics { selected = picked }, onClick = { onSelect(entry.id) }) {
                    if (picked) Icon(Icons.Default.Check, null)
                }
            }
        }
    }
    if (state.page.hasMore) TextButton(onMore, enabled = !state.loading) { Text(stringResource(SettingsRes.string.ai_history_more)) }
}

@Composable
private fun HistoryDetails(entry: TranslationHistory, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(SettingsRes.string.ai_history_details), style = MaterialTheme.typography.titleLarge)
        Text(entry.displayTitle(), style = MaterialTheme.typography.titleMedium)
        Text(historyDate(entry.createdAtMillis), style = MaterialTheme.typography.bodyMedium)

        ComparisonText(stringResource(SettingsRes.string.ai_history_original), entry.sourceText, false)
        ComparisonText(stringResource(SettingsRes.string.ai_history_translation), entry.result, true)
        DetailValue(stringResource(SettingsRes.string.ai_history_languages), languagePair(entry))
        DetailValue(stringResource(SettingsRes.string.ai_history_type), fieldName(entry.field))
        DetailValue(stringResource(SettingsRes.string.ai_history_provider), entry.provider)
        DetailValue(stringResource(SettingsRes.string.ai_history_model), entry.model)
        DetailValue(stringResource(SettingsRes.string.ai_history_key), entry.credentialAlias ?: "—")
        entry.credentialVersion?.let { DetailValue(stringResource(SettingsRes.string.ai_history_key_version), it) }
        DetailValue(stringResource(SettingsRes.string.ai_history_source), entry.source)
        TextButton(onDelete) { Text(stringResource(SettingsRes.string.ai_history_delete)) }
    }
}

@Composable
private fun languagePair(entry: TranslationHistory): String = stringResource(SettingsRes.string.ai_history_pair, languageName(entry.sourceLanguage), languageName(entry.targetLanguage))

private fun TranslationHistory.displayTitle(): String = if (field == "title") result else titleReference

@Composable
private fun fieldName(field: String): String = when (field) {
    "title" -> stringResource(CoreRes.string.ai_titles)
    "description" -> stringResource(CoreRes.string.ai_descriptions)
    else -> field
}

@Composable
private fun ComparisonText(label: String, value: String, translated: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (translated) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun DetailValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(2f), style = MaterialTheme.typography.labelLarge)
    }
}

private fun historyDate(millis: Long): String = localizedDateTime(
    Instant.fromEpochMilliseconds(millis),
    systemTimeZone(),
    TextLength.MEDIUM,
    TextLength.SHORT,
)

@Composable
private fun HistoryFilterDialog(state: TranslationHistoryState, onApply: (TranslationFilter) -> Unit, onDismiss: () -> Unit) {
    val initial = state.filter
    val zone = systemTimeZone()
    var provider by remember { mutableStateOf(initial.providerId.orEmpty()) }
    var model by remember { mutableStateOf(initial.model.orEmpty()) }
    var key by remember { mutableStateOf((initial.key as? KeyFilter.Named)?.alias.orEmpty()) }
    var type by remember { mutableStateOf(initial.field?.name?.lowercase().orEmpty()) }
    var after by remember { mutableStateOf(initial.afterMillis?.let { localDateOf(it, zone) }) }
    var before by remember { mutableStateOf(initial.beforeMillis?.let { localDateOf(it, zone) }) }
    val valid = after.let { start -> start == null || before.let { end -> end == null || start <= end } }
    val all = "" to stringResource(SettingsRes.string.ai_history_all)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SettingsRes.string.ai_history_filters)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ChoiceRow(stringResource(SettingsRes.string.ai_history_provider), null, listOf(all) + state.facets.providers.map { it.id to it.name }, provider, onPick = { provider = it })
                ChoiceRow(stringResource(SettingsRes.string.ai_history_model), null, listOf(all) + state.facets.models.map { it to it }, model, onPick = { model = it })
                ChoiceRow(stringResource(SettingsRes.string.ai_history_key), null, listOf(all) + state.facets.keys.map { it to it }, key, onPick = { key = it })
                ChoiceRow(
                    stringResource(SettingsRes.string.ai_history_type),
                    null,
                    listOf(all, "title" to fieldName("title"), "description" to fieldName("description")),
                    type,
                    onPick = { type = it },
                )
                DateRow(stringResource(SettingsRes.string.ai_history_after), after) { after = it }
                DateRow(stringResource(SettingsRes.string.ai_history_before), before) { before = it }
                if (!valid) Text(stringResource(SettingsRes.string.ai_history_date_error), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        initial.copy(
                            providerId = provider.ifEmpty { null },
                            model = model.ifEmpty { null },
                            key = if (key.isEmpty()) null else KeyFilter.Named(key),
                            field = TranslatedField.entries.firstOrNull { it.name.lowercase() == type },
                            afterMillis = after?.atStartOfDayIn(zone)?.toEpochMilliseconds(),
                            beforeMillis = before?.plus(DatePeriod(days = 1))?.atStartOfDayIn(zone)?.toEpochMilliseconds()?.minus(1),
                        ),
                    )
                },
                enabled = valid,
            ) { Text(stringResource(SettingsRes.string.ai_history_apply)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(label: String, date: LocalDate?, onPick: (LocalDate?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val shown = date?.let { localizedDate(it, TextLength.MEDIUM) } ?: stringResource(SettingsRes.string.ai_history_any_date)
    SettingRow(label, shown, onClick = { picking = true }) {
        if (date != null) IconAction(Icons.Default.Close, stringResource(SettingsRes.string.ai_history_remove_date), { onPick(null) })
    }
    if (picking) {
        // why: the picker works in UTC millis of the day's start, so the date converts at UTC both ways
        val picker = rememberDatePickerState(initialSelectedDateMillis = date?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds())
        DatePickerDialog(
            { picking = false },
            confirmButton = {
                TextButton({
                    picker.selectedDateMillis?.let { onPick(localDateOf(it, TimeZone.UTC)) }
                    picking = false
                }) { Text(stringResource(CoreRes.string.common_done)) }
            },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(CoreRes.string.common_cancel)) } },
        ) { DatePicker(picker) }
    }
}
