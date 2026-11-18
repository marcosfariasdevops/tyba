package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.fillMaxWidth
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
import io.gitlab.marcosfariasdev.tyba.core.library.AUTO_BACKUP_FOLDER
import io.gitlab.marcosfariasdev.tyba.core.library.AUTO_BACKUP_LAST
import io.gitlab.marcosfariasdev.tyba.core.library.ImportResult
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.core.library.autoBackupIfDue
import io.gitlab.marcosfariasdev.tyba.core.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.categoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.setCategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.backupFileName
import io.gitlab.marcosfariasdev.tyba.core.library.exportBackup
import io.gitlab.marcosfariasdev.tyba.core.library.exportOpml
import io.gitlab.marcosfariasdev.tyba.core.library.importFreeTube
import io.gitlab.marcosfariasdev.tyba.core.library.importNewPipe
import io.gitlab.marcosfariasdev.tyba.core.library.importOpml
import io.gitlab.marcosfariasdev.tyba.core.library.importTakeout
import io.gitlab.marcosfariasdev.tyba.core.library.restoreBackup
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.text.DateFormat
import java.util.Date
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.hours

private suspend fun folder(library: Library): PlatformFile? =
    library.db.settings().get(AUTO_BACKUP_FOLDER)?.let { PlatformFile.fromBookmarkData(BookmarkData(Base64.decode(it))) }

@Composable
internal fun DataSettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val notices = LocalNotices.current
    var pendingRestore by remember { mutableStateOf<PlatformFile?>(null) }
    val folderValue by remember { library.db.settings().observe(AUTO_BACKUP_FOLDER) }.collectAsState(null)
    val lastValue by remember { library.db.settings().observe(AUTO_BACKUP_LAST) }.collectAsState(null)
    var folderName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(folderValue) {
        folderName = if (folderValue == null) null else runCatching { folder(library)?.name }.getOrNull()
    }

    fun launchOp(errorKey: suspend (Throwable) -> String = { getString(Res.string.common_failed, it.message ?: it.toString()) }, block: suspend () -> String) {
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
    val restorePicker = rememberFilePickerLauncher(type = FileKitType.File()) { file -> pendingRestore = file }
    val folderPicker = rememberDirectoryPickerLauncher { dir ->
        if (dir != null) launchOp {
            library.db.settings().put(Setting(AUTO_BACKUP_FOLDER, Base64.encode(dir.bookmarkData().bytes)))
            getString(Res.string.data_folder_set)
        }
    }

    pendingRestore?.let { file ->
        ConfirmDialog(
            title = stringResource(Res.string.data_restore_title),
            text = stringResource(Res.string.data_restore_body),
            confirmLabel = stringResource(Res.string.data_restore_confirm),
            onConfirm = { launchOp { library.restoreBackup(file.readBytes()); getString(Res.string.data_restored) } },
            onDismiss = { pendingRestore = null },
        )
    }

    if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    Section(SettingsSection.SUBSCRIPTIONS, shown) {
        val mode by remember { library.categoryMode() }.collectAsState(CategoryMode.OFF)
        val modeHint = when (mode) {
            CategoryMode.OFF -> Res.string.data_category_off_hint
            CategoryMode.CHANNEL -> Res.string.data_category_channel_hint
            CategoryMode.VIDEO -> Res.string.data_category_video_hint
        }
        val failed by remember { library.db.subscriptions().observeFailed() }.collectAsState(emptyList())
        SettingRow(
            stringResource(Res.string.failed_title),
            hint = if (failed.isEmpty()) stringResource(Res.string.failed_none) else stringResource(Res.string.failed_count, failed.size),
            modifier = Modifier.testTag("failed-entry"),
            onClick = LocalShell.current.openFailedSubscriptions,
        ) { if (failed.isNotEmpty()) Badge(containerColor = MaterialTheme.colorScheme.error) { Text("${failed.size}") } }
        ChoiceRow(
            stringResource(Res.string.data_category_mode), stringResource(modeHint),
            listOf(
                CategoryMode.OFF to stringResource(Res.string.data_category_off),
                CategoryMode.CHANNEL to stringResource(Res.string.data_category_channel),
                CategoryMode.VIDEO to stringResource(Res.string.data_category_video),
            ),
            mode,
        ) { scope.launch { library.setCategoryMode(it) } }
        ActionRow(stringResource(Res.string.data_import), stringResource(Res.string.data_import_hint), stringResource(Res.string.data_choose_file), !busy) { importer.launch() }
        ActionRow(stringResource(Res.string.data_export), stringResource(Res.string.data_export_hint), stringResource(Res.string.data_export_action), !busy) { opmlSaver.launch("tyba-subscriptions", "opml") }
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
            onSecondary = { launchOp { library.db.settings().delete(AUTO_BACKUP_FOLDER); getString(Res.string.data_auto_off) } },
        ) { folderPicker.launch() }
    }
}

@Composable
fun AutoBackupEffect(library: Library) {
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { library.autoBackupIfDue { name, bytes -> folder(library)?.let { (it / name).write(bytes) } ?: error("no folder") } }
            delay(1.hours)
        }
    }
}
