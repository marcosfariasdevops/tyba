package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_key_changed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.mihon_repo_not_tyba
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/**
 * What the Mihon import dialog draws (docs/backup.md). [draft] is null until the backup's sources are matched; it is the mapping the user edits, so it holds its own
 * Compose state. [fetching]: the source lists are being fetched; [importing]: the import runs; [error]: the text of the last import failure.
 */
internal data class MihonImportUiState(
    val draft: MihonImportDraft? = null,
    val fetching: Boolean = false,
    val importing: Boolean = false,
    val error: String? = null,
)

/**
 * The Mihon import dialog's state (docs/backup.md): the draft mapping over the backup [preview] handed to [start], fetching the source lists, checking the
 * backup's extension repositories and the import itself. A dialog has no route, so nothing goes to a SavedStateHandle.
 */
internal class MihonImportViewModel(
    private val backup: BackupRepository,
    private val extensions: ExtensionRepository,
    private val tracking: TrackingRepository,
) : ViewModel() {
    private val state = MutableStateFlow(MihonImportUiState())

    /** What the dialog draws. */
    val uiState: StateFlow<MihonImportUiState> = state.asStateFlow()

    private var started: MihonPreview? = null

    /** Loads the draft for [preview]; the same preview again does nothing, a new one starts over. */
    fun start(preview: MihonPreview) {
        if (started == preview) return
        started = preview
        state.value = MihonImportUiState()
        viewModelScope.launch {
            val choices = extensions.importExtensions()
            val tags = trackTags(tracking.works().first())
            val matched = backup.matchMihonSources(preview, null)
            val draft = MihonImportDraft(preview, choices, tags).also { it.matched(matched, null) }
            // why: a newer start() replaced this preview while it loaded
            if (started == preview) state.update { it.copy(draft = draft) }
        }
    }

    /** Fetches the sources of the backup's repositories and matches again; the sources the user chose stay as chosen. */
    fun fetchHosts() {
        val draft = state.value.draft ?: return
        if (state.value.fetching) return
        state.update { it.copy(fetching = true) }
        viewModelScope.launch {
            try {
                val hosts = extensions.fetchMihonSourceHosts(draft.preview.repos)
                draft.matched(backup.matchMihonSources(draft.preview, hosts), hosts)
            } finally {
                state.update { it.copy(fetching = false) }
            }
        }
    }

    /** Ticks or unticks [repo]: a tick checks its index, and the repository is added on import only when it is Tyba's. */
    fun toggleRepo(repo: MihonRepo, on: Boolean) {
        val draft = state.value.draft ?: return
        if (!on) {
            draft.repos.remove(repo.url)
            return
        }
        draft.repos[repo.url] = RepoCheck.Checking
        viewModelScope.launch {
            val next = try {
                val p = extensions.previewRepo(repo.url)
                if (p.key == KeyCheck.Mismatch) RepoCheck.Refused(getString(Res.string.mihon_repo_key_changed)) else RepoCheck.Ready(p)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") ignored: Exception) {
                // why: a repo that is not Tyba's has no index of ours, or one that does not parse; the reason is the same to the user
                RepoCheck.Refused(getString(Res.string.mihon_repo_not_tyba))
            }
            if (draft.repos[repo.url] == RepoCheck.Checking) draft.repos[repo.url] = next
        }
    }

    /** Imports with the draft's mapping and adds the ticked repositories; [onDone] gets the result and how many repositories were added. A failure becomes [MihonImportUiState.error]. */
    fun import(onDone: (MihonImportResult, reposAdded: Int) -> Unit) {
        val draft = state.value.draft ?: return
        val preview = draft.preview
        if (state.value.importing) return
        state.update { it.copy(importing = true, error = null) }
        viewModelScope.launch {
            try {
                val result = backup.importMihon(preview, draft.mapping())
                var added = 0
                for (check in draft.repos.values) {
                    val p = (check as? RepoCheck.Ready)?.preview ?: continue
                    if (p.key is KeyCheck.FirstUse) {
                        extensions.trustRepo(p)
                        added++
                    }
                }
                onDone(result, added)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is shown in the dialog, never fatal; CancellationException is rethrown above
                val text = getString(Res.string.common_failed, e.errorText())
                state.update { it.copy(error = text) }
            } finally {
                state.update { it.copy(importing = false) }
            }
        }
    }
}
