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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

/** The [domains] the install of [entry] from [repoUrl] waits for the person to approve. */
internal data class Approval(val repoUrl: String, val entry: IndexEntry, val domains: Set<String>)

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
    val approval: Approval? = null,
)

/** The introduction's sources step (docs/ui.md): what the repos offer, the installs, several at once, and the addresses entered. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SourcesViewModel(private val extensions: ExtensionRepository, private val prefs: PrefStore) : ViewModel() {
    private val installs = MutableStateFlow<Map<String, Install>>(emptyMap())
    private val approvals = MutableStateFlow<List<Approval>>(emptyList())
    private val tries = MutableStateFlow(0)

    // why: kept for the step's return, as the page leaves the composition with each turn; a failure is asked again
    private var answered: Official? = null
    private var answeredOthers: Pair<List<String>, Others>? = null

    private val official: Flow<Official> = combine(extensions.repos().map { all -> all.any { it.url == OFFICIAL_REPO_URL } }.distinctUntilChanged(), tries, ::Pair)
        .transformLatest { (here, _) ->
            if (!here) answered = null
            val kept = answered
            when {
                !here -> emit(Official(here = false))

                kept != null -> emit(kept)

                else -> {
                    emit(Official())
                    val answer = runCatchingExceptions { extensions.officialOffers() }.fold({ Official(offers = it.offers, unread = it.unread) }, { Official(error = it.errorText()) })
                    if (answer.error == null && answer.unread == 0) answered = answer
                    emit(answer)
                }
            }
        }

    private val others: Flow<Others> = combine(extensions.repos().map { all -> all.filter { !it.isLocal && it.url != OFFICIAL_REPO_URL }.map { it.url } }.distinctUntilChanged(), tries, ::Pair)
        .transformLatest { (urls, _) ->
            val kept = answeredOthers?.takeIf { it.first == urls }?.second
            if (kept != null || urls.isEmpty()) return@transformLatest emit(kept ?: Others())
            emit(Others(loading = true))
            var answer = Others()
            previewRepos(urls, extensions::previewRepo) { previews, error -> answer = Others(offersFrom(previews).first, error = error) }
            if (answer.error == null) answeredOthers = urls to answer
            emit(answer)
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

    private class Work(val installs: Map<String, Install>, val approval: Approval?)

    val uiState: StateFlow<SourcesUiState> = combine(official, others, installed, entered, combine(installs, approvals) { i, a -> Work(i, a.firstOrNull()) }) { o, r, i, e, w ->
        SourcesUiState(o, r, i, w.installs, e, w.approval)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SourcesUiState())

    /** Asks the repos that failed again. */
    fun retry() = tries.update { it + 1 }

    /** Installs [offer] of the official repo, whose row names the domains of its manifest: pressing Install there approves them (ADR 0004). */
    fun installOfficial(offer: ExtensionOffer) = start(OFFICIAL_REPO_URL, offer.entry) { extensions.installOfficial(offer.entry, offer.manifest.domains.toSet()) }

    /** Installs [entry] from [repoUrl]; every domain but the [approved] ones is asked for first. */
    fun install(repoUrl: String, entry: IndexEntry, approved: Set<String> = emptySet()) = start(repoUrl, entry) { extensions.install(repoUrl, entry, approved) }

    private fun start(repoUrl: String, entry: IndexEntry, block: suspend () -> InstallResult) {
        if (installs.value[entry.id] == Install.Running) return
        installs.update { it + (entry.id to Install.Running) }
        viewModelScope.launch {
            runCatchingExceptions { block() }
                .onSuccess { result ->
                    when (result) {
                        // why: the row turns from installing to installed, with no button to install in between
                        InstallResult.Installed -> extensions.installed().first { all -> all.any { it.id == entry.id } }

                        is InstallResult.NeedsApproval -> approvals.update { it + Approval(repoUrl, entry, result.domains) }
                    }
                    installs.update { it - entry.id }
                }
                .onFailure { e -> installs.update { it + (entry.id to Install.Failed(e.errorText())) } }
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
    }
}
