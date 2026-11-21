package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupLastPref
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.set
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.Add
import io.gitlab.marcosfariasdev.tyba.core.library.addRssFeed
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.Badge
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.vinceglb.filekit.BookmarkData
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.bookmarkData
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberDirectoryPickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.fromBookmarkData
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.readString
import io.github.vinceglb.filekit.write
import io.github.vinceglb.filekit.writeString
import io.gitlab.marcosfariasdev.tyba.core.library.ImportResult
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.categoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.setCategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.clearCategories
import io.gitlab.marcosfariasdev.tyba.core.library.backupFileName
import io.gitlab.marcosfariasdev.tyba.core.library.exportBackup
import io.gitlab.marcosfariasdev.tyba.core.library.exportOpml
import io.gitlab.marcosfariasdev.tyba.core.library.importFreeTube
import io.gitlab.marcosfariasdev.tyba.core.library.importNewPipe
import io.gitlab.marcosfariasdev.tyba.core.library.importOpml
import io.gitlab.marcosfariasdev.tyba.core.library.importTakeout
import io.gitlab.marcosfariasdev.tyba.core.library.RestorePreview
import io.gitlab.marcosfariasdev.tyba.core.library.previewRestore
import io.gitlab.marcosfariasdev.tyba.core.library.restoreBackup
import io.gitlab.marcosfariasdev.tyba.core.extension.RepoRestore
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.text.DateFormat
import java.util.Date
import kotlin.io.encoding.Base64

private suspend fun folder(library: Library): PlatformFile? =
    library.prefValue(AutoBackupFolderPref)?.let { PlatformFile.fromBookmarkData(BookmarkData(Base64.decode(it))) }

