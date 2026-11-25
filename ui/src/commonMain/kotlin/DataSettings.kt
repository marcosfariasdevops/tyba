package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.Icons
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.library.AUTO_BACKUP_KEEP_MAX
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupFolder
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupInterval
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupIntervalPref
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupKeepPref
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupSectionsPref
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.list
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.StringResource
import io.gitlab.marcosfariasdev.tyba.core.library.AutoBackupLastPref
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.set
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.Add
import io.gitlab.marcosfariasdev.tyba.core.library.addRssFeed
import androidx.compose.material3.TextButton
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
import io.github.vinceglb.filekit.write
import io.github.vinceglb.filekit.writeString
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.categoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.setCategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.clearCategories
import io.gitlab.marcosfariasdev.tyba.core.library.backupFileName
import io.gitlab.marcosfariasdev.tyba.core.library.exportBackup
import io.gitlab.marcosfariasdev.tyba.core.library.exportOpml
import io.gitlab.marcosfariasdev.tyba.core.library.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.core.library.importFile
import io.gitlab.marcosfariasdev.tyba.core.library.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.core.library.MihonPreview
import io.gitlab.marcosfariasdev.tyba.core.library.isMihonBackup
import io.gitlab.marcosfariasdev.tyba.core.library.previewMihon
import io.gitlab.marcosfariasdev.tyba.core.library.BackupRejected
import io.gitlab.marcosfariasdev.tyba.core.library.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.core.library.isEncryptedBackup
import io.gitlab.marcosfariasdev.tyba.core.library.WrongBackupPassword
import io.gitlab.marcosfariasdev.tyba.core.library.RestorePreview
import io.gitlab.marcosfariasdev.tyba.core.library.previewRestore
import io.gitlab.marcosfariasdev.tyba.core.library.restoreBackup
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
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
    var pickingBackup by remember { mutableStateOf(false) }
    var backupSections by remember { mutableStateOf(DEFAULT_BACKUP_SECTIONS) }
    var backupPassword by remember { mutableStateOf<String?>(null) }
    var mihon by remember { mutableStateOf<MihonPreview?>(null) }
    var mihonResult by remember { mutableStateOf<MihonImportResult?>(null) }
    var lockedFile by remember { mutableStateOf<ByteArray?>(null) }
    val folderValue = rememberPref(library, AutoBackupFolderPref).value
    val lastValue = rememberPref(library, AutoBackupLastPref).value
    var folderName by remember { mutableStateOf<String?>(null) }
    val interval = rememberPref(library, AutoBackupIntervalPref).value
    val keep = rememberPref(library, AutoBackupKeepPref).value
    val autoSections = rememberPref(library, AutoBackupSectionsPref).value
    var pickingAutoSections by remember { mutableStateOf(false) }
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
        if (file != null && isMihonBackup(file.name)) scope.launch {
            try {
                mihon = library.previewMihon(file.readBytes())
            } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                notices.show(getString(Res.string.common_failed, e.errorText()))
            }
        } else if (file != null) launchOp {
            when (val o = library.importFile(file.name, file.readBytes())) {
                ImportOutcome.Unknown -> getString(Res.string.data_unknown_type)
                is ImportOutcome.Imported -> o.result.let { getString(Res.string.data_import_result, it.added, it.existing, it.groups, it.skipped) }
            }
        }
    }
    val opmlSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        if (file != null) launchOp { file.writeString(library.exportOpml()); getString(Res.string.data_exported) }
    }
    val backupSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        val password = backupPassword.also { backupPassword = null }
        if (file != null) launchOp { file.write(library.exportBackup(backupSections, password)); getString(Res.string.data_backed_up) }
    }
    val restorePicker = rememberFilePickerLauncher(type = FileKitType.File()) { file ->
        if (file != null) scope.launch {
            try {
                val bytes = file.readBytes()
                if (isEncryptedBackup(bytes)) lockedFile = bytes else pendingRestore = library.previewRestore(bytes)
            } catch (e: CancellationException) { throw e } catch (e: Throwable) {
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

    mihon?.let { preview ->
        MihonImportDialog(library, preview, { mihon = null }) { result, reposAdded ->
            mihon = null
            if (result.notImported.isNotEmpty()) mihonResult = result
            scope.launch {
                notices.show(
                    listOfNotNull(
                        getString(Res.string.mihon_result, result.added, result.merged, result.notImported.size),
                        reposAdded.takeIf { it > 0 }?.let { getPluralString(Res.plurals.mihon_result_repos, it, it) },
                    ).joinToString(". "),
                )
            }
        }
    }
    mihonResult?.let { MihonNotImportedDialog(it) { mihonResult = null } }
    lockedFile?.let { bytes ->
        BackupPasswordDialog({ lockedFile = null }) { password ->
            try {
                pendingRestore = library.previewRestore(bytes, password)
                lockedFile = null
                null
            } catch (e: CancellationException) { throw e } catch (e: WrongBackupPassword) { getString(Res.string.data_restore_password_wrong) } catch (e: BackupRejected) { e.errorText() }
        }
    }
    pendingRestore?.let { preview ->
        RestoreDialog(preview, { pendingRestore = null }) { trusted, sections, mode ->
            launchOp {
                val r = library.restoreBackup(preview, trusted, sections, mode)
                val failed = r.extensions.filter { !it.installed }
                listOfNotNull(
                    if (r.droppedGrants == 0) getString(Res.string.data_restored) else getString(Res.string.data_restored_dropped, r.droppedGrants),
                    failed.takeIf { it.isNotEmpty() }?.let { f -> getPluralString(Res.plurals.data_restore_extensions_failed, f.size, f.size, f.joinToString { it.name }) },
                ).joinToString(". ")
            }
        }
    }
    if (pickingBackup) BackupSectionsDialog({ pickingBackup = false }) { picked, password ->
        backupSections = picked
        backupPassword = password
        backupSaver.launch(backupFileName(library.clock()).removeSuffix(".gz"), "gz")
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
            Setting.failedTitle,
            hint = if (failed.isEmpty()) stringResource(Res.string.failed_none) else stringResource(Res.string.failed_count, failed.size),
            modifier = Modifier.testTag("failed-entry"),
            onClick = LocalShell.current.nav::openFailedSubscriptions,
        ) { if (failed.isNotEmpty()) Badge(containerColor = MaterialTheme.colorScheme.error) { Text("${failed.size}") } }
        var adding by remember { mutableStateOf(false) }
        ActionRow(Setting.dataAddFeed, stringResource(Res.string.data_add_feed_action), !busy) { adding = true }
        if (adding) AddFeedDialog(library) { adding = false }
        ActionRow(Setting.dataImport, stringResource(Res.string.data_choose_file), !busy) { importer.launch() }
        ActionRow(Setting.dataExport, stringResource(Res.string.data_export_action), !busy) { opmlSaver.launch("tyba-subscriptions", "opml") }
        ChoiceRow(
            Setting.dataCategoryMode,
            listOf(
                CategoryMode.OFF to stringResource(Res.string.data_category_off),
                CategoryMode.CHANNEL to stringResource(Res.string.data_category_channel),
                CategoryMode.VIDEO to stringResource(Res.string.data_category_video),
            ),
            mode, hint = stringResource(modeHint),
        ) { scope.launch { library.setCategoryMode(it) } }
        var confirmClear by remember { mutableStateOf(false) }
        ActionRow(Setting.dataClearCategories, stringResource(Res.string.data_clear_categories_action), !busy) { confirmClear = true }
        if (confirmClear) ConfirmDialog(
            title = stringResource(Res.string.data_clear_categories_title),
            text = stringResource(Res.string.data_clear_categories_body),
            confirmLabel = stringResource(Res.string.data_clear_categories_action),
            destructive = true,
            onConfirm = { launchOp { library.clearCategories(); getString(Res.string.data_categories_cleared) } },
            onDismiss = { confirmClear = false },
        )
    }

    if (pickingAutoSections) AutoBackupSectionsDialog(
        autoSections, { pickingAutoSections = false },
        { picked -> scope.launch { library.set(AutoBackupSectionsPref, picked) } },
    )

    Section(SettingsSection.BACKUP, shown) {
        ActionRow(Setting.dataBackup, stringResource(Res.string.data_backup_action), !busy) { pickingBackup = true }
        ActionRow(Setting.dataRestore, stringResource(Res.string.data_choose_file), !busy) { restorePicker.launch() }
        val last = lastValue?.toLongOrNull()?.let { stringResource(Res.string.data_last_backup, DateFormat.getDateTimeInstance().format(Date(it))) }
        ActionRow(
            Setting.dataAuto,
            stringResource(if (folderValue == null) Res.string.data_choose_folder else Res.string.data_change_folder), !busy,
            hint = listOfNotNull(folderName ?: stringResource(Res.string.data_auto_hint), last.takeIf { folderValue != null }).joinToString(" · "),
            secondary = stringResource(Res.string.data_turn_off).takeIf { folderValue != null },
            onSecondary = { launchOp { library.set(AutoBackupFolderPref, null); getString(Res.string.data_auto_off) } },
        ) { folderPicker.launch() }
        if (folderValue != null) {
            var intervalDrag by remember(interval) { mutableStateOf(interval.ordinal.toFloat()) }
            val shownInterval = AutoBackupInterval.entries[intervalDrag.roundToInt().coerceIn(AutoBackupInterval.entries.indices)]
            SliderSetting(
                stringResource(Res.string.data_auto_interval), stringResource(shownInterval.label), intervalDrag,
                0f..AutoBackupInterval.entries.lastIndex.toFloat(), AutoBackupInterval.entries.size - 2, "autobackup-interval",
                { intervalDrag = it }, { scope.launch { library.set(AutoBackupIntervalPref, shownInterval) } },
            )
            var keepDrag by remember(keep) { mutableStateOf(keep.toFloat()) }
            val shownKeep = keepDrag.roundToInt().coerceIn(1, AUTO_BACKUP_KEEP_MAX)
            SliderSetting(
                stringResource(Res.string.data_auto_keep), pluralStringResource(Res.plurals.data_auto_keep_value, shownKeep, shownKeep), keepDrag,
                1f..AUTO_BACKUP_KEEP_MAX.toFloat(), AUTO_BACKUP_KEEP_MAX - 2, "autobackup-keep",
                { keepDrag = it }, { scope.launch { library.set(AutoBackupKeepPref, shownKeep) } },
            )
        }
        // why: shown before a folder is chosen, so what the automatic backups hold can be picked first
        SettingRow(
            Setting.dataAutoSections, autoSections.sortedBy { it.ordinal }.map { stringResource(it.label) }.joinToString(", "),
            Modifier.testTag("autobackup-sections"), { pickingAutoSections = true }, !busy,
        ) { OutlinedButton({ pickingAutoSections = true }, enabled = !busy) { Text(stringResource(Res.string.data_auto_sections_action)) } }
    }
}

private val AutoBackupInterval.label: StringResource get() = when (this) {
    AutoBackupInterval.HOURS_6 -> Res.string.data_auto_interval_6h
    AutoBackupInterval.HOURS_12 -> Res.string.data_auto_interval_12h
    AutoBackupInterval.HOURS_24 -> Res.string.data_auto_interval_24h
    AutoBackupInterval.DAYS_2 -> Res.string.data_auto_interval_2d
    AutoBackupInterval.WEEK -> Res.string.data_auto_interval_week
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

/** The chosen auto-backup folder, reached through FileKit; every call fails when none is set. */
internal fun autoBackupFolder(library: Library): AutoBackupFolder = object : AutoBackupFolder {
    private suspend fun dir(): PlatformFile = folder(library) ?: error("no folder")
    override suspend fun write(name: String, bytes: ByteArray) { (dir() / name).write(bytes) }
    override suspend fun list(): List<String> = dir().list().map { it.name }
    override suspend fun delete(name: String) { (dir() / name).delete() }
}

/** A slider row for a setting: [title] and [valueLabel] above, the slider below; [onFinished] gets the value when the drag ends. */
@Composable
private fun SliderSetting(
    title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, tag: String,
    onChange: (Float) -> Unit, onFinished: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title)
            Text(valueLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value, onChange, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = title },
            valueRange = range, steps = steps, onValueChangeFinished = onFinished,
        )
    }
}
