package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.secretRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.sourceAiPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeysUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The pages of the Extensions category below its entry page; each opens in place with a back arrow, like an extension's own page. */
internal enum class ExtPage { HEALTH, INSTALLED, SOURCE_ORDER, REPOS, ADD }

/** A paired device an extension's calls can go through (the relay route). */
internal data class RelayDevice(val id: String, val name: String)

/**
 * What an open extension's page shows besides its manifest (docs/ui.md): the rate limit, the relay route and the devices it can take, the titles language
 * of the source, the comment switches, the values of the declared settings by key ([settings]) with the secrets that have one ([secrets]) and those just
 * entered that [secretStore] refused, with the reason ([refusedSecrets]), the WebView session, and what it used ([usage]) as it was at [nowMillis].
 */
internal data class ExtensionPageUi(
    val rate: RateLimit = RateLimit.Auto,
    val relay: RelayRoute = RelayRoute.Auto,
    val devices: List<RelayDevice> = emptyList(),
    val movedTo: String? = null,
    val titlesOwn: String = "",
    /** What AI does with the source's text ([sourceAiPref]); null while AI is off. */
    val ai: String? = null,
    val comments: CommentSurfaces = CommentSurfaces(),
    val settings: Map<String, String?> = emptyMap(),
    val secrets: Set<String> = emptySet(),
    val refusedSecrets: Map<String, SecretFailure> = emptyMap(),
    val secretStore: SecretBackend? = null,
    val webView: WebViewSessionSummary = WebViewSessionSummary(),
    val webViewAvailable: Boolean = false,
    /** Null until it is read. */
    val usage: ExtensionUsage? = null,
    val nowMillis: Long = 0,
)

/**
 * What Settings › Sources & extensions draws (docs/ui.md). [installed] is null until the first query answers, so the first frame is not "none installed";
 * [page] is the page open below the entry page and [openId] the extension whose own page is open, with [extension] its settings. [sources], [keys],
 * [sourceOrder] (null while it loads) and [titlesGlobal] are what the entry page, the source order page and the pages' rows show.
 */
@Immutable
internal data class ExtensionsUiState(
    val repos: List<Repo> = emptyList(),
    val installed: List<InstalledExtension>? = null,
    val grants: List<Grant> = emptyList(),
    val page: ExtPage? = null,
    val openId: String? = null,
    val sources: InstalledSources = InstalledSources(),
    val keys: SearchKeys = SearchKeys(),
    val sourceOrder: List<String>? = null,
    val titlesGlobal: String = otherLanguagesRule(OtherLanguagesPref.default, TitlesLanguagePref.default),
    val extension: ExtensionPageUi? = null,
)

