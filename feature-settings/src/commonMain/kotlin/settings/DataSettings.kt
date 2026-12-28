package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.BookmarkData
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.bookmarkData
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberDirectoryPickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.fromBookmarkData
import io.github.vinceglb.filekit.list
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import io.github.vinceglb.filekit.writeString
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_add_feed_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_add_feed_error
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_add_feed_url
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_interval_12h
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_interval_24h
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_interval_2d
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_interval_6h
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_interval_week
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_keep_value
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_auto_sections_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_backed_up
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_backup_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_categories_cleared
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_category_channel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_category_channel_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_category_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_category_video
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_category_video_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_change_folder
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_choose_file
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_choose_folder
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_clear_categories_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_clear_categories_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_clear_categories_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_export_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_exported
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_folder_set
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_import_result
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_last_backup
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restore_extensions_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restore_password_wrong
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restored
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restored_dropped
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_turn_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_unknown_type
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.failed_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.failed_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_result
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_result_repos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AUTO_BACKUP_KEEP_MAX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupInterval
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupIntervalPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupLastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupSectionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestorePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.UnlockOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.backupFileName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.landsOn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_add_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_category_off_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.io.encoding.Base64
import kotlin.math.roundToInt
import kotlin.time.Instant

private suspend fun folder(prefs: PrefStore): PlatformFile? = prefs.prefValue(AutoBackupFolderPref)?.let { PlatformFile.fromBookmarkData(BookmarkData(Base64.decode(it))) }

/** Feed & library › Subscriptions: the failed ones, adding a feed and categories. */
@Composable
@NonRestartableComposable
fun SubscriptionsSection(model: SettingsModel, shown: SettingsSection?, slots: SettingsSlots) = DataSettings(model, SettingsSection.SUBSCRIPTIONS, shown, slots)

/** Devices, sync & backup › Import and export, a page of its own: subscriptions from and to a file. */
@Composable
@NonRestartableComposable
fun TransferSection(model: SettingsModel, shown: SettingsSection?, slots: SettingsSlots) = DataSettings(model, SettingsSection.TRANSFER, shown, slots)

/** Devices, sync & backup › Backup, a page of its own. */
@Composable
@NonRestartableComposable
fun BackupSection(model: SettingsModel, shown: SettingsSection?, slots: SettingsSlots) = DataSettings(model, SettingsSection.BACKUP, shown, slots)

