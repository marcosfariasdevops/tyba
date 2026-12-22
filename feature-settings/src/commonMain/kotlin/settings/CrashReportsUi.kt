package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

class Export(val baseName: String, val extension: String, val mime: String, val bytes: ByteArray)

/** Exports a file the user chose to give away: the share sheet where there is one, a save dialog otherwise. Nothing is ever sent without this. */
@Composable
fun rememberExporter(): (Export) -> Unit {
    val sharer = rememberFileSharer()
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
            sharer.share("${export.baseName}.${export.extension}", export.mime, export.bytes)
        } else {
            pending = export
            saver.launch(export.baseName, defaultExtension = export.extension)
        }
    }
}

private fun oneReport(name: String, text: String) = Export(name.removeSuffix(".txt"), "txt", "text/plain", text.encodeToByteArray())

private fun allReports(): Export? = CrashReports.exportAll()?.let { Export("tyba-crash-reports", "zip", "application/zip", it) }

private fun formatTime(report: CrashReport): String = localizedDateTime(report.time, TimeZone.currentSystemDefault(), TextLength.MEDIUM, TextLength.SHORT)

/** Settings > About & diagnostics > Crash reports: what the app saved when it crashed, to read, share or delete. */
@Composable
fun CrashReportsPage(onClose: () -> Unit) {
    val store = CrashReports.store
    var reports by remember { mutableStateOf(store?.reports().orEmpty()) }
    var open by remember { mutableStateOf<CrashReport?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val export = rememberExporter()
    val sharing = rememberFileSharer() != null
    FullWindowPage(stringResource(SettingsRes.string.crash_reports), onClose) {
        Column(Modifier.fillMaxWidth()) {
            if (reports.isEmpty()) {
                Text(stringResource(SettingsRes.string.crash_reports_empty), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(Modifier.padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextButton({ allReports()?.let(export) }) { Text(stringResource(if (sharing) SettingsRes.string.crash_share_all else SettingsRes.string.crash_save_all)) }
                    TextButton({ confirmDelete = true }) { Text(stringResource(SettingsRes.string.crash_delete_all)) }
                }
                ScrollingText {
                    reports.forEach { r ->
                        SettingRow(formatTime(r), r.summary, onClick = { open = r }) { Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
    open?.let { r ->
        val text = remember(r) { store?.read(r.name).orEmpty() }
        FullWindowPage(formatTime(r), { open = null }) {
            Row(Modifier.padding(horizontal = Spacing.gutter)) {
                TextButton({ export(oneReport(r.name, text)) }) { Text(stringResource(if (sharing) SettingsRes.string.crash_share else SettingsRes.string.crash_save)) }
            }
            ScrollingText { Text(text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.crash_delete_all),
            text = stringResource(SettingsRes.string.crash_delete_body),
            confirmLabel = stringResource(SettingsRes.string.crash_delete_all),
            destructive = true,
            onConfirm = {
                CrashReports.deleteAll()
                reports = emptyList()
                confirmDelete = false
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Asked once at the start after a crash; the report leaves the device only if the user taps Share. */
@Composable
fun CrashPrompt() {
    val store = CrashReports.store ?: return
    var shown by remember { mutableStateOf(store.hasUnseen()) }
    if (!shown) return
    val export = rememberExporter()
    val sharing = rememberFileSharer() != null
    val latest = remember { store.reports().firstOrNull() }
    AlertDialog(
        onDismissRequest = {
            store.acknowledge()
            shown = false
        },
        title = { Text(stringResource(SettingsRes.string.crash_prompt_title)) },
        text = { Text(stringResource(SettingsRes.string.crash_prompt_body), maxLines = 6, overflow = TextOverflow.Ellipsis) },
        confirmButton = {
            if (latest != null) {
                TextButton({
                    export(oneReport(latest.name, store.read(latest.name).orEmpty()))
                    store.acknowledge()
                    shown = false
                }) { Text(stringResource(if (sharing) SettingsRes.string.crash_prompt_share else SettingsRes.string.crash_prompt_save)) }
            }
        },
        dismissButton = {
            TextButton({
                store.acknowledge()
                shown = false
            }) { Text(stringResource(SettingsRes.string.crash_prompt_dismiss)) }
        },
    )
}
