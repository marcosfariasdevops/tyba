package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Retention
import io.gitlab.marcosfariasdev.tyba.core.library.clearHistory
import io.gitlab.marcosfariasdev.tyba.core.library.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.core.library.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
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
internal fun HistoryKeepRow(library: Library) = ChoiceRow(Setting.historyKeep, library, retentionOptions())

/** What each installed source records and how long it keeps it; "Default" follows [HistoryKeepRow]. */
@Composable
internal fun HistorySourceRows(library: Library) {
    val installed by remember(library) { library.installedExtensions() }.collectAsState(emptyList())
    SettingNote(stringResource(Res.string.history_per_source))
    if (installed.isEmpty()) SettingNote(stringResource(Res.string.history_no_sources))
    installed.forEach { HistorySourceRow(library, it) }
}

@Composable
private fun HistorySourceRow(library: Library, ext: InstalledExtension) {
    val record = rememberPref(library, historyRecordPref(ext.id))
    val keep = rememberPref(library, historyKeepPref(ext.id))
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val options = listOf<Pair<Retention?, String>>(null to stringResource(Res.string.history_keep_default)) + retentionOptions()
    SettingRow(ext.name, leading = { ExtensionIcon(ext.name, remember(ext.manifest) { ext.iconBytes() }) })
    Box(Modifier.testTag("history-record-${ext.id}")) { SwitchRow(Setting.historySourceRecord, record.value) { record.set(it) } }
    Box(Modifier.testTag("history-keep-${ext.id}")) { ChoiceRow(Setting.historySourceKeep, options, keep.value) { keep.set(it) } }
    Box(Modifier.testTag("history-clear-${ext.id}")) { ActionRow(Setting.historySourceClear, stringResource(Res.string.common_clear)) { confirm = true } }
    if (confirm) ConfirmDialog(
        title = stringResource(Res.string.history_source_clear_title, ext.name),
        text = stringResource(Res.string.history_clear_body),
        confirmLabel = stringResource(Res.string.common_clear),
        destructive = true,
        onConfirm = { scope.launch { library.clearHistory(ext.id) } },
        onDismiss = { confirm = false },
    )
}
