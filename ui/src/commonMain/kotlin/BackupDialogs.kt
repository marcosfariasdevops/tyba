package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.RepoRestore
import io.gitlab.marcosfariasdev.tyba.core.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.core.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.core.library.RestorePreview
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.text.DateFormat
import java.util.Date

private val BackupSection.label: StringResource get() = when (this) {
    BackupSection.TITLES -> Res.string.data_section_titles
    BackupSection.HISTORY -> Res.string.data_section_history
    BackupSection.PLAYLISTS -> Res.string.data_section_playlists
    BackupSection.EXTENSIONS -> Res.string.data_section_extensions
    BackupSection.SETTINGS -> Res.string.data_section_settings
    BackupSection.PERSONALIZATION -> Res.string.data_section_personalization
    BackupSection.NETWORK -> Res.string.data_section_network
}

private val BackupSection.hint: StringResource get() = when (this) {
    BackupSection.TITLES -> Res.string.data_section_titles_hint
    BackupSection.HISTORY -> Res.string.data_section_history_hint
    BackupSection.PLAYLISTS -> Res.string.data_section_playlists_hint
    BackupSection.EXTENSIONS -> Res.string.data_section_extensions_hint
    BackupSection.SETTINGS -> Res.string.data_section_settings_hint
    BackupSection.PERSONALIZATION -> Res.string.data_section_personalization_hint
    BackupSection.NETWORK -> Res.string.data_section_network_hint
}

/** One checkbox row per section of [offered], each with what it holds (ADR 0085). */
@Composable
private fun SectionChecks(offered: List<BackupSection>, picked: MutableList<BackupSection>) {
    offered.forEach { s ->
        Row(
            Modifier.fillMaxWidth().toggleable(s in picked, role = Role.Checkbox) { on -> if (on) picked.add(s) else picked.remove(s) }.testTag("section-${s.name}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(s in picked, null)
            Column(Modifier.padding(start = 8.dp)) {
                Text(stringResource(s.label))
                Text(stringResource(s.hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** ADR 0085: the sections to back up, every one ticked to start. */
@Composable
internal fun BackupSectionsDialog(onDismiss: () -> Unit, onConfirm: (Set<BackupSection>) -> Unit) {
    val picked = remember { mutableStateListOf(*BackupSection.entries.toTypedArray()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.data_backup_title)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { SectionChecks(BackupSection.entries, picked) } },
        confirmButton = {
            ConfirmButton(stringResource(Res.string.data_backup_action), Icons.Default.Save, { onDismiss(); onConfirm(picked.toSet()) }, enabled = picked.isNotEmpty())
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/**
 * ADR 0085: the sections the file holds, all ticked; merge or replace (merge to start); and, while Extensions is ticked, the file's repos to trust,
 * the ones with the key trusted now or a new one ticked to start.
 */
@Composable
internal fun RestoreDialog(preview: RestorePreview, onDismiss: () -> Unit, onConfirm: (trusted: Set<String>, sections: Set<BackupSection>, mode: RestoreMode) -> Unit) {
    val offered = BackupSection.entries.filter { it in preview.sections }
    val picked = remember(preview) { mutableStateListOf(*offered.toTypedArray()) }
    val checked = remember(preview) { mutableStateListOf(*preview.repos.filter { it.trustedByDefault }.map { it.url }.toTypedArray()) }
    var mode by remember(preview) { mutableStateOf(RestoreMode.MERGE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.data_restore_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.data_restore_body, DateFormat.getDateTimeInstance().format(Date(preview.createdAtMillis))))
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
                                    stringResource(when (r.status) {
                                        RepoRestore.NEW -> Res.string.data_restore_repo_new
                                        RepoRestore.SAME_KEY -> Res.string.data_restore_repo_same
                                        RepoRestore.OTHER_KEY -> Res.string.data_restore_repo_changed
                                    }),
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
                stringResource(Res.string.data_restore_confirm), Icons.Default.Restore,
                { onDismiss(); onConfirm(if (BackupSection.EXTENSIONS in picked) checked.toSet() else emptySet(), picked.toSet(), mode) }, enabled = picked.isNotEmpty(),
            )
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
