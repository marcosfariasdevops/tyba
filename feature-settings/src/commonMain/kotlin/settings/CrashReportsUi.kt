package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.write
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_delete_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_delete_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_prompt_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_prompt_dismiss
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_prompt_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_prompt_share
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_prompt_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_save_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_saved
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_share
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_share_all
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

class Export(val baseName: String, val extension: String, val mime: String, val bytes: ByteArray)

/** Exports a file the user chose to give away: the share sheet where there is one, a save dialog otherwise. Nothing is ever sent without this. */
@Composable
fun rememberExporter(ioDispatcher: CoroutineDispatcher): (Export) -> Unit {
    val sharer = rememberFileSharer(ioDispatcher)
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Export?>(null) }
    val saver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        val export = pending
        pending = null
        if (file != null && export != null) {
            scope.launch {
                // why: user-triggered (a save); whatever the picked place throws is shown as the failure; a cancellation is not caught
                val failed = runCatchingContained { file.write(export.bytes) }.exceptionOrNull()
                notices.show(if (failed == null) getString(SettingsRes.string.crash_saved) else getString(CoreRes.string.common_failed, failed.message.orEmpty()))
            }
        }
    }
    return { export ->
        if (sharer != null) {
            scope.launch { sharer.share("${export.baseName}.${export.extension}", export.mime, export.bytes) }
        } else {
            pending = export
            saver.launch(export.baseName, defaultExtension = export.extension)
        }
    }
}

private fun oneReport(name: String, text: String) = Export(name.removeSuffix(".txt"), "txt", "text/plain", text.encodeToByteArray())

private fun allReports(): Export? = CrashReports.exportAll()?.let { Export("tyba-crash-reports", "zip", "application/zip", it) }

private fun formatTime(report: CrashReport): String = localizedDateTime(report.time, systemTimeZone(), TextLength.MEDIUM, TextLength.SHORT)

/** Settings > About & diagnostics > Crash reports: what the app saved when it crashed, to read, share or delete. */
@Composable
fun CrashReportsPage(ioDispatcher: CoroutineDispatcher, onClose: () -> Unit) {
    val store = CrashReports.store
    // why: null until listed, so the page does not say there are none while it is still reading
    var reports by remember { mutableStateOf<List<CrashReport>?>(null) }
    var open by remember { mutableStateOf<CrashReport?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val export = rememberExporter(ioDispatcher)
    val sharing = rememberFileSharer(ioDispatcher) != null
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { reports = withContext(ioDispatcher) { store?.reports().orEmpty() } }
    FullWindowPage(stringResource(SettingsRes.string.crash_reports), onClose) {
        Column(Modifier.fillMaxWidth()) {
            val listed = reports
            LoadingBar(listed == null)
            if (listed?.isEmpty() == true) {
                Text(stringResource(SettingsRes.string.crash_reports_empty), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (listed != null) {
                Row(Modifier.padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextButton({ scope.launch { withContext(ioDispatcher) { allReports() }?.let(export) } }) {
                        Text(stringResource(if (sharing) SettingsRes.string.crash_share_all else SettingsRes.string.crash_save_all))
                    }
                    TextButton({ confirmDelete = true }) { Text(stringResource(SettingsRes.string.crash_delete_all)) }
                }
                ScrollingText {
                    listed.forEach { r ->
                        SettingRow(formatTime(r), r.summary, onClick = { open = r }) { OpensIcon() }
                    }
                }
            }
        }
    }
    open?.let { r ->
        val text by produceState<String?>(null, r, ioDispatcher) { value = withContext(ioDispatcher) { store?.read(r.name).orEmpty() } }
        FullWindowPage(formatTime(r), { open = null }) {
            val read = text
            LoadingBar(read == null)
            if (read != null) {
                Row(Modifier.padding(horizontal = Spacing.gutter)) {
                    TextButton({ export(oneReport(r.name, read)) }) { Text(stringResource(if (sharing) SettingsRes.string.crash_share else SettingsRes.string.crash_save)) }
                }
                ScrollingText { Text(read, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.crash_delete_all),
            text = stringResource(SettingsRes.string.crash_delete_body),
            confirmLabel = stringResource(SettingsRes.string.crash_delete_all),
            destructive = true,
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    withContext(ioDispatcher) { CrashReports.deleteAll() }
                    reports = emptyList()
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

private class UnseenCrash(val latest: CrashReport?)

/** Asked once at the start after a crash; the report leaves the device only if the user taps Share. */
@Composable
fun CrashPrompt(ioDispatcher: CoroutineDispatcher) {
    val store = CrashReports.store ?: return
    var unseen by remember { mutableStateOf<UnseenCrash?>(null) }
    // why: above the early return, so what the dialog started (the export, the acknowledgement) outlives it
    val export = rememberExporter(ioDispatcher)
    val sharing = rememberFileSharer(ioDispatcher) != null
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) {
        unseen = withContext(ioDispatcher) { if (store.hasUnseen()) UnseenCrash(store.reports().firstOrNull()) else null }
    }
    val crash = unseen ?: return
    val latest = crash.latest
    val dismiss: () -> Unit = {
        unseen = null
        scope.launch { withContext(ioDispatcher) { store.acknowledge() } }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(SettingsRes.string.crash_prompt_title)) },
        text = { Text(stringResource(SettingsRes.string.crash_prompt_body), maxLines = 6, overflow = TextOverflow.Ellipsis) },
        confirmButton = {
            if (latest != null) {
                TextButton({
                    unseen = null
                    scope.launch {
                        val text = withContext(ioDispatcher) { store.read(latest.name).orEmpty() }
                        export(oneReport(latest.name, text))
                        withContext(ioDispatcher) { store.acknowledge() }
                    }
                }) { Text(stringResource(if (sharing) SettingsRes.string.crash_prompt_share else SettingsRes.string.crash_prompt_save)) }
            }
        },
        dismissButton = {
            TextButton(dismiss) { Text(stringResource(SettingsRes.string.crash_prompt_dismiss)) }
        },
    )
}