@Composable
internal fun DataSettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val notices = LocalNotices.current
    var pendingRestore by remember { mutableStateOf<RestorePreview?>(null) }
    val folderValue = rememberPref(library, AutoBackupFolderPref).value
    val lastValue = rememberPref(library, AutoBackupLastPref).value
    var folderName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(folderValue) {
        folderName = if (folderValue == null) null else runCatching { folder(library)?.name }.getOrNull()
    }

    fun launchOp(errorKey: suspend (Throwable) -> String = { getString(Res.string.common_failed, it.errorText()) }, block: suspend () -> String) {
        scope.launch {
            busy = true
            try { notices.show(try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { errorKey(e) }) } finally { busy = false }
        }
    }

    val importer = rememberFilePickerLauncher(type = FileKitType.File()) { file ->
        if (file != null) launchOp {
            val name = file.name.lowercase()
            val r: ImportResult? = when {
                name.endsWith(".opml") || name.endsWith(".xml") -> library.importOpml(file.readString())
                name.endsWith(".csv") -> library.importTakeout(file.readString())
                name.endsWith(".zip") -> library.importNewPipe(file.readBytes())
                name.endsWith(".json") -> file.readBytes().let {
                    if (it.decodeToString().contains("\"app_version\"")) library.importNewPipe(it) else library.importFreeTube(it.decodeToString())
                }
                name.endsWith(".db") -> library.importFreeTube(file.readString())
                else -> null
            }
            if (r == null) getString(Res.string.data_unknown_type)
            else getString(Res.string.data_import_result, r.added, r.existing, r.groups, r.skipped)
        }
    }
    val opmlSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        if (file != null) launchOp { file.writeString(library.exportOpml()); getString(Res.string.data_exported) }
    }
    val backupSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        if (file != null) launchOp { file.write(library.exportBackup()); getString(Res.string.data_backed_up) }
    }
    val restorePicker = rememberFilePickerLauncher(type = FileKitType.File()) { file ->
        if (file != null) scope.launch {
            try { pendingRestore = library.previewRestore(file.readBytes()) } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                notices.show(getString(Res.string.common_failed, e.errorText()))
            }
        }
    }
    val folderPicker = rememberDirectoryPickerLauncher { dir ->
        if (dir != null) launchOp {
            library.set(AutoBackupFolderPref, Base64.encode(dir.bookmarkData().bytes))
            getString(Res.string.data_folder_set)
        }
    }

    pendingRestore?.let { preview ->
        val restore: suspend (Set<String>) -> String = { trusted ->
            val dropped = library.restoreBackup(preview, trusted).droppedGrants
            if (dropped == 0) getString(Res.string.data_restored) else getString(Res.string.data_restored_dropped, dropped)
        }
        if (preview.repos.isEmpty()) ConfirmDialog(
            title = stringResource(Res.string.data_restore_title),
            text = stringResource(Res.string.data_restore_body),
            confirmLabel = stringResource(Res.string.data_restore_confirm),
            onConfirm = { launchOp { restore(emptySet()) } },
            onDismiss = { pendingRestore = null },
        ) else {
            val checked = remember(preview) { mutableStateListOf(*preview.repos.filter { it.trustedByDefault }.map { it.url }.toTypedArray()) }
            AlertDialog(
                onDismissRequest = { pendingRestore = null },
                title = { Text(stringResource(Res.string.data_restore_title)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.data_restore_body))
                        Text(stringResource(Res.string.data_restore_repos), style = MaterialTheme.typography.titleSmall)
                        preview.repos.forEach { r ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(r.url in checked, { on -> if (on) checked.add(r.url) else checked.remove(r.url) })
                                Column {
                                    Text(r.url)
                                    Text(r.fingerprint, fontFamily = FontFamily.Monospace)
                                    val changed = r.status == RepoRestore.OTHER_KEY
                                    Text(
                                        stringResource(when (r.status) {
                                            RepoRestore.NEW -> Res.string.data_restore_repo_new
                                            RepoRestore.SAME_KEY -> Res.string.data_restore_repo_same
                                            RepoRestore.OTHER_KEY -> Res.string.data_restore_repo_changed
                                        }),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (changed) MaterialTheme.colorScheme.error else Color.Unspecified,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { ConfirmButton(stringResource(Res.string.data_restore_confirm), Icons.Default.Restore, { pendingRestore = null; launchOp { restore(checked.toSet()) } }) },
                dismissButton = { TextButton({ pendingRestore = null }) { Text(stringResource(Res.string.common_cancel)) } },
            )
        }
    }

    if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    Section(SettingsSection.SUBSCRIPTIONS, shown) {
        val mode by remember { library.categoryMode() }.collectAsState(CategoryMode.OFF)
        val modeHint = when (mode) {
            CategoryMode.OFF -> Res.string.data_category_off_hint
            CategoryMode.CHANNEL -> Res.string.data_category_channel_hint
            CategoryMode.VIDEO -> Res.string.data_category_video_hint
        }
        val failed by remember { library.subscriptions.failed() }.collectAsState(emptyList())
        SettingRow(
            stringResource(Res.string.failed_title),
            hint = if (failed.isEmpty()) stringResource(Res.string.failed_none) else stringResource(Res.string.failed_count, failed.size),
            modifier = Modifier.testTag("failed-entry"),
            onClick = LocalShell.current.nav::openFailedSubscriptions,
        ) { if (failed.isNotEmpty()) Badge(containerColor = MaterialTheme.colorScheme.error) { Text("${failed.size}") } }
        var adding by remember { mutableStateOf(false) }
        ActionRow(stringResource(Res.string.data_add_feed), stringResource(Res.string.data_add_feed_hint), stringResource(Res.string.data_add_feed_action), !busy) { adding = true }
        if (adding) AddFeedDialog(library) { adding = false }
        ActionRow(stringResource(Res.string.data_import), stringResource(Res.string.data_import_hint), stringResource(Res.string.data_choose_file), !busy) { importer.launch() }
        ActionRow(stringResource(Res.string.data_export), stringResource(Res.string.data_export_hint), stringResource(Res.string.data_export_action), !busy) { opmlSaver.launch("tyba-subscriptions", "opml") }
        ChoiceRow(
            stringResource(Res.string.data_category_mode), stringResource(modeHint),
            listOf(
                CategoryMode.OFF to stringResource(Res.string.data_category_off),
                CategoryMode.CHANNEL to stringResource(Res.string.data_category_channel),
                CategoryMode.VIDEO to stringResource(Res.string.data_category_video),
            ),
            mode,
        ) { scope.launch { library.setCategoryMode(it) } }
        var confirmClear by remember { mutableStateOf(false) }
        ActionRow(stringResource(Res.string.data_clear_categories), stringResource(Res.string.data_clear_categories_hint), stringResource(Res.string.data_clear_categories_action), !busy) { confirmClear = true }
        if (confirmClear) ConfirmDialog(
            title = stringResource(Res.string.data_clear_categories_title),
            text = stringResource(Res.string.data_clear_categories_body),
            confirmLabel = stringResource(Res.string.data_clear_categories_action),
            destructive = true,
            onConfirm = { launchOp { library.clearCategories(); getString(Res.string.data_categories_cleared) } },
            onDismiss = { confirmClear = false },
        )
    }

    Section(SettingsSection.BACKUP, shown) {
        ActionRow(stringResource(Res.string.data_backup), stringResource(Res.string.data_backup_hint), stringResource(Res.string.data_backup_action), !busy) {
            backupSaver.launch(backupFileName(library.clock()).removeSuffix(".gz"), "gz")
        }
        ActionRow(stringResource(Res.string.data_restore), stringResource(Res.string.data_restore_body), stringResource(Res.string.data_choose_file), !busy) { restorePicker.launch() }
        val last = lastValue?.toLongOrNull()?.let { stringResource(Res.string.data_last_backup, DateFormat.getDateTimeInstance().format(Date(it))) }
        ActionRow(
            stringResource(Res.string.data_auto), listOfNotNull(folderName ?: stringResource(Res.string.data_auto_hint), last.takeIf { folderValue != null }).joinToString(" · "),
            stringResource(if (folderValue == null) Res.string.data_choose_folder else Res.string.data_change_folder), !busy,
            secondary = stringResource(Res.string.data_turn_off).takeIf { folderValue != null },
            onSecondary = { launchOp { library.set(AutoBackupFolderPref, null); getString(Res.string.data_auto_off) } },
        ) { folderPicker.launch() }
    }
}

@Composable
private fun AddFeedDialog(library: Library, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(Res.string.data_add_feed)) },
        text = {
            Column {
                OutlinedTextField(
                    url, { url = it }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.data_add_feed_url)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.md))
                error?.let {
                    Text(stringResource(Res.string.data_add_feed_error, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(Res.string.data_add_feed_action), Icons.Default.Add,
                {
                    busy = true; error = null
                    scope.launch {
                        try {
                            library.addRssFeed(url.trim())
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.errorText()
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = url.isNotBlank() && !busy,
            )
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/** Writes a due auto-backup into the chosen folder; start-up runs it. */
internal suspend fun writeAutoBackup(library: Library, name: String, bytes: ByteArray) {
    folder(library)?.let { (it / name).write(bytes) } ?: error("no folder")
}

/** Data and backup settings, searched from Settings. */
internal val DataSearch = listOf(
    SettingEntry(SettingsSection.SUBSCRIPTIONS, Res.string.failed_title),
    SettingEntry(SettingsSection.SUBSCRIPTIONS, Res.string.data_add_feed, Res.string.data_add_feed_hint),
    SettingEntry(SettingsSection.SUBSCRIPTIONS, Res.string.data_import, Res.string.data_import_hint),
    SettingEntry(SettingsSection.SUBSCRIPTIONS, Res.string.data_export, Res.string.data_export_hint),
    SettingEntry(SettingsSection.SUBSCRIPTIONS, Res.string.data_category_mode, Res.string.data_category_off_hint),
    SettingEntry(SettingsSection.SUBSCRIPTIONS, Res.string.data_clear_categories, Res.string.data_clear_categories_hint),
    SettingEntry(SettingsSection.BACKUP, Res.string.data_backup, Res.string.data_backup_hint),
    SettingEntry(SettingsSection.BACKUP, Res.string.data_restore, Res.string.data_restore_body),
    SettingEntry(SettingsSection.BACKUP, Res.string.data_auto, Res.string.data_auto_hint),
)
