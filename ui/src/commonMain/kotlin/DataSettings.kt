package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.fromBookmarkData
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.readString
import io.github.vinceglb.filekit.write
import io.github.vinceglb.filekit.writeString
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberDirectoryPickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.gitlab.marcosfariasdev.tyba.core.library.AUTO_BACKUP_FOLDER
import io.gitlab.marcosfariasdev.tyba.core.library.AUTO_BACKUP_LAST
import io.gitlab.marcosfariasdev.tyba.core.library.ImportResult
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.autoBackupIfDue
import io.gitlab.marcosfariasdev.tyba.core.library.backupFileName
import io.gitlab.marcosfariasdev.tyba.core.library.exportBackup
import io.gitlab.marcosfariasdev.tyba.core.library.exportOpml
import io.gitlab.marcosfariasdev.tyba.core.library.importFreeTube
import io.gitlab.marcosfariasdev.tyba.core.library.importNewPipe
import io.gitlab.marcosfariasdev.tyba.core.library.importOpml
import io.gitlab.marcosfariasdev.tyba.core.library.importTakeout
import io.gitlab.marcosfariasdev.tyba.core.library.restoreBackup
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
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
fun DataSettings(library: Library) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<PlatformFile?>(null) }
    val folderValue by library.db.settings().observe(AUTO_BACKUP_FOLDER).collectAsState(null)
    val lastValue by library.db.settings().observe(AUTO_BACKUP_LAST).collectAsState(null)
    var folderName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(folderValue) {
        folderName = if (folderValue == null) null else runCatching { folder(library)?.name }.getOrNull()
    }

    fun launchOp(errorKey: suspend (Throwable) -> String = { getString(Res.string.data_error, it.message ?: it.toString()) }, block: suspend () -> String) {
        scope.launch {
            busy = true
            message = try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { errorKey(e) }
            busy = false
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
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(Res.string.data_restore_title)) },
            text = { Text(stringResource(Res.string.data_restore_body)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                   launchOp { library.restoreBackup(file.readBytes()); getString(Res.string.data_restored) }
                }) { Text(stringResource(Res.string.data_restore_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(stringResource(Res.string.data_cancel)) } },
        )
    }

    Column(Modifier.fillMaxWidth()) {
        Row { Text(stringResource(Res.string.data_title), style = MaterialTheme.typography.titleMedium); if (busy) CircularProgressIndicator() }
        ListItem(
            headlineContent = { Text(stringResource(Res.string.data_import)) },
            supportingContent = { Text(stringResource(Res.string.data_import_hint)) },
            trailingContent = { TextButton(onClick = { importer.launch() }, enabled = !busy) { Text(stringResource(Res.string.data_import)) } },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.data_export_opml)) },
            trailingContent = { TextButton(onClick = { opmlSaver.launch("tyba-subscriptions", "opml") }, enabled = !busy) { Text(stringResource(Res.string.data_export_opml)) } },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.data_backup_now)) },
            trailingContent = {
                TextButton(onClick = { backupSaver.launch(backupFileName(library.clock()).removeSuffix(".gz"), "gz") }, enabled = !busy) { Text(stringResource(Res.string.data_backup_now)) }
            },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.data_restore)) },
            trailingContent = { TextButton(onClick = { restorePicker.launch() }, enabled = !busy) { Text(stringResource(Res.string.data_restore)) } },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.data_auto_folder)) },
            supportingContent = {
                Column {
                    Text(folderName ?: stringResource(Res.string.data_off))
                    lastValue?.toLongOrNull()?.let { Text(stringResource(Res.string.data_last_backup, DateFormat.getDateTimeInstance().format(Date(it)))) }
                }
            },
            trailingContent = {
                Row {
                    TextButton(onClick = { folderPicker.launch() }, enabled = !busy) { Text(stringResource(Res.string.data_choose_folder)) }
                    if (folderValue != null) TextButton(
                        onClick = {launchOp { library.db.settings().delete(AUTO_BACKUP_FOLDER); getString(Res.string.data_off) } },
                        enabled = !busy,
                    ) { Text(stringResource(Res.string.data_turn_off)) }
                }
            },
        )
        message?.let { Text(it) }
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
