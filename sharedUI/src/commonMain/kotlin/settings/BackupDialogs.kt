package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoRestore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BACKUP_PASSWORD_MIN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestorePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto_sections_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_action
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_password
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_password_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_password_mismatch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_password_repeat
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_password_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_password_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_merge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_merge_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_password_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_password_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_password_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_replace
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_replace_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_repo_changed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_repo_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_repo_same
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_repos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_extensions_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_history
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_history_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_network
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_network_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_personalization
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_personalization_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_playlists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_playlists_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_secrets
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_secrets_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_settings_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_titles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_titles_hint
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

internal val BackupSection.label: StringResource get() = when (this) {
    BackupSection.TITLES -> Res.string.data_section_titles
    BackupSection.HISTORY -> Res.string.data_section_history
    BackupSection.PLAYLISTS -> Res.string.data_section_playlists
    BackupSection.EXTENSIONS -> Res.string.data_section_extensions
    BackupSection.SETTINGS -> Res.string.data_section_settings
    BackupSection.PERSONALIZATION -> Res.string.data_section_personalization
    BackupSection.NETWORK -> Res.string.data_section_network
    BackupSection.SECRETS -> Res.string.data_section_secrets
}

private val BackupSection.hint: StringResource get() = when (this) {
    BackupSection.TITLES -> Res.string.data_section_titles_hint
    BackupSection.HISTORY -> Res.string.data_section_history_hint
    BackupSection.PLAYLISTS -> Res.string.data_section_playlists_hint
    BackupSection.EXTENSIONS -> Res.string.data_section_extensions_hint
    BackupSection.SETTINGS -> Res.string.data_section_settings_hint
    BackupSection.PERSONALIZATION -> Res.string.data_section_personalization_hint
    BackupSection.NETWORK -> Res.string.data_section_network_hint
    BackupSection.SECRETS -> Res.string.data_section_secrets_hint
}