// why: opening a file from any of these sections can lead to an import, a restore, a Mihon backup or a password, so all carry the same file actions and dialogs; [section] is the one drawn
@Composable
private fun DataSettings(model: SettingsModel, section: SettingsSection, shown: SettingsSection?, slots: SettingsSlots) {
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val ops = rememberActionRunner()
    var pendingRestore by remember { mutableStateOf<RestorePreview?>(null) }
    var pickingBackup by remember { mutableStateOf(false) }
    var backupSections by remember { mutableStateOf(DEFAULT_BACKUP_SECTIONS) }
    var backupPassword by remember { mutableStateOf<String?>(null) }
    var mihon by remember { mutableStateOf<MihonPreview?>(null) }
    var mihonResult by remember { mutableStateOf<MihonImportResult?>(null) }
    var locked by remember { mutableStateOf<ImportOutcome.Locked?>(null) }
    val folderValue = rememberPref(model.prefs, AutoBackupFolderPref).value
    val lastValue = rememberPref(model.prefs, AutoBackupLastPref).value
    var folderName by remember { mutableStateOf<String?>(null) }
    val interval = rememberPref(model.prefs, AutoBackupIntervalPref).value
    val keep = rememberPref(model.prefs, AutoBackupKeepPref).value
    val autoSections = rememberPref(model.prefs, AutoBackupSectionsPref).value
    var pickingAutoSections by remember { mutableStateOf(false) }
    LaunchedEffect(folderValue) {
        // why: the chosen folder is the user's (a removed drive, a revoked grant), so what it throws means no name to show; a cancellation is not caught
        folderName = if (folderValue == null) null else runCatchingContained { folder(model.prefs)?.name }.getOrNull()
    }

    // why: a restore cut off half way installs only some of its extensions and an export leaves an empty file, so the whole action, its notice included, outlives the page; [ops] only waits for it, for the busy bar
    fun launchOp(block: suspend () -> String?) {
        ops.run {
            model.outliving {
                // why: user-triggered; an Error is told too, since nobody is left to receive it once the page is gone; a cancellation is not caught
                runCatchingContained { block()?.let { notices.show(it) } }
                    .onFailure { notices.show(getString(CoreRes.string.common_failed, it.errorText())) }
            }
        }
    }

    suspend fun show(o: ImportOutcome): String? = when (o) {
        is ImportOutcome.Imported -> o.result.let { getString(SettingsRes.string.data_import_result, it.added, it.existing, it.groups, it.skipped) }

        ImportOutcome.Unknown -> getString(SettingsRes.string.data_unknown_type)

        is ImportOutcome.Rejected -> getString(CoreRes.string.common_failed, o.reason)

        is ImportOutcome.Mihon -> {
            mihon = o.preview
            null
        }

        is ImportOutcome.Restore -> {
            pendingRestore = o.preview
            null
        }

        is ImportOutcome.Locked -> {
            locked = o
            null
        }
    }
    val open: (PlatformFile?) -> Unit = { file ->
        if (file != null) launchOp { show(model.openFile(file.name, file.readBytes())) }
    }
    val importer = rememberFilePickerLauncher(type = FileKitType.File(), onResult = open)
    val opmlSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        if (file != null) {
            launchOp {
                file.writeString(model.exportOpml())
                getString(SettingsRes.string.data_exported)
            }
        }
    }
    val backupSaver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        val password = backupPassword.also { backupPassword = null }
        if (file != null) {
            launchOp {
                file.write(model.export(backupSections, password))
                getString(SettingsRes.string.data_backed_up)
            }
        }
    }
    val restorePicker = rememberFilePickerLauncher(type = FileKitType.File(), onResult = open)
    val folderPicker = rememberDirectoryPickerLauncher { dir ->
        if (dir != null) {
            launchOp {
                model.prefs.set(AutoBackupFolderPref, Base64.encode(dir.bookmarkData().bytes))
                getString(SettingsRes.string.data_folder_set)
            }
        }
    }

    mihon?.let { preview ->
        slots.mihonImport(preview, { mihon = null }) { result, reposAdded ->
            mihon = null
            if (result.notImported.isNotEmpty()) mihonResult = result
            scope.launch {
                notices.show(
                    listOfNotNull(
                        getString(SettingsRes.string.mihon_result, result.added, result.merged, result.notImported.size),
                        reposAdded.takeIf { it > 0 }?.let { getPluralString(SettingsRes.plurals.mihon_result_repos, it, it) },
                    ).joinToString(". "),
                )
            }
        }
    }
    mihonResult?.let { slots.mihonNotImported(it) { mihonResult = null } }
    locked?.let { l ->
        BackupPasswordDialog({ locked = null }) { password ->
            when (val u = l.unlock(password)) {
                is UnlockOutcome.Opened -> {
                    pendingRestore = u.preview
                    locked = null
                    null
                }

                UnlockOutcome.WrongPassword -> getString(SettingsRes.string.data_restore_password_wrong)

                is UnlockOutcome.Rejected -> u.reason
            }
        }
    }
    pendingRestore?.let { preview ->
        RestoreDialog(preview, { pendingRestore = null }) { trusted, sections, mode ->
            launchOp {
                val r = model.restore(preview, trusted, sections, mode)
                val failed = r.extensions.filter { !it.installed }
                listOfNotNull(
                    if (r.droppedGrants == 0) getString(SettingsRes.string.data_restored) else getString(SettingsRes.string.data_restored_dropped, r.droppedGrants),
                    failed.takeIf { it.isNotEmpty() }?.let { f -> getPluralString(SettingsRes.plurals.data_restore_extensions_failed, f.size, f.size, f.joinToString { it.name }) },
                ).joinToString(". ")
            }
        }
    }
    if (pickingBackup) {
        BackupSectionsDialog({ pickingBackup = false }) { picked, password ->
            backupSections = picked
            backupPassword = password
            backupSaver.launch(backupFileName(model.now()).removeSuffix(".gz"), defaultExtension = "gz")
        }
    }

    if (ops.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    if (section == SettingsSection.SUBSCRIPTIONS) {
        Section(SettingsSection.SUBSCRIPTIONS, shown) {
            val mode by remember { model.categoryMode() }.collectAsStateWithLifecycle(CategoryMode.OFF)
            val modeHint = when (mode) {
                CategoryMode.OFF -> CoreRes.string.data_category_off_hint
                CategoryMode.CHANNEL -> SettingsRes.string.data_category_channel_hint
                CategoryMode.VIDEO -> SettingsRes.string.data_category_video_hint
            }
            val failed by remember { model.failed() }.collectAsStateWithLifecycle(emptyList())
            SettingRow(
                Setting.failedTitle,
                hint = if (failed.isEmpty()) stringResource(SettingsRes.string.failed_none) else stringResource(SettingsRes.string.failed_count, failed.size),
                modifier = Modifier.testTag("failed-entry"),
                onClick = LocalShell.current.nav::openFailedSubscriptions,
            ) { if (failed.isNotEmpty()) Badge(containerColor = MaterialTheme.colorScheme.error) { Text("${failed.size}") } }
            var adding by remember { mutableStateOf(false) }
            ActionRow(Setting.dataAddFeed, stringResource(SettingsRes.string.data_add_feed_action), !ops.busy) { adding = true }
            if (adding) AddFeedDialog(model) { adding = false }
            ChoiceRow(
                Setting.dataCategoryMode,
                listOf(
                    CategoryMode.OFF to stringResource(SettingsRes.string.data_category_off),
                    CategoryMode.CHANNEL to stringResource(SettingsRes.string.data_category_channel),
                    CategoryMode.VIDEO to stringResource(SettingsRes.string.data_category_video),
                ),
                mode,
                hint = stringResource(modeHint),
            ) { scope.launch { model.setCategoryMode(it) } }
            var confirmClear by remember { mutableStateOf(false) }
            ActionRow(Setting.dataClearCategories, stringResource(SettingsRes.string.data_clear_categories_action), !ops.busy) { confirmClear = true }
            if (confirmClear) {
                ConfirmDialog(
                    title = stringResource(SettingsRes.string.data_clear_categories_title),
                    text = stringResource(SettingsRes.string.data_clear_categories_body),
                    confirmLabel = stringResource(SettingsRes.string.data_clear_categories_action),
                    destructive = true,
                    onConfirm = {
                        launchOp {
                            model.clearCategories()
                            getString(SettingsRes.string.data_categories_cleared)
                        }
                    },
                    onDismiss = { confirmClear = false },
                )
            }
        }
    }

    if (section == SettingsSection.TRANSFER) {
        Section(SettingsSection.TRANSFER, shown) {
            ActionRow(Setting.dataImport, stringResource(SettingsRes.string.data_choose_file), !ops.busy) { importer.launch() }
            ActionRow(Setting.dataExport, stringResource(SettingsRes.string.data_export_action), !ops.busy) { opmlSaver.launch("tyba-subscriptions", defaultExtension = "opml") }
        }
    }

    if (pickingAutoSections) {
        AutoBackupSectionsDialog(
            autoSections,
            { pickingAutoSections = false },
            { picked -> scope.launch { model.prefs.set(AutoBackupSectionsPref, picked) } },
        )
    }

    if (section == SettingsSection.BACKUP) {
        Section(SettingsSection.BACKUP, shown) {
            ActionRow(Setting.dataBackup, stringResource(SettingsRes.string.data_backup_action), !ops.busy) { pickingBackup = true }
            ActionRow(Setting.dataRestore, stringResource(SettingsRes.string.data_choose_file), !ops.busy) { restorePicker.launch() }
            val last = lastValue?.toLongOrNull()?.let { stringResource(SettingsRes.string.data_last_backup, localizedDateTime(Instant.fromEpochMilliseconds(it), systemTimeZone(), TextLength.MEDIUM, TextLength.MEDIUM)) }
            ActionRow(
                Setting.dataAuto,
                stringResource(if (folderValue == null) SettingsRes.string.data_choose_folder else SettingsRes.string.data_change_folder),
                !ops.busy,
                hint = listOfNotNull(folderName ?: stringResource(CoreRes.string.data_auto_hint), last.takeIf { folderValue != null }).joinToString(" · "),
                secondary = stringResource(SettingsRes.string.data_turn_off).takeIf { folderValue != null },
                onSecondary = {
                    launchOp {
                        model.prefs.set(AutoBackupFolderPref, null)
                        getString(SettingsRes.string.data_auto_off)
                    }
                },
            ) { folderPicker.launch() }
            if (folderValue != null) {
                var intervalDrag by remember(interval) { mutableFloatStateOf(interval.ordinal.toFloat()) }
                val shownInterval = AutoBackupInterval.entries[intervalDrag.roundToInt().coerceIn(AutoBackupInterval.entries.indices)]
                SliderSetting(
                    Setting.dataAutoInterval,
                    stringResource(shownInterval.label),
                    intervalDrag,
                    0f..AutoBackupInterval.entries.lastIndex.toFloat(),
                    AutoBackupInterval.entries.size - 2,
                    "autobackup-interval",
                    { intervalDrag = it },
                    { scope.launch { model.prefs.set(AutoBackupIntervalPref, shownInterval) } },
                )
                var keepDrag by remember(keep) { mutableFloatStateOf(keep.toFloat()) }
                val shownKeep = keepDrag.roundToInt().coerceIn(1, AUTO_BACKUP_KEEP_MAX)
                SliderSetting(
                    Setting.dataAutoKeep,
                    pluralStringResource(SettingsRes.plurals.data_auto_keep_value, shownKeep, shownKeep),
                    keepDrag,
                    1f..AUTO_BACKUP_KEEP_MAX.toFloat(),
                    AUTO_BACKUP_KEEP_MAX - 2,
                    "autobackup-keep",
                    { keepDrag = it },
                    { scope.launch { model.prefs.set(AutoBackupKeepPref, shownKeep) } },
                )
            }
            // why: shown before a folder is chosen, so what the automatic backups hold can be picked first
            SettingRow(
                Setting.dataAutoSections,
                autoSections.sortedBy { it.ordinal }.map { stringResource(it.label) }.joinToString(", "),
                Modifier.testTag("autobackup-sections"),
                { pickingAutoSections = true },
                !ops.busy,
            ) { OutlinedButton({ pickingAutoSections = true }, enabled = !ops.busy) { Text(stringResource(SettingsRes.string.data_auto_sections_action)) } }
        }
    }
}