/**
 * Settings › Sources & extensions' state over [extensions] (docs/ui.md): the repos, the installed extensions and their domain grants, and which page is open.
 * The open page and extension live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ExtensionsViewModel(
    private val extensions: ExtensionRepository,
    private val handle: SavedStateHandle,
    private val prefs: PrefStore,
    sources: InstalledSourcesUseCase,
    searchKeys: SearchKeysUseCase,
    private val mediaLinks: MediaLinkRepository,
    private val streams: StreamRepository,
    private val sync: SyncService,
    private val relay: SourceRelay,
    private val device: DeviceState,
    private val usage: ExtensionUsageRepository,
    private val clock: () -> Long,
) : ViewModel() {
    private val page = handle.getMutableStateFlow(PAGE, "")
    private val open = handle.getMutableStateFlow(OPEN, "")

    // why: of the open extension only, by the setting's key
    private val refusedSecrets = MutableStateFlow<Map<String, SecretFailure>>(emptyMap())

    // why: the global other-languages rule, resolved the same way the host resolves it (docs/library.md)
    private val titlesGlobal = combine(prefs.prefState(OtherLanguagesPref), prefs.prefState(TitlesLanguagePref)) { stored, legacy ->
        otherLanguagesRule(stored, legacy)
    }

    private val base = combine(extensions.repos(), extensions.installed(), extensions.grants(), page, open) { repos, installed, grants, p, id ->
        ExtensionsUiState(repos, installed, grants, ExtPage.entries.firstOrNull { it.name == p }, id.ifEmpty { null })
    }

    // why: the open extension's page follows its manifest, so a reinstall that changes the declared settings rebuilds it
    private val openPage: Flow<ExtensionPageUi?> = combine(open, extensions.installed()) { id, installed -> installed.firstOrNull { it.id == id } }
        .distinctUntilChanged { a, b -> a?.id == b?.id && a?.manifest == b?.manifest }
        .flatMapLatest { ext -> if (ext == null) flowOf(null) else pageOf(ext) }
        // why: the page's own flows answer after the rest of the screen's state, which does not wait for them
        .onStart { emit(null) }

    private val around = combine(
        sources.sources().onStart { emit(InstalledSources()) },
        searchKeys.keys().onStart { emit(SearchKeys()) },
        mediaLinks.sourceOrder().map<List<String>, List<String>?> { it }.onStart { emit(null) },
        titlesGlobal,
        openPage,
        ::Around,
    )

    val uiState: StateFlow<ExtensionsUiState> = combine(base, around) { s, a ->
        s.copy(sources = a.sources, keys = a.keys, sourceOrder = a.order, titlesGlobal = a.titlesGlobal, extension = a.page)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        ExtensionsUiState(),
    )

    private class Around(val sources: InstalledSources, val keys: SearchKeys, val order: List<String>?, val titlesGlobal: String, val page: ExtensionPageUi?)

    private class Stored(val rate: RateLimit, val relay: RelayRoute, val titlesOwn: String, val settings: Map<String, String?>, val secrets: Set<String>)

    private class Live(val comments: CommentSurfaces, val devices: List<RelayDevice>, val moved: String?, val webView: WebViewSessionSummary, val ai: String?)

    private inline fun <reified T> List<Flow<T>>.together(): Flow<List<T>> = if (isEmpty()) flowOf(emptyList()) else combine(this) { it.toList() }

    private fun pageOf(ext: InstalledExtension): Flow<ExtensionPageUi> {
        val id = ext.id
        val specs = runCatching { ext.parsedManifest().settings }.getOrDefault(emptyList())
        val declared = specs.map { s -> prefs.prefState(extensionSettingPref(id, s.key)).map { s.key to it } }.together().map { it.toMap() }
        val secrets = specs.filter { it.type == SETTING_SECRET }.map { s -> prefs.prefState(extensionSecretPref(id, s.key)).map { s.key to (it != null) } }.together()
            .map { rows -> rows.filter { it.second }.map { it.first }.toSet() }
        val stored = combine(prefs.prefState(rateLimitPref(id)), prefs.prefState(relayRoutePref(id)), prefs.prefState(sourceTitlesLanguagePref(id)), declared, secrets, ::Stored)
        val devices = sync.overview().map { o -> o.peers.map { RelayDevice(it.device.id, it.device.name) } }
        val live = combine(
            streams.commentSurfaces(id, null, false).onStart { emit(CommentSurfaces()) },
            devices.onStart { emit(emptyList()) },
            relay.moved,
            extensions.observeWebViewSession(id).onStart { emit(WebViewSessionSummary()) },
            combine(prefs.prefState(AiEnabledPref), prefs.prefState(sourceAiPref(id))) { on, own -> own.takeIf { on } },
        ) { c, d, m, w, ai -> Live(c, d, m[id], w, ai) }
        val available = device.webView?.available == true
        return combine(stored, live, refusedSecrets, usage.usage(id)) { s, l, refused, used ->
            ExtensionPageUi(s.rate, s.relay, l.devices, l.moved, s.titlesOwn, l.ai, l.comments, s.settings, s.secrets, refused, prefs.secretStore, l.webView, available, used, clock())
        }
    }

    /** Opens [to] below the entry page, or the entry page itself for null. */
    fun openPage(to: ExtPage?) {
        page.value = to?.name.orEmpty()
    }

    /** Opens the page of the extension [id], or closes it for null. */
    fun openExtension(id: String?) {
        refusedSecrets.value = emptyMap()
        open.value = id.orEmpty()
    }

    suspend fun previewRepo(input: String): RepoPreview = extensions.previewRepo(input)

    suspend fun trustRepo(preview: RepoPreview) = extensions.trustRepo(preview)

    suspend fun removeRepo(url: String) = extensions.removeRepo(url)

    suspend fun addOfficialRepo() = extensions.addOfficialRepo()

    /** Installs [entry]; [approved] is what the person agreed to after an earlier call asked for it. */
    suspend fun install(repoUrl: String, entry: IndexEntry, approved: InstallResult.NeedsApproval?): InstallResult = extensions.install(repoUrl, entry, approved?.domains.orEmpty(), approved?.hiddenBrowser == true)

    /** Installs [ext] with what the person agreed to in [approved]. */
    suspend fun installUnsigned(ext: UnsignedExtension, approved: InstallResult.NeedsApproval): InstallResult = extensions.installUnsigned(ext, approved.domains, approved.hiddenBrowser)

    suspend fun uninstall(id: String) = extensions.uninstall(id)

    suspend fun addGrant(extensionId: String, input: String) = extensions.addGrant(extensionId, input)

    suspend fun removeGrant(extensionId: String, domain: String) = extensions.removeGrant(extensionId, domain)

    /** Sets [id]'s rate limit. */
    fun setRateLimit(id: String, limit: RateLimit) {
        viewModelScope.launch { prefs.set(rateLimitPref(id), limit) }
    }

    /** Sets the route [id]'s calls take through a paired device. */
    fun setRelayRoute(id: String, route: RelayRoute) {
        viewModelScope.launch { prefs.set(relayRoutePref(id), route) }
    }

    /** Sets the titles language of [id]'s source. */
    fun setTitlesLanguage(id: String, language: String) {
        viewModelScope.launch { prefs.set(sourceTitlesLanguagePref(id), language) }
    }

    /** Sets what AI does with the text of [id]'s source. */
    fun setAi(id: String, value: String) {
        viewModelScope.launch { prefs.set(sourceAiPref(id), value) }
    }

    /** Turns [id]'s comments on or off. */
    fun setComments(id: String, on: Boolean) {
        viewModelScope.launch { prefs.set(commentsPref(id), on) }
    }

    /** Stores [value] (null clears it) for the declared setting [key] of [id]. */
    fun setSetting(id: String, key: String, value: String?) {
        viewModelScope.launch { prefs.set(extensionSettingPref(id, key), value) }
    }

    /** Stores [value] (null clears it) for the secret [key] of [id], the open extension; the value is never read back, and one the secret store refuses is named in the page. */
    fun setSecret(id: String, key: String, value: String?) {
        viewModelScope.launch {
            val refusal = secretRefusal { prefs.set(extensionSecretPref(id, key), value) }
            // why: the store can take long to answer, and by then another extension may be open
            if (open.value == id) refusedSecrets.update { if (refusal == null) it - key else it + (key to refusal) }
        }
    }

    /** Sets the search key of the source [source]. */
    fun setSearchKey(source: String, key: String) {
        viewModelScope.launch { prefs.set(searchKeyPref(source), key) }
    }

    /** Sets the character that starts a search key. */
    fun setSearchTrigger(trigger: String) {
        viewModelScope.launch { prefs.set(SearchTriggerPref, trigger) }
    }

    /** Stores the order copies of one video are picked in. */
    fun setSourceOrder(order: List<String>) {
        viewModelScope.launch { mediaLinks.setSourceOrder(order) }
    }

    /** Opens [id]'s sign-in WebView and waits for it to close; true when the session was kept, false when it was cancelled. */
    suspend fun openWebView(id: String, url: String? = null, challenge: ChallengeKind? = null): Boolean = !extensions.openInteractiveWebView(id, url, challenge).cancelled

    suspend fun clearWebView(id: String) = extensions.clearWebViewSession(id)

    private companion object {
        const val PAGE = "page"
        const val OPEN = "open"

        // why: the lists keep running through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
