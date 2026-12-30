package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restore_extensions_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restore_password_wrong
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restored
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restored_dropped
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_unknown_type
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_nothing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_result
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.import_to_link
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_result
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_result_repos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignApp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.OpenedImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestorePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.UnlockOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** What an import brought in: [SUBSCRIPTIONS] an OPML file, [APP] the file of an app of [ForeignApp], [LISTS] the lists of a tracking service, of its account or a file. */
enum class ImportKind { SUBSCRIPTIONS, APP, LISTS, BACKUP, MIHON }

/** Asks the person for a file and hands its name and bytes to `onPicked`; returns what starts the asking. */
typealias FilePick = @Composable (onPicked: (name: String, read: suspend () -> ByteArray) -> Unit) -> () -> Unit

private val SystemFilePick: FilePick = { onPicked ->
    val picker = rememberFilePickerLauncher(type = FileKitType.File()) { file -> if (file != null) onPicked(file.name) { file.readBytes() } }
    ({ picker.launch() })
}

/** How every page asks for the file of an import. The journeys of verify-tyba, which cannot reach the system's picker, put their own here. */
val LocalFilePick = staticCompositionLocalOf<FilePick> { SystemFilePick }

/** What an import tells once it ends: [words], and what it [brought] in, null when it brought nothing. [read]: a report on screen says it already. */
class ImportReport(val words: String, val brought: ImportKind? = null, val read: Boolean = false)

/** That the lists of a tracking service are to be imported; [service] is null while the person has not picked one. */
internal class ListsAsked(val service: TrackerService?)

/**
 * The import of a picked file, whatever it turns out to be (docs/backup.md): another app's file, a Tyba backup or a Mihon one. Every screen
 * that opens a file holds one and draws [ForeignImportScreen] and [FileImportDialogs] for the questions it asks, and [TrackerImportScreen] where it offers the lists of a tracking service.
 */
@Stable
class FileImports internal constructor(private val model: SettingsModel, private val ops: ActionRunner, private val tell: suspend (ImportReport) -> Unit) {
    /** An opened file of another app, or the lists read from an account, until [ForeignImportScreen] takes it. */
    internal var foreign by mutableStateOf<ForeignPreview?>(null)

    /** The lists of a tracking service that were asked for, until [TrackerImportScreen] takes it. */
    internal var lists by mutableStateOf<ListsAsked?>(null)
    internal var mihon by mutableStateOf<MihonPreview?>(null)
    internal var mihonResult by mutableStateOf<MihonImportResult?>(null)
    internal var locked by mutableStateOf<ImportOutcome.Locked?>(null)
    internal var pendingRestore by mutableStateOf<RestorePreview?>(null)

    /** Something started here is still running. */
    val busy: Boolean get() = ops.busy

    /** Opens the file [name], whose bytes [read] gives. */
    fun open(name: String, read: suspend () -> ByteArray) = run { show(name, read()) }

    /** Asks for the lists of a tracking service: those of the account of [service], or for null the choice of a service. */
    fun askLists(service: TrackerService? = null) {
        lists = ListsAsked(service)
    }

    // why: a restore cut off half way installs only some of its extensions and an export leaves an empty file, so the whole action, its report included, outlives the page; [ops] only waits for it, for the busy bar
    internal fun run(block: suspend () -> ImportReport?) {
        ops.run {
            model.outliving {
                // why: user-triggered; an Error is told too, since nobody is left to receive it once the page is gone; a cancellation is not caught
                runCatchingContained { block()?.let { tell(it) } }
                    .onFailure { tell(ImportReport(getString(CoreRes.string.common_failed, it.errorText()))) }
            }
        }
    }

    private suspend fun show(name: String, bytes: ByteArray): ImportReport? = when (val o = model.openImport(name, bytes)) {
        is OpenedImport.Ready -> if (o.preview.counts.isEmpty()) {
            ImportReport(getString(SettingsRes.string.import_nothing))
        } else {
            foreign = o.preview
            null
        }

        is OpenedImport.Mihon -> {
            mihon = o.preview
            null
        }

        OpenedImport.OwnBackup -> showBackup(model.openFile(name, bytes))

        is OpenedImport.Rejected -> ImportReport(getString(CoreRes.string.common_failed, o.reason))

        OpenedImport.Unknown -> ImportReport(getString(SettingsRes.string.data_unknown_type))
    }

