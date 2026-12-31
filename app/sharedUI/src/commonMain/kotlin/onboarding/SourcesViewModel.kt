package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.Available
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.offersFrom
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.previewRepos
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The three groups the sources are listed in, in their order. */
internal enum class SourceGroup { OPEN, SERVERS, FEEDS }

/** The group of an extension, from what its manifest asks for alone: nothing, an address of the person's own and a sign-in, or an address. */
internal fun Manifest.sourceGroup(): SourceGroup = when {
    !userDomains -> SourceGroup.OPEN
    settings.any { it.type == SETTING_SECRET } -> SourceGroup.SERVERS
    else -> SourceGroup.FEEDS
}

/** The media an extension has: the types it or its sources name, and live streams when it can play them. */
internal fun Manifest.offeredTypes(): List<ContentType> = (types + sources.flatMap { it.types.orEmpty() } + listOfNotNull(ContentType.LIVE.takeIf { Capability.LIVE in capabilities })).distinct()

/** The setting that holds the address of the extension's server. */
internal val Manifest.serverSetting: SettingSpec? get() = settings.firstOrNull { it.type == SETTING_SERVER }

/** Where the install of one extension stands; none once it ended well. */
internal sealed interface Install {
    data object Running : Install

    data class Failed(val text: String) : Install
}

/** What the install of [entry] from [repoUrl] waits for the person to approve. */
internal data class Approval(val repoUrl: String, val entry: IndexEntry, val asked: InstallResult.NeedsApproval)

/** What the person entered for an installed extension: its server's [address], and whether [secret] holds one. */
internal data class Entered(val address: String? = null, val secret: Boolean = false)

/** What the official repo answered: its [offers], null until it does, how many are [unread], or why it failed. [here] is false after the person removed the repo. */
internal data class Official(val here: Boolean = true, val offers: List<ExtensionOffer>? = null, val unread: Int = 0, val error: String? = null)

/** What the other repos offer, by repo in the order they answered, and the [error] of the last that failed. */
internal data class Others(val offers: List<Available> = emptyList(), val loading: Boolean = false, val error: String? = null)

/** What the sources step draws (docs/ui.md). */
@Immutable
internal data class SourcesUiState(
    val official: Official = Official(),
    val others: Others = Others(),
    val installed: Map<String, InstalledExtension> = emptyMap(),
    val installs: Map<String, Install> = emptyMap(),
    val entered: Map<String, Entered> = emptyMap(),
)

