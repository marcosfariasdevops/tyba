package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListFilterField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberInstalledExtensions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_clear_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep_30
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep_7
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep_90
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep_forever
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep_year
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_no_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_source_clear_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_source_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_source_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_sources_changed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_sources_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_sources_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_sources_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_per_source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private fun Retention.label(): StringResource = when (this) {
    Retention.FOREVER -> Res.string.history_keep_forever
    Retention.DAYS_7 -> Res.string.history_keep_7
    Retention.DAYS_30 -> Res.string.history_keep_30
    Retention.DAYS_90 -> Res.string.history_keep_90
    Retention.YEAR -> Res.string.history_keep_year
}

@Composable
private fun retentionOptions(): List<Pair<Retention, String>> = Retention.entries.map { it to stringResource(it.label()) }

@Composable
internal fun HistoryKeepRow(model: SettingsModel) = ChoiceRow(Setting.historyKeep, model.prefs, retentionOptions())

/**
 * Settings › Playback › History › Per source (docs/ui.md): one tile on the History section, since every installed source would add three rows;
 * it opens the sources, each opening what it records, how long it keeps it ("Default" follows [HistoryKeepRow]) and its Clear.
 */
@Composable
internal fun HistorySourcesRow(model: SettingsModel, onOpen: () -> Unit) {
    val installed = rememberInstalledExtensions(model).orEmpty()
    val changed by remember(model, installed) { model.prefs.historySourcesChanged(installed.map { it.id }) }.collectAsStateWithLifecycle(0)
    val hint = if (installed.isEmpty()) {
        stringResource(Res.string.history_no_sources)
    } else if (changed == 0) {
        stringResource(Res.string.history_sources_default)
    } else {
        stringResource(Res.string.history_sources_changed, changed, installed.size)
    }
    NavRow(Setting.historyPerSource, hint, Icons.Default.Extension, onOpen)
}

/** The page of [HistorySourcesRow]: the installed sources, filtered by name, and the page of the one tapped. [openId] is that source's id. */
@Composable
internal fun HistorySourcesPage(model: SettingsModel, openId: String?, onOpen: (String?) -> Unit, onBack: () -> Unit) {
    val installed = rememberInstalledExtensions(model).orEmpty()
    val open = installed.firstOrNull { it.id == openId }
    if (open != null) {
        SubPage(open.name, { onOpen(null) }) { SettingsGroup(Modifier.padding(vertical = Spacing.sm)) { HistorySourceRows(model, open) } }
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    SubPage(stringResource(CoreRes.string.history_per_source), onBack) {
        SettingsGroup(Modifier.padding(vertical = Spacing.sm)) {
            // why: a filter only earns its place once the list is longer than a screen
            if (installed.size > FILTER_FROM) ListFilterField(query, { query = it }, stringResource(Res.string.history_sources_search))
            val shown = installed.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            if (installed.isEmpty()) {
                SettingNote(stringResource(Res.string.history_no_sources))
            } else if (shown.isEmpty()) {
                SettingNote(stringResource(Res.string.history_sources_none))
            }
            shown.forEach { ext ->
                Box(Modifier.testTag("history-source-${ext.id}")) {
                    NavRow(ext.name, sourceSummary(model, ext.id), { ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() }) }, { onOpen(ext.id) })
                }
            }
        }
    }
}

private const val FILTER_FROM = 8

@Composable
private fun sourceSummary(model: SettingsModel, id: String): String {
    val record = rememberPref(model.prefs, historyRecordPref(id)).value
    val keep = rememberPref(model.prefs, historyKeepPref(id)).value
    val keepLabel = keep?.let { stringResource(it.label()) } ?: stringResource(Res.string.history_keep_default)
    return stringResource(if (record) Res.string.history_source_on else Res.string.history_source_off, keepLabel)
}

@Composable
private fun HistorySourceRows(model: SettingsModel, ext: InstalledExtension) {
    val record = rememberPref(model.prefs, historyRecordPref(ext.id))
    val keep = rememberPref(model.prefs, historyKeepPref(ext.id))
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val options = listOf<Pair<Retention?, String>>(null to stringResource(Res.string.history_keep_default)) + retentionOptions()
    Box(Modifier.testTag("history-record-${ext.id}")) {
        SwitchRow(Setting.historySourceRecord, record.value) { record.set(it) }
    }
    Box(Modifier.testTag("history-keep-${ext.id}")) {
        ChoiceRow(Setting.historySourceKeep, options, keep.value) { keep.set(it) }
    }
    Box(Modifier.testTag("history-clear-${ext.id}")) { ActionRow(Setting.historySourceClear, stringResource(CoreRes.string.common_clear)) { confirm = true } }
    if (confirm) {
        ConfirmDialog(
            title = stringResource(Res.string.history_source_clear_title, ext.name),
            text = stringResource(Res.string.history_clear_body),
            confirmLabel = stringResource(CoreRes.string.common_clear),
            destructive = true,
            onConfirm = { scope.launch { model.clearHistory(ext.id) } },
            onDismiss = { confirm = false },
        )
    }
}

// why: a source counts as changed once it stops recording or keeps its own retention
private fun PrefStore.historySourcesChanged(ids: List<String>): Flow<Int> = if (ids.isEmpty()) {
    flowOf(0)
} else {
    combine(ids.map { id -> combine(pref(historyRecordPref(id)), pref(historyKeepPref(id))) { record, keep -> !record || keep != null } }) { it.count { c -> c } }
}