    private suspend fun showBackup(o: ImportOutcome): ImportReport? = when (o) {
        is ImportOutcome.Rejected -> ImportReport(getString(CoreRes.string.common_failed, o.reason))

        is ImportOutcome.Restore -> {
            pendingRestore = o.preview
            null
        }

        is ImportOutcome.Locked -> {
            locked = o
            null
        }

        // why: openImport already told the files of other apps apart
        is ImportOutcome.Imported, is ImportOutcome.Mihon, ImportOutcome.Unknown -> ImportReport(getString(SettingsRes.string.data_unknown_type))
    }

    internal fun foreignDone(app: ForeignApp, report: ForeignReport) {
        val counts = report.counts.values
        val imported = counts.sumOf { it.imported }
        val merged = counts.sumOf { it.merged }
        val brought = when (app) {
            ForeignApp.OPML -> ImportKind.SUBSCRIPTIONS
            ForeignApp.MYANIMELIST, ForeignApp.ANILIST -> ImportKind.LISTS
            else -> ImportKind.APP
        }
        model.launchInBackground {
            val words = listOfNotNull(
                getString(SettingsRes.string.import_result, imported, merged, counts.sumOf { it.skipped }),
                report.toLink.takeIf { it > 0 }?.let { getPluralString(SettingsRes.plurals.import_to_link, it, it) },
            ).joinToString(", ")
            tell(ImportReport(words, brought.takeIf { imported + merged + report.toLink > 0 }, read = true))
        }
    }

    internal fun mihonDone(result: MihonImportResult, reposAdded: Int) {
        val brought = if (mihon?.app == ForeignApp.KOTATSU) ImportKind.APP else ImportKind.MIHON
        mihon = null
        if (result.notImported.isNotEmpty()) mihonResult = result
        model.launchInBackground {
            val words = listOfNotNull(
                getString(SettingsRes.string.mihon_result, result.added, result.merged, result.notImported.size),
                reposAdded.takeIf { it > 0 }?.let { getPluralString(SettingsRes.plurals.mihon_result_repos, it, it) },
            ).joinToString(". ")
            tell(ImportReport(words, brought))
        }
    }

    internal suspend fun unlock(locked: ImportOutcome.Locked, password: String): String? = when (val u = locked.unlock(password)) {
        is UnlockOutcome.Opened -> {
            pendingRestore = u.preview
            this.locked = null
            null
        }

        UnlockOutcome.WrongPassword -> getString(SettingsRes.string.data_restore_password_wrong)

        is UnlockOutcome.Rejected -> u.reason
    }
}

/** The [FileImports] over [model]; [tell] gets what each one reports, on the background scope. */
@Composable
fun rememberFileImports(model: SettingsModel, tell: suspend (ImportReport) -> Unit): FileImports {
    val ops = rememberActionRunner()
    val told by rememberUpdatedState(tell)
    return remember(model, ops) { FileImports(model, ops) { told(it) } }
}

/** The dialogs an open file asks with: the Mihon mapping ([mihonImport]) and the works it found no source for ([mihonNotImported]), a password, and what to restore. */
@Composable
fun FileImportDialogs(
    imports: FileImports,
    model: SettingsModel,
    mihonImport: @Composable (preview: MihonPreview, onDismiss: () -> Unit, onDone: (result: MihonImportResult, reposAdded: Int) -> Unit) -> Unit,
    mihonNotImported: @Composable (result: MihonImportResult, onDismiss: () -> Unit) -> Unit,
) {
    imports.mihon?.let { mihonImport(it, { imports.mihon = null }, imports::mihonDone) }
    imports.mihonResult?.let { mihonNotImported(it) { imports.mihonResult = null } }
    imports.locked?.let { l -> BackupPasswordDialog({ imports.locked = null }) { imports.unlock(l, it) } }
    imports.pendingRestore?.let { preview ->
        RestoreDialog(preview, { imports.pendingRestore = null }) { trusted, sections, mode ->
            imports.run {
                val r = model.restore(preview, trusted, sections, mode)
                val failed = r.extensions.filter { !it.installed }
                val words = listOfNotNull(
                    if (r.droppedGrants == 0) getString(SettingsRes.string.data_restored) else getString(SettingsRes.string.data_restored_dropped, r.droppedGrants),
                    failed.takeIf { it.isNotEmpty() }?.let { f -> getPluralString(SettingsRes.plurals.data_restore_extensions_failed, f.size, f.size, f.joinToString { it.name }) },
                ).joinToString(". ")
                ImportReport(words, ImportKind.BACKUP)
            }
        }
    }
}