private val AutoBackupInterval.label: StringResource get() = when (this) {
    AutoBackupInterval.HOURS_6 -> SettingsRes.string.data_auto_interval_6h
    AutoBackupInterval.HOURS_12 -> SettingsRes.string.data_auto_interval_12h
    AutoBackupInterval.HOURS_24 -> SettingsRes.string.data_auto_interval_24h
    AutoBackupInterval.DAYS_2 -> SettingsRes.string.data_auto_interval_2d
    AutoBackupInterval.WEEK -> SettingsRes.string.data_auto_interval_week
}

@Composable
private fun AddFeedDialog(model: SettingsModel, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf("") }
    val add = rememberActionRunner()
    AlertDialog(
        onDismissRequest = { if (!add.busy) onDismiss() },
        title = { Text(stringResource(CoreRes.string.data_add_feed)) },
        text = {
            Column {
                OutlinedTextField(
                    url,
                    { url = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(SettingsRes.string.data_add_feed_url)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (add.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.md))
                add.error?.let {
                    Text(stringResource(SettingsRes.string.data_add_feed_error, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(SettingsRes.string.data_add_feed_action),
                Icons.Default.Add,
                {
                    add.run {
                        model.addRssFeed(url.trim())
                        onDismiss()
                    }
                },
                enabled = url.isNotBlank() && !add.busy,
            )
        },
        dismissButton = { TextButton(onDismiss, enabled = !add.busy) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** The chosen auto-backup folder, reached through FileKit; every call fails when none is set. */
fun autoBackupFolder(prefs: PrefStore): AutoBackupFolder = object : AutoBackupFolder {
    private suspend fun dir(): PlatformFile = folder(prefs) ?: error("no folder")
    override suspend fun write(name: String, bytes: ByteArray) {
        (dir() / name).write(bytes)
    }
    override suspend fun list(): List<String> = dir().list().map { it.name }
    override suspend fun delete(name: String) {
        (dir() / name).delete()
    }
}

/** A slider row for [setting]: its title and [valueLabel] above, the slider below; [onFinished] gets the value when the drag ends. */
@Composable
private fun SliderSetting(
    setting: Setting,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    tag: String,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    val title = stringResource(setting.title)
    Column(Modifier.landsOn(setting).fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title)
            Text(valueLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value,
            onChange,
            Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = title },
            valueRange = range,
            steps = steps,
            onValueChangeFinished = onFinished,
        )
    }
}