/** One checkbox row per section of [offered], each with what it holds (ADR 0008); the ones not [enabled] cannot be ticked. */
@Composable
private fun SectionChecks(offered: List<BackupSection>, picked: SnapshotStateList<BackupSection>, enabled: (BackupSection) -> Boolean = { true }) {
    offered.forEach { s ->
        Row(
            Modifier.fillMaxWidth().toggleable(s in picked, enabled(s), Role.Checkbox) { on -> if (on) picked.add(s) else picked.remove(s) }.testTag("section-${s.name}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(s in picked, null, enabled = enabled(s))
            Column(Modifier.padding(start = 8.dp)) {
                Text(stringResource(s.label))
                Text(stringResource(s.hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * ADR 0008: the sections an automatic backup holds. Secrets is never offered, since an automatic backup is never encrypted.
 * [onConfirm] gets the ticked sections; Save is off while none is ticked.
 */
@Composable
internal fun AutoBackupSectionsDialog(initial: Set<BackupSection>, onDismiss: () -> Unit, onConfirm: (Set<BackupSection>) -> Unit) {
    val picked = remember { (initial - BackupSection.SECRETS).toMutableStateList() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.data_auto_sections)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionChecks(BackupSection.entries - BackupSection.SECRETS, picked)
                Text(stringResource(Res.string.data_auto_sections_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Save, {
                onDismiss()
                onConfirm(picked.toSet())
            }, enabled = picked.isNotEmpty())
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/**
 * ADR 0008: the sections to back up, every one but Secrets ticked to start. ADR 0008: an optional password, typed twice; Secrets can be ticked only
 * once it is set, and is unticked again when it is cleared. [onConfirm] gets null for a plain backup.
 */
@Composable
internal fun BackupSectionsDialog(onDismiss: () -> Unit, onConfirm: (Set<BackupSection>, password: String?) -> Unit) {
    val picked = remember { DEFAULT_BACKUP_SECTIONS.toMutableStateList() }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val short = password.isNotEmpty() && password.length < BACKUP_PASSWORD_MIN
    val mismatch = repeat.isNotEmpty() && repeat != password
    val encrypted = password.length >= BACKUP_PASSWORD_MIN && repeat == password
    DisposableEffect(encrypted) {
        if (!encrypted) picked.remove(BackupSection.SECRETS)
        onDispose {}
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.data_backup_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionChecks(BackupSection.entries, picked) { it != BackupSection.SECRETS || encrypted }
                Text(stringResource(Res.string.data_backup_password_title), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    password, { password = it }, Modifier.fillMaxWidth().testTag("backup-password"),
                    label = { Text(stringResource(Res.string.data_backup_password)) },
                    supportingText = { Text(stringResource(if (short) Res.string.data_backup_password_short else Res.string.data_backup_password_hint, BACKUP_PASSWORD_MIN)) },
                    isError = short, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (password.isNotEmpty()) {
                    OutlinedTextField(
                        repeat, { repeat = it }, Modifier.fillMaxWidth().testTag("backup-password-repeat"),
                        label = { Text(stringResource(Res.string.data_backup_password_repeat)) },
                        supportingText = if (mismatch) ({ Text(stringResource(Res.string.data_backup_password_mismatch)) }) else null,
                        isError = mismatch, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(Res.string.data_backup_action),
                Icons.Default.Save,
                {
                    onDismiss()
                    onConfirm(if (encrypted) picked.toSet() else picked.toSet() - BackupSection.SECRETS, password.takeIf { encrypted })
                },
                enabled = picked.isNotEmpty() && (password.isEmpty() || encrypted),
            )
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/**
 * ADR 0008: the sections the file holds, all ticked; merge or replace (merge to start); and, while Extensions is ticked, the file's repos to trust,
 * the ones with the key trusted now or a new one ticked to start.
 */
@Composable
internal fun RestoreDialog(preview: RestorePreview, onDismiss: () -> Unit, onConfirm: (trusted: Set<String>, sections: Set<BackupSection>, mode: RestoreMode) -> Unit) {
    val offered = BackupSection.entries.filter { it in preview.sections }
    val picked = remember(preview) { offered.toMutableStateList() }
    val checked = remember(preview) { preview.repos.filter { it.trustedByDefault }.map { it.url }.toMutableStateList() }
    var mode by remember(preview) { mutableStateOf(RestoreMode.MERGE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.data_restore_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.data_restore_body, localizedDateTime(Instant.fromEpochMilliseconds(preview.createdAtMillis), TimeZone.currentSystemDefault(), TextLength.MEDIUM, TextLength.MEDIUM)))
                SectionChecks(offered, picked)
                Text(stringResource(Res.string.data_restore_mode), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    RestoreMode.entries.forEachIndexed { i, m ->
                        SegmentedButton(mode == m, { mode = m }, SegmentedButtonDefaults.itemShape(i, RestoreMode.entries.size), Modifier.testTag("mode-${m.name}")) {
                            Text(stringResource(if (m == RestoreMode.MERGE) Res.string.data_restore_merge else Res.string.data_restore_replace))
                        }
                    }
                }
                Text(
                    stringResource(if (mode == RestoreMode.MERGE) Res.string.data_restore_merge_hint else Res.string.data_restore_replace_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (mode == RestoreMode.REPLACE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (BackupSection.EXTENSIONS in picked && preview.repos.isNotEmpty()) {
                    Text(stringResource(Res.string.data_restore_repos), style = MaterialTheme.typography.titleSmall)
                    preview.repos.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(r.url in checked, { on -> if (on) checked.add(r.url) else checked.remove(r.url) })
                            Column {
                                Text(r.url)
                                Text(r.fingerprint, fontFamily = FontFamily.Monospace)
                                Text(
                                    stringResource(
                                        when (r.status) {
                                            RepoRestore.NEW -> Res.string.data_restore_repo_new
                                            RepoRestore.SAME_KEY -> Res.string.data_restore_repo_same
                                            RepoRestore.OTHER_KEY -> Res.string.data_restore_repo_changed
                                        },
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (r.status == RepoRestore.OTHER_KEY) MaterialTheme.colorScheme.error else Color.Unspecified,
                                )
                            }
                        }
                    }
                }
                if (picked.isEmpty()) Text(stringResource(Res.string.data_restore_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(Res.string.data_restore_confirm),
                Icons.Default.Restore,
                {
                    onDismiss()
                    onConfirm(if (BackupSection.EXTENSIONS in picked) checked.toSet() else emptySet(), picked.toSet(), mode)
                },
                enabled = picked.isNotEmpty(),
            )
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/** ADR 0008: asks for an encrypted backup's password; [onSubmit] returns the error to show, or null once the file is open. */
@Composable
internal fun BackupPasswordDialog(onDismiss: () -> Unit, onSubmit: suspend (String) -> String?) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun submit() {
        if (busy || password.isEmpty()) return
        busy = true
        scope.launch {
            error = onSubmit(password)
            busy = false
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.data_restore_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.data_restore_password_body))
                OutlinedTextField(
                    password, {
                        password = it
                        error = null
                    }, Modifier.fillMaxWidth().testTag("restore-password"),
                    label = { Text(stringResource(Res.string.data_backup_password)) },
                    supportingText = error?.let { { Text(it) } },
                    isError = error != null, singleLine = true, enabled = !busy, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.data_restore_password_open), Icons.Default.LockOpen, { submit() }, enabled = !busy && password.isNotEmpty()) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
