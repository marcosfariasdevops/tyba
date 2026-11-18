package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.core.extension.UnsignedExtension
import io.gitlab.marcosfariasdev.tyba.core.extension.installUnsigned
import io.gitlab.marcosfariasdev.tyba.core.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.core.extension.readExtensionArchive
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ManualInstallSection(library: Library, shown: SettingsSection?) {
    val r = rememberActionRunner()
    var pending by remember { mutableStateOf<UnsignedExtension?>(null) }
    var pasting by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    // why: Android reports .tar.gz and .jar under assorted MIME types, so the picker takes any file and the archive is sniffed by its bytes
    val picker = rememberFilePickerLauncher(type = FileKitType.File()) { file ->
        if (file != null) r.run { done = null; pending = readExtensionArchive(file.readBytes()) }
    }

    Section(SettingsSection.MANUAL_INSTALL, shown) {
        SettingNote(stringResource(Res.string.ext_manual_hint))
        ActionRow(
            stringResource(Res.string.ext_manual_title), stringResource(Res.string.ext_manual_formats),
            action = stringResource(Res.string.ext_manual_file), enabled = !r.busy,
            secondary = stringResource(Res.string.ext_manual_paste), onSecondary = { done = null; pasting = true },
        ) { picker.launch() }
        r.error?.let { SettingNote(stringResource(Res.string.common_failed, it), MaterialTheme.colorScheme.error) }
        done?.let { SettingNote(stringResource(Res.string.ext_manual_done, it)) }
    }

    if (pasting) PasteDialog(onDismiss = { pasting = false }) { manifest, code ->
        pasting = false
        r.run { pending = parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()) }
    }
    pending?.let { ext ->
        val m = ext.manifest
        AlertDialog(
            onDismissRequest = { pending = null },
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
                TextButton({ pending = null; r.run { library.installUnsigned(ext, approved = true); done = m.name } }) { Text(stringResource(Res.string.ext_install)) }
            },
            dismissButton = { TextButton({ pending = null }) { Text(stringResource(Res.string.common_cancel)) } },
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
        confirmButton = { TextButton({ onSubmit(manifest, code) }, enabled = manifest.isNotBlank() && code.isNotBlank()) { Text(stringResource(Res.string.ext_manual_review)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