/** The introduction's sources step (docs/ui.md): what the repos offer, the installs, several at once, and the addresses entered. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SourcesViewModel(private val extensions: ExtensionRepository, private val prefs: PrefStore) : ViewModel() {
    private val installs = MutableStateFlow<Map<String, Install>>(emptyMap())
    private val approvals = MutableStateFlow<List<Approval>>(emptyList())
    private val tries = MutableStateFlow(0)

    // why: kept for the step's return, as the page leaves the composition with each turn; what failed is asked again
    private val answer = MutableStateFlow<Official?>(null)
    private val answerOfOthers = MutableStateFlow<Pair<List<String>, Others>?>(null)

    private val official: Flow<Official> = combine(extensions.repos().map { all -> all.any { it.url == OFFICIAL_REPO_URL } }.distinctUntilChanged(), tries, ::Pair)
        .transformLatest { (here, _) ->
            if (!here) {
                answer.value = null
                return@transformLatest emit(Official(here = false))
            }
            val kept = answer.value
            if (kept == null || kept.error != null || kept.unread > 0) {
                emit(Official())
                answer.value = askOfficial()
            }
            emitAll(answer.filterNotNull())
        }

    private suspend fun askOfficial(): Official = runCatchingExceptions { extensions.officialOffers() }.fold({ Official(offers = it.offers, unread = it.unread) }, { Official(error = it.errorText()) })

    private val others: Flow<Others> = combine(extensions.repos().map { all -> all.filter { !it.isLocal && it.url != OFFICIAL_REPO_URL }.map { it.url } }.distinctUntilChanged(), tries, ::Pair)
        .transformLatest { (urls, _) ->
            if (urls.isEmpty()) return@transformLatest emit(Others())
            val kept = answerOfOthers.value
            if (kept == null || kept.first != urls || kept.second.error != null) {
                emit(Others(loading = true))
                var read = Others()
                previewRepos(urls, extensions::previewRepo) { previews, error -> read = Others(offersFrom(previews).first, error = error) }
                answerOfOthers.value = urls to read
            }
            emitAll(answerOfOthers.mapNotNull { a -> a?.takeIf { it.first == urls }?.second })
        }

    /** Reads what [repoUrl] offers again, in place of the offers that show; they stay when it does not answer. */
    private suspend fun readAgain(repoUrl: String) {
        if (repoUrl == OFFICIAL_REPO_URL) {
            // why: a manifest that does not arrive this time must not take away the row that says the install failed
            val fresh = askOfficial().takeIf { it.error == null } ?: return
            answer.update { old -> if (old != null && fresh.unread > old.unread) old else fresh }
            return
        }
        val fresh = runCatchingExceptions { extensions.previewRepo(repoUrl) }.getOrNull()?.let { offersFrom(listOf(it)).first } ?: return
        answerOfOthers.update { a ->
            a?.let { (urls, read) -> urls to read.copy(offers = read.offers.groupBy { it.repoUrl }.flatMap { (url, own) -> if (url == repoUrl) fresh else own }) }
        }
    }

    private val installed = extensions.installed().map { all -> all.associateBy { it.id } }

    private val entered: Flow<Map<String, Entered>> = installed.flatMapLatest { all ->
        val each = all.values.mapNotNull { ext -> ext.manifestOrNull()?.takeIf { it.userDomains }?.let { enteredIn(ext.id, it) } }
        if (each.isEmpty()) flowOf(emptyMap()) else combine(each) { it.toMap() }
    }

    private fun enteredIn(id: String, m: Manifest): Flow<Pair<String, Entered>> {
        val address = m.serverSetting?.let { prefs.prefState(extensionSettingPref(id, it.key)) } ?: flowOf(null)
        val secrets = m.settings.filter { it.type == SETTING_SECRET }.map { prefs.prefState(extensionSecretPref(id, it.key)) }
        val secret = if (secrets.isEmpty()) flowOf(false) else combine(secrets) { all -> all.any { it != null } }
        return combine(address, secret) { a, s -> id to Entered(a, s) }
    }

    val uiState: StateFlow<SourcesUiState> = combine(official, others, installed, entered, installs) { o, r, i, e, w ->
        SourcesUiState(o, r, i, w, e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SourcesUiState())

    /** The one question to ask now, apart from [uiState] so that whoever draws it, on any page, asks no repo for its offers. */
    val approval: StateFlow<Approval?> = approvals.map { it.firstOrNull() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    /** Asks the repos that failed again. */
    fun retry() = tries.update { it + 1 }

    /** Installs [offer] of the official repo, whose row names the domains of its manifest: pressing Install there approves them (ADR 0004), but not the hidden browser, which is asked for. */
    fun installOfficial(offer: ExtensionOffer) = start(OFFICIAL_REPO_URL, offer.entry) { extensions.installOfficial(offer.entry, offer.manifest.domains.toSet()) }

    /** Installs [entry] from [repoUrl]; every domain and the hidden browser are asked for first, but for what is [approved]. */
    fun install(repoUrl: String, entry: IndexEntry, approved: InstallResult.NeedsApproval? = null) = start(repoUrl, entry) { extensions.install(repoUrl, entry, approved?.domains.orEmpty(), approved?.hiddenBrowser == true) }

    private fun start(repoUrl: String, entry: IndexEntry, block: suspend () -> InstallResult) {
        if (installs.value[entry.id] == Install.Running) return
        installs.update { it + (entry.id to Install.Running) }
        viewModelScope.launch {
            runCatchingExceptions { block() }
                .onSuccess { result ->
                    when (result) {
                        // why: the row turns from installing to installed, with no button to install in between
                        InstallResult.Installed -> extensions.installed().first { all -> all.any { it.id == entry.id } }

                        is InstallResult.NeedsApproval -> approvals.update { it + Approval(repoUrl, entry, result) }
                    }
                    installs.update { it - entry.id }
                }
                .onFailure { e ->
                    // why: a release of the repo changes the signatures, so the offer that failed may fail for good; Try again then takes the one read here
                    withTimeoutOrNull(READ_AGAIN_MILLIS) { readAgain(repoUrl) }
                    installs.update { it + (entry.id to Install.Failed(e.errorText())) }
                }
        }
    }

    /** Closes the question of [approval]. */
    fun answered(approval: Approval) = approvals.update { it - approval }

    /** Stores [address] as the server of the extension [id], in its setting [key]. */
    fun setAddress(id: String, key: String, address: String?) {
        viewModelScope.launch { prefs.set(extensionSettingPref(id, key), address) }
    }

    suspend fun previewRepo(input: String): RepoPreview = extensions.previewRepo(input)

    suspend fun hasRepo(url: String): Boolean = extensions.repos().first().any { it.url == url }

    suspend fun trustRepo(preview: RepoPreview) = extensions.trustRepo(preview)

    suspend fun addOfficialRepo() = extensions.addOfficialRepo()

    private companion object {
        // why: a turn of the page or a rotation keeps it running, and nothing asks the repos once the introduction is over
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a repo that hangs must not hold back the news that the install failed
        const val READ_AGAIN_MILLIS = 10_000L
    }
}
