package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignApp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NeededSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SkipReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the import of another app's file draws (docs/backup.md). [preview] is the open file, null when there is none, and [picked] its ticked kinds.
 * [report] is what the last import did, null until one ends, and [error] why the last one failed. [open]: the dialog shows; without it an import goes
 * on, or what still waits is offered on the page.
 */
data class ForeignImportUiState(
    val preview: ForeignPreview? = null,
    val picked: Set<ForeignKind> = emptySet(),
    val importing: Boolean = false,
    val report: ForeignReport? = null,
    val error: String? = null,
    val open: Boolean = false,
) {
    /** The sites without an extension: of the ticked kinds, or once imported of what stayed out. */
    val needs: List<NeededSource> = report?.needs ?: preview?.needs(picked).orEmpty()

    /** How many entries wait for an extension that opens their site. */
    val waiting: Int = report?.skipped.orEmpty().count { it.reason == SkipReason.NO_SOURCE }

    /** How many entries an extension failed on. */
    val failed: Int = report?.skipped.orEmpty().count { it.reason == SkipReason.FAILED }

    /** Whether another try may bring in more. */
    val canRetry: Boolean get() = waiting + failed > 0
}

/**
 * The import of another app's file (docs/backup.md): the picks over the file handed to [start], the import and its report. It lives as long as the
 * page that opened the file, so an import goes on while another section shows, and what waits for a source can be tried again after installing one.
 */
class ForeignImportViewModel(private val imports: ForeignImports) : ViewModel() {
    private val state = MutableStateFlow(ForeignImportUiState())

    /** What the page and its dialog draw. */
    val uiState: StateFlow<ForeignImportUiState> = state.asStateFlow()

    private var running: Job? = null

    /** Shows [preview] with every kind ticked, in place of the file before it. */
    fun start(preview: ForeignPreview) {
        // why: playlists, history and progress are written all or none, but a cut-off import may keep them without its subscriptions; picking its file again brings in the rest
        running?.cancel()
        state.value = ForeignImportUiState(preview, preview.counts.keys, open = true)
    }

    /** Ticks or unticks [kind], until the file is imported. */
    fun toggle(kind: ForeignKind, on: Boolean) = state.update {
        if (it.importing || it.report != null) it else it.copy(picked = if (on) it.picked + kind else it.picked - kind)
    }

    /** Imports the ticked kinds, or tries them again; [onEnd] gets the file's app and the report. */
    fun import(onEnd: (ForeignApp, ForeignReport) -> Unit) {
        val (preview, picked, importing) = state.value
        if (preview == null || picked.isEmpty() || importing) return
        state.update { it.copy(importing = true, error = null) }
        running = viewModelScope.launch {
            runCatchingExceptions { imports.apply(preview, picked) }
                .onSuccess { report ->
                    onEnd(preview.app, report)
                    state.update { it.copy(importing = false, report = report, open = true) }
                }
                // why: the failure is shown in the dialog, never fatal
                .onFailure { e -> state.update { it.copy(importing = false, error = e.errorText(), open = true) } }
        }
    }

    /** Stops the import and goes back to the picks, or to the report of the import before. */
    fun cancel() {
        running?.cancel()
        state.update { it.copy(importing = false) }
    }

    /** Closes the dialog. An import goes on and opens its report; a report with something that waits stays at hand; anything else is over. */
    fun close() = state.update { if (it.importing || it.canRetry) it.copy(open = false) else ForeignImportUiState() }

    /** Opens the report again. */
    fun show() = state.update { it.copy(open = true) }

    /** Gives up what still waits. */
    fun forget() {
        state.value = ForeignImportUiState()
    }
}
