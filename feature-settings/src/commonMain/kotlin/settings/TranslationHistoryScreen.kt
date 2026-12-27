package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_after
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_all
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
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_search
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_select
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_source
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_type
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_descriptions
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_titles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListFilterField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** The settings page already owns scrolling; the history grows one page at a time. */
@Composable
internal fun TranslationHistoryScreen(vm: TranslationSettingsViewModel, back: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf(state.filter.title.orEmpty()) }
    var filters by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    val selected = state.history.find { it.id == selectedId } ?: state.linked?.takeIf { it.id == selectedId }
    val nav = LocalShell.current.nav
    LaunchedEffect(nav.translationFocus) {
        val entry = nav.translationFocus as? TranslationFocus.Entry ?: return@LaunchedEffect
        nav.translationFocus = null
        selectedId = entry.id
        vm.open(entry.id)
    }
    LaunchedEffect(query) {
        delay(300)
        if (query != state.filter.title.orEmpty()) vm.setFilter(state.filter.copy(title = query))
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = paneSizeClass(maxWidth).atLeastMedium
        SubPage(stringResource(CoreRes.string.ai_history), { if (!wide && selectedId != null) selectedId = null else back() }) {
            if (!wide && selected != null) {
                HistoryDetails(selected) { deleteId = selected.id }
            } else {
                if (wide) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Column(Modifier.weight(1f)) {
                            HistoryList(state, query, { query = it }, { filters = true }, { clear = true }, { selectedId = it }, vm::loadMore)
                        }
                        Column(Modifier.weight(1f)) {
                            if (selected != null) {
                                HistoryDetails(selected) { deleteId = selected.id }
                            } else {
                                Text(stringResource(SettingsRes.string.ai_history_select), Modifier.padding(Spacing.md))
                            }
                        }
                    }
                } else {
                    HistoryList(state, query, { query = it }, { filters = true }, { clear = true }, { selectedId = it }, vm::loadMore)
                }
            }
        }
    }
    if (filters) {
        HistoryFilterDialog(state.filter, {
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
                vm.clearHistory()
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

@Composable
private fun HistoryList(
    state: TranslationSettingsState,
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
        TextButton(onClear, enabled = state.history.isNotEmpty() || state.filter != TranslationHistoryFilter()) { Text(stringResource(SettingsRes.string.ai_history_clear)) }
    }
    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.error == TranslationSettingsError.History) {
        Text(stringResource(SettingsRes.string.ai_history_error), Modifier.padding(Spacing.md))
    } else if (!state.loading && state.history.isEmpty()) {
        Text(stringResource(SettingsRes.string.ai_history_empty), Modifier.padding(Spacing.md))
    }
    val zone = TimeZone.currentSystemDefault()
    val days = remember(state.history, zone) { state.history.groupBy { Instant.fromEpochMilliseconds(it.createdAtMillis).toLocalDateTime(zone).date } }
    days.forEach { (date, entries) ->
        SectionHeader(localizedDate(date, TextLength.MEDIUM), GroupInset)
        SettingsGroup {
            entries.forEach { entry ->
                val time = localizedTime(Instant.fromEpochMilliseconds(entry.createdAtMillis).toLocalDateTime(zone).time, TextLength.SHORT)
                SettingRow(entry.displayTitle(), "${fieldName(entry.field)} · ${languagePair(entry)}\n${entry.model} · $time", onClick = { onSelect(entry.id) })
            }
        }
    }
    if (state.hasMore) TextButton(onMore, enabled = !state.loading) { Text(stringResource(SettingsRes.string.ai_history_more)) }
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
private fun languagePair(entry: TranslationHistory): String = stringResource(SettingsRes.string.ai_history_pair, entry.sourceLanguage, entry.targetLanguage)

private fun TranslationHistory.displayTitle(): String = if (field == "title") result else titleReference

@Composable
private fun fieldName(field: String): String = when (field) {
    "title" -> stringResource(SettingsRes.string.ai_panel_titles)
    "description" -> stringResource(SettingsRes.string.ai_panel_descriptions)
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
    TimeZone.currentSystemDefault(),
    TextLength.MEDIUM,
    TextLength.SHORT,
)

@Composable
private fun HistoryFilterDialog(initial: TranslationHistoryFilter, onApply: (TranslationHistoryFilter) -> Unit, onDismiss: () -> Unit) {
    var provider by remember { mutableStateOf(initial.provider.orEmpty()) }
    var model by remember { mutableStateOf(initial.model.orEmpty()) }
    var key by remember { mutableStateOf(initial.credentialAlias.orEmpty()) }
    var type by remember { mutableStateOf(initial.field.orEmpty()) }
    var after by remember { mutableStateOf(initial.afterMillis?.let(::dateInput).orEmpty()) }
    var before by remember { mutableStateOf(initial.beforeMillis?.let(::dateInput).orEmpty()) }
    val start = parseDate(after)
    val end = parseDate(before)
    val valid = (after.isBlank() || start != null) && (before.isBlank() || end != null) && (start == null || end == null || start <= end)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SettingsRes.string.ai_history_filters)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilterField(provider, { provider = it }, stringResource(SettingsRes.string.ai_history_provider))
                FilterField(model, { model = it }, stringResource(SettingsRes.string.ai_history_model))
                FilterField(key, { key = it }, stringResource(SettingsRes.string.ai_history_key))
                ChoiceRow(
                    stringResource(SettingsRes.string.ai_history_type),
                    null,
                    listOf("" to stringResource(SettingsRes.string.ai_history_all), "title" to fieldName("title"), "description" to fieldName("description")),
                    type,
                    onPick = { type = it },
                )
                FilterField(after, { after = it }, stringResource(SettingsRes.string.ai_history_after))
                FilterField(before, { before = it }, stringResource(SettingsRes.string.ai_history_before))
                if (!valid) Text(stringResource(SettingsRes.string.ai_history_date_error), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { Button(onClick = { onApply(initial.copy(provider = provider, model = model, credentialAlias = key, field = type, afterMillis = start, beforeMillis = if (end == null) null else endOfDate(before))) }, enabled = valid) { Text(stringResource(SettingsRes.string.ai_history_apply)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

@Composable
private fun FilterField(value: String, onValue: (String) -> Unit, label: String) {
    OutlinedTextField(value, onValue, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}

private fun dateInput(millis: Long): String = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
private fun parseDate(value: String): Long? = runCatching { LocalDate.parse(value).atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds() }.getOrNull()

private fun endOfDate(value: String): Long = LocalDate.parse(value).plus(DatePeriod(days = 1)).atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds() - 1
