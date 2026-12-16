package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readExtensionArchive
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_confirm_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_file
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_formats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_paste
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_paste_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_review
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_warning
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_page_no_domains
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.label
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ManualInstallSection(shown: SettingsSection?, onInstall: suspend (UnsignedExtension, Set<String>) -> Unit) {
    val r = rememberActionRunner()
    // why: several files can be picked at once; each still gets its own unsigned-code approval, one dialog after the other
    var pending by remember { mutableStateOf<List<UnsignedExtension>>(emptyList()) }
    var pasting by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<List<String>>(emptyList()) }
    var rejected by remember { mutableStateOf<List<String>>(emptyList()) }
    fun reset() {
        done = emptyList()
        rejected = emptyList()
    }
    // why: Android reports .tar.gz and .jar under assorted MIME types, so the picker takes any file and the archive is sniffed by its bytes
    val picker = rememberFilePickerLauncher(type = FileKitType.File(), mode = FileKitMode.Multiple()) { files ->
        if (!files.isNullOrEmpty()) {
            r.run {
                reset()
                // why: user-triggered (a picked file); a file that cannot be read or is no extension archive is reported by name, whatever the reader throws; a cancellation is not caught
                val read = files.map { f -> f.name to runCatchingContained { readExtensionArchive(f.readBytes()) } }
                rejected = read.mapNotNull { (name, res) -> res.exceptionOrNull()?.let { "$name: ${it.errorText()}" } }
                pending = read.mapNotNull { it.second.getOrNull() }
            }
        }
    }

    Section(SettingsSection.MANUAL_INSTALL, shown) {
        SettingNote(stringResource(Res.string.ext_manual_hint))
        ActionRow(
            stringResource(Res.string.ext_manual_title),
            stringResource(Res.string.ext_manual_formats),
            action = stringResource(Res.string.ext_manual_file),
            enabled = !r.busy,
            secondary = stringResource(Res.string.ext_manual_paste),
            onSecondary = {
                reset()
                pasting = true
            },
        ) { picker.launch() }
        r.error?.let { ErrorNote(it, stringResource(Res.string.common_failed, errorSummary(it)), r.retry, "ext-action-error") }
        rejected.forEach { ErrorNote(it, stringResource(Res.string.common_failed, errorSummary(it)), tag = "ext-rejected") }
        if (done.isNotEmpty()) SettingNote(stringResource(Res.string.ext_manual_done, done.joinToString(", ")))
    }

    if (pasting) {
        PasteDialog(onDismiss = { pasting = false }) { manifest, code ->
            pasting = false
            r.run { pending = listOf(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray())) }
        }
    }
    pending.firstOrNull()?.let { ext ->
        val m = ext.manifest
        AlertDialog(
            onDismissRequest = { pending = pending.drop(1) },
            title = { Text(stringResource(Res.string.ext_manual_confirm_title, m.name, m.version), Modifier.semantics { heading() }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.ext_manual_warning), color = MaterialTheme.colorScheme.error)
                    Text(stringResource(Res.string.ext_approve_text))
                    if (m.domains.isEmpty()) Text(stringResource(Res.string.ext_page_no_domains))
                    m.domains.sorted().forEach { Text(it, fontFamily = FontFamily.Monospace) }
                }
            },
            confirmButton = {
                ConfirmButton(stringResource(Res.string.ext_install), Icons.Default.FileDownload, {
                    pending = pending.drop(1)
                    r.run {
                        onInstall(ext, m.domains.toSet())
                        done = done + m.name
                    }
                })
            },
            dismissButton = { TextButton({ pending = pending.drop(1) }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
}

@Composable
private fun PasteDialog(onDismiss: () -> Unit, onSubmit: (manifest: String, code: String) -> Unit) {
    var manifest by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.ext_manual_paste_title), Modifier.semantics { heading() }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(manifest, { manifest = it }, Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 160.dp), label = { Text("manifest.json") }, textStyle = mono)
                OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 220.dp), label = { Text(stringResource(Res.string.ext_manual_code)) }, textStyle = mono)
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.ext_manual_review), Icons.Default.Check, { onSubmit(manifest, code) }, enabled = manifest.isNotBlank() && code.isNotBlank()) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
