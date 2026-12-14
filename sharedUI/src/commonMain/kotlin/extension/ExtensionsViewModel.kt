package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** The pages of the Extensions category below its entry page; each opens in place with a back arrow, like an extension's own page. */
internal enum class ExtPage { INSTALLED, SOURCE_ORDER, REPOS, ADD }

/**
 * What Settings › Extensions draws (docs/ui.md). [installed] is null until the first query answers, so the first frame is not "none installed";
 * [page] is the page open below the entry page and [openId] the extension whose own page is open.
 */
internal data class ExtensionsUiState(
    val repos: List<Repo> = emptyList(),
    val installed: List<InstalledExtension>? = null,
    val grants: List<Grant> = emptyList(),
    val page: ExtPage? = null,
    val openId: String? = null,
)

/**
 * Settings › Extensions' state over [extensions] (docs/ui.md): the repos, the installed extensions and their domain grants, and which page is open.
 * The open page and extension live in [handle], so they survive process death.
 */
internal class ExtensionsViewModel(private val extensions: ExtensionRepository, private val handle: SavedStateHandle) : ViewModel() {
    private val page = handle.getMutableStateFlow(PAGE, "")
    private val open = handle.getMutableStateFlow(OPEN, "")

    val uiState: StateFlow<ExtensionsUiState> = combine(extensions.repos(), extensions.installed(), extensions.grants(), page, open) { repos, installed, grants, p, id ->
        ExtensionsUiState(repos, installed, grants, ExtPage.entries.firstOrNull { it.name == p }, id.ifEmpty { null })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), ExtensionsUiState())

    /** Opens [to] below the entry page, or the entry page itself for null. */
    fun openPage(to: ExtPage?) {
        page.value = to?.name.orEmpty()
    }

    /** Opens the page of the extension [id], or closes it for null. */
    fun openExtension(id: String?) {
        open.value = id.orEmpty()
    }

    suspend fun previewRepo(input: String): RepoPreview = extensions.previewRepo(input)

    suspend fun trustRepo(preview: RepoPreview) = extensions.trustRepo(preview)

    suspend fun removeRepo(url: String) = extensions.removeRepo(url)

    suspend fun addOfficialRepo() = extensions.addOfficialRepo()

    suspend fun install(repoUrl: String, entry: IndexEntry, approved: Set<String>): InstallResult = extensions.install(repoUrl, entry, approved)

    suspend fun installUnsigned(ext: UnsignedExtension, approved: Set<String>): InstallResult = extensions.installUnsigned(ext, approved)

    suspend fun uninstall(id: String) = extensions.uninstall(id)

    suspend fun addGrant(extensionId: String, input: String) = extensions.addGrant(extensionId, input)

    suspend fun removeGrant(extensionId: String, domain: String) = extensions.removeGrant(extensionId, domain)

    private companion object {
        const val PAGE = "page"
        const val OPEN = "open"

        // why: the lists keep running through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
