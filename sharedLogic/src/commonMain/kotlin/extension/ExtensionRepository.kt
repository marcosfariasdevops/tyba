package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BStored
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ExtensionRestore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SourceHosts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.mihonIndexUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.parseMihonIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressLogPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.currentImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.imagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.underHeavyLoad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.ktor.client.HttpClient
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import okio.Path

/**
 * Extensions, their repos and trust (docs/extensions.md): the repos and what they install, the grants, opening an extension's runtime with its
 * settings, chat, image quality and WebView session, and the extension side of a Mihon import. The extension side of a backup restore
 * ([reinstallExtensions], [restoreStore]) sits below it, on the database, since the backup tables call it with the backup's own rows.
 * Every write to repos, extensions and grants goes through here and `extension/Trust.kt` (ADRs 0004, 0005, 0009).
 */
public interface ExtensionRepository {
    /** The installed extensions, local ones too. */
    public fun installed(): Flow<List<InstalledExtension>>

    /** The trusted repos. */
    public fun repos(): Flow<List<Repo>>

    /** The user-granted domains of every extension. */
    public fun grants(): Flow<List<Grant>>

    /**
     * Adds the official repo unless the user removed it; an existing row is kept.
     * A row stored under the old GitLab Pages URL moves to [OFFICIAL_REPO_URL] first, with its installed extensions (same key).
     */
    public suspend fun seedOfficialRepo()

    /** Re-adds the official repo after the user removed it. */
    public suspend fun addOfficialRepo()

    /** Fetches the repo at [input] (normalised with [normalizeRepoUrl]) and checks its key against the one pinned here. */
    public suspend fun previewRepo(input: String): RepoPreview

    /** Pins [preview]'s key; throws [ExtensionRejected] when the key changed. */
    public suspend fun trustRepo(preview: RepoPreview)

    /** Removes the repo at [url] with its extensions, their grants and their WebView sessions. */
    public suspend fun removeRepo(url: String)

    /** Installs an extension from a hand-picked file, which no repo vouches for (ADR 0009), with the approvals of [install]. */
    public suspend fun installUnsigned(ext: UnsignedExtension, approved: Set<String> = emptySet(), approvedHiddenBrowser: Boolean = false): InstallResult

    /**
     * [approved] is the set of new domains the user agreed to, [approvedHiddenBrowser] whether they agreed to a hidden browser it did not have;
     * a manifest that needs anything else asks again.
     */
    public suspend fun install(repoUrl: String, entry: IndexEntry, approved: Set<String> = emptySet(), approvedHiddenBrowser: Boolean = false): InstallResult

    /** What the official repo offers, each with its manifest; throws [ExtensionRejected] when the repo is not here or has another key ([isOfficial]). */
    public suspend fun officialOffers(): OfficialOffers

    /**
     * Installs [entry] from the official repo for a person who saw the domains it reaches, [shown], beside the button: a first install
     * asks again only for a domain that was not among them ([approvedByTap]), and for the hidden browser, which the row does not name.
     */
    public suspend fun installOfficial(entry: IndexEntry, shown: Set<String>): InstallResult

    /** Removes [id] with its grants and its WebView session. */
    public suspend fun uninstall(id: String)

    /** Grants [extensionId] the domain in [input]; throws [ExtensionRejected] when it does not take user-added domains or the domain is bad. */
    public suspend fun addGrant(extensionId: String, input: String)

    public suspend fun removeGrant(extensionId: String, domain: String)

    /** The runtime of [extensionId] (one of its sources, [sourceId]); null when it is not installed. Throws [ExtensionUnloadable] when this app no longer loads it. */
    public suspend fun openRuntime(extensionId: String, sourceId: String? = null): QuickJsRuntime?

    /** The values set for [m]'s settings, secrets included, by setting key. */
    public suspend fun settings(m: Manifest): Map<String, String>

    /** True when [source] (under [sourceId], API 1.14.0) is installed and declares [Capability.CHAT]. */
    public suspend fun hasChat(source: String, sourceId: String? = null): Boolean

    /** Chat for one item: opens the source's runtime, runs [chatSession] with the app's chat connector, closes the runtime when the flow ends. Emits [ChatEvent.Failed] when the source is not installed or no longer loads. */
    public fun chat(source: String, itemId: String, sourceId: String? = null): Flow<ChatEvent>

    /** The image quality picked for each [ImageKind]. */
    public fun imagePrefs(): Flow<ImagePrefs>

    /** Per-extension isolated disk storage directory for native WebView engines. */
    public fun webViewStorageDir(extensionId: String): Path

    /** Observes how many cookies that have not expired and whether a `User-Agent` are stored for [extensionId]. */
    public fun observeWebViewSession(extensionId: String): Flow<WebViewSessionSummary>

    /**
     * Opens an interactive browser session for [extensionId] at [url] (or its manifest/domain default) and persists synced cookies and UA.
     * [challenge] is what the source asked for, null when the person opened it unasked; a finished check is counted ([ExtensionUse.BROWSER_CHECK]).
     */
    public suspend fun openInteractiveWebView(extensionId: String, url: String? = null, challenge: ChallengeKind? = null): WebViewSessionSnapshot

    /**
     * Clears the saved cookies and `User-Agent` of [extensionId] at once, and its native WebView storage after a page load or window of it that
     * is open now, even when the caller is cancelled. A call that is running saves no session any more. What the extension used
     * ([ExtensionUsageRepository]) stays.
     */
    public suspend fun clearWebViewSession(extensionId: String)

    /**
     * [extensionId]'s installed allowlisted WebView session context for resolving missing session headers per request URL, or null when the
     * extension is not installed, lacks [Capability.WEBVIEW], or its session cannot be read; never throws.
     */
    public suspend fun webViewSessionFor(extensionId: String): WebViewSessionRequest?

    /**
     * Allowlisted WebView session headers (`Cookie`, `User-Agent`) to add to requests for [extensionId] to every URL in [urls], skipping any
     * header named in [existingHeaders] (case-insensitively). Empty when [extensionId] is not installed, lacks [Capability.WEBVIEW], any URL is
     * outside its policy, or nothing applies; never fails image or media loading.
     */
    public suspend fun webViewSessionHeaders(
        extensionId: String,
        urls: Collection<String>,
        existingHeaders: Collection<String> = emptyList(),
    ): Map<String, String>

    /** The installed extensions a source can go to, by name; local ones too. */
    public suspend fun importExtensions(): List<ImportExtension>

    /** Fetches each repo's index.min.json (data only, docs/backup.md); asked for by the user each time. */
    public suspend fun fetchMihonSourceHosts(repos: List<MihonRepo>): SourceHosts
}

// why: the repo's first home (GitLab Pages) now only redirects; installs made before the move still store it
private const val OLD_OFFICIAL_REPO_URL = "https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json"

private const val INDEX_MAX_BYTES = 1024 * 1024

// why: a small cap, so a repo with many extensions does not open a connection for each of them at once
private const val MANIFESTS_AT_ONCE = 6

private const val MIHON_INDEX_MAX = 8 * 1024 * 1024

/** [ExtensionRepository] over the extension tables of [db], with the HTTP clients, the source relay, the settings, the store write queue and the platform's WebView engine. */
public class RoomExtensionRepository(
    private val db: TybaDatabase,
    private val http: HttpClient,
    private val extensionHttp: HttpFetcher,
    private val prefs: PrefStore,
    private val device: DeviceState,
    private val networkPolicy: NetworkPolicy,
    private val sourceRelay: SourceRelay,
    private val storeWrites: StoreWrites,
    private val pacers: Pacers,
    private val chatConnector: ChatConnector,
    /** [CacheDir][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir]. */
    private val cacheDir: Path,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** The loopback proxy of each WebView session. */
    private val webViewProxies: WebViewProxies,
    private val usage: ExtensionUsageRecorder,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val backgroundScope: CoroutineScope,
) : ExtensionRepository {
    // why: a runtime keeps the session it opened with in memory, so what it holds from before a clear is told apart by the count it opened at
    private val sessionClears = concurrentMap<String, Int>()

    private fun clearsOf(extensionId: String): Int = sessionClears[extensionId] ?: 0

    /** Makes every open session of [extensionId] forget what it holds and save nothing more; called in the turn that removes the stored one. */
    private fun outdateSessions(extensionId: String) {
        sessionClears.mergeValue(extensionId, 1, Int::plus)
    }

    override fun installed(): Flow<List<InstalledExtension>> = db.extensions().observeInstalled()

    override fun repos(): Flow<List<Repo>> = db.extensions().observeRepos()

    override fun grants(): Flow<List<Grant>> = db.extensions().observeGrants()

    override suspend fun seedOfficialRepo() {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val dao = db.extensions()
                val old = dao.repo(OLD_OFFICIAL_REPO_URL) ?: return@immediateTransaction
                dao.insertRepos(listOf(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY, old.addedAtMillis)))
                dao.moveInstalled(OLD_OFFICIAL_REPO_URL, OFFICIAL_REPO_URL)
                dao.deleteRepo(OLD_OFFICIAL_REPO_URL)
            }
        }
        if (prefs.prefValue(OfficialRepoRemovedPref)) return
        db.extensions().insertRepos(listOf(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY, clock())))
    }

    override suspend fun addOfficialRepo() {
        prefs.set(OfficialRepoRemovedPref, false)
        seedOfficialRepo()
    }

    override suspend fun previewRepo(input: String): RepoPreview {
        val url = normalizeRepoUrl(input)
        val index = parseIndex(http.getLimited(url, INDEX_MAX_BYTES).decodeToString())
        val presented = decodeKey(index.publicKey)
        // why: ADR 0004: the official repo's key ships with the app, so it never asks for trust on first use
        val pinned = (db.extensions().repo(url)?.publicKey ?: OFFICIAL_REPO_KEY.takeIf { url == OFFICIAL_REPO_URL })?.let(::decodeKey)
        return RepoPreview(url, index, checkRepoKey(pinned, presented))
    }

    override suspend fun trustRepo(preview: RepoPreview) {
        when (preview.key) {
            KeyCheck.Mismatch -> throw ExtensionRejected("repo key changed; remove and re-add the repo")
            is KeyCheck.FirstUse -> db.extensions().insertRepos(listOf(Repo(preview.url, preview.index.publicKey, clock())))
            KeyCheck.Trusted -> if (preview.url == OFFICIAL_REPO_URL && db.extensions().repo(preview.url) == null) addOfficialRepo()
        }
    }

    override suspend fun removeRepo(url: String) {
        // why: in the queue of the sessions' writes, so a call that is still running saves its session before the removal or not at all
        val removedIds = storeWrites.inTurn {
            db.useWriterConnection { tx ->
                tx.immediateTransaction {
                    val dao = db.extensions()
                    val ids = dao.installedFrom(url).map { it.id }
                    dropRepo(dao, url)
                    for (id in ids) {
                        db.settings().delete(webViewCookiesPref(id).key)
                        db.settings().delete(webViewUserAgentPref(id).key)
                    }
                    forgetAddresses(ids)
                    ids
                }
            }.onEach(::outdateSessions)
        }
        if (url == OFFICIAL_REPO_URL) prefs.set(OfficialRepoRemovedPref, true)
        for (id in removedIds) {
            val dir = webViewStorageDir(id)
            device.webView?.clearStorage(id, dir)
            dir.deleteTree()
        }
    }

    // why: no repo vouches for the code, so even a first install asks to approve every domain; updates are a reinstall
    override suspend fun installUnsigned(ext: UnsignedExtension, approved: Set<String>, approvedHiddenBrowser: Boolean): InstallResult = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val dao = db.extensions()
            val m = ext.manifest
            val existing = dao.installed(m.id)
            checkInstall(existing, m, LOCAL_REPO, approved, approvedHiddenBrowser)?.let { return@immediateTransaction it }
            if (existing == null) dao.deleteGrantsOf(m.id)
            dao.insertRepos(listOf(Repo(LOCAL_REPO, "", clock())))
            dao.upsertInstalled(InstalledExtension(m.id, LOCAL_REPO, m.name, m.version, ext.manifestBytes.decodeToString(), ext.bundleBytes.decodeToString(), "", clock()))
            InstallResult.Installed
        }
    }

    override suspend fun officialOffers(): OfficialOffers = coroutineScope {
        val repo = db.extensions().repo(OFFICIAL_REPO_URL) ?: throw ExtensionRejected("repo not trusted")
        val preview = previewRepo(repo.url)
        if (!repo.isOfficial || preview.key != KeyCheck.Trusted) throw ExtensionRejected("repo key changed; remove and re-add the repo")
        val slots = Semaphore(MANIFESTS_AT_ONCE)
        val read = preview.index.extensions.map { entry -> async { slots.withPermit { runCatchingExceptions { ExtensionOffer(entry, manifestOf(repo, entry)) }.getOrNull() } } }.awaitAll()
        OfficialOffers(read.filterNotNull(), read.count { it == null })
    }

    private suspend fun manifestOf(repo: Repo, entry: IndexEntry): Manifest {
        val text = strictUtf8(http.getLimited(resolve(repo.url, entry.manifest), INDEX_MAX_BYTES))
        requireApiOf(text)
        val manifest = lenientJson.decodeFromString<Manifest>(text)
        requireLoadable(manifest)
        if (manifest.id != entry.id) throw ExtensionRejected("${entry.id} has the manifest of ${manifest.id}")
        return manifest
    }

    override suspend fun install(repoUrl: String, entry: IndexEntry, approved: Set<String>, approvedHiddenBrowser: Boolean): InstallResult = installFrom(repoUrl, entry, approvedHiddenBrowser = approvedHiddenBrowser) { _, _ -> approved }

    override suspend fun installOfficial(entry: IndexEntry, shown: Set<String>): InstallResult = installFrom(OFFICIAL_REPO_URL, entry, entry.id) { repo, existing -> approvedByTap(repo, existing, shown) }

    private fun resolve(repoUrl: String, rel: String) = URLBuilder(repoUrl).takeFrom(rel).buildString()

    /** Installs [entry] with the domains [approved] answers for the repo whose key it was checked against and the installed extension it replaces, and with the hidden browser when [approvedHiddenBrowser]. A signed manifest of another id than [expected], when given, is refused. */
    private suspend fun installFrom(repoUrl: String, entry: IndexEntry, expected: String? = null, approvedHiddenBrowser: Boolean = false, approved: (Repo, InstalledExtension?) -> Set<String>): InstallResult {
        val dao = db.extensions()
        val repo = dao.repo(repoUrl) ?: throw ExtensionRejected("repo not trusted")
        // why: the signature covers the downloaded bytes, so keep them raw
        val manifestBytes = http.getLimited(resolve(repoUrl, entry.manifest), MAX_BYTES)
        val bundleBytes = http.getLimited(resolve(repoUrl, entry.bundle), MAX_BYTES)
        val verified = verifyExtension(decodeKey(repo.publicKey), manifestBytes, bundleBytes, entry.signature)
        val m = verified.manifest
        if (expected != null && m.id != expected) throw ExtensionRejected("$expected has the manifest of ${m.id}")
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val existing = dao.installed(m.id)
                checkInstall(existing, m, repoUrl, approved(repo, existing), approvedHiddenBrowser)?.let { return@immediateTransaction it }
                dao.upsertInstalled(
                    InstalledExtension(m.id, repoUrl, m.name, m.version, manifestBytes.decodeToString(), verified.code, entry.signature, clock()),
                )
                // a grant restored before this extension was installed applies only if this manifest accepts it
                dao.grantsOf(m.id).forEach { g ->
                    val kept = runCatching { acceptGrant(m, g) }.getOrNull()
                    if (kept != g) dao.removeGrant(m.id, g)
                    if (kept != null && kept != g) dao.addGrants(listOf(Grant(m.id, kept)))
                }
                InstallResult.Installed
            }
        }
    }

    /** Drops the addresses [ids] asked, stored or still to be. */
    private suspend fun forgetAddresses(ids: List<String>) {
        ids.forEach(pacers::drain)
        prefs.set(AddressLogPref, prefs.prefValue(AddressLogPref) - ids.toSet())
    }

    // why: grants are keyed by id with no foreign key, so a later unsigned install of the same id must not inherit them
    override suspend fun uninstall(id: String) {
        storeWrites.inTurn {
            db.useWriterConnection { tx ->
                tx.immediateTransaction {
                    dropExtension(db.extensions(), id)
                    db.settings().delete(webViewCookiesPref(id).key)
                    db.settings().delete(webViewUserAgentPref(id).key)
                    forgetAddresses(listOf(id))
                }
            }
            outdateSessions(id)
        }
        val dir = webViewStorageDir(id)
        device.webView?.clearStorage(id, dir)
        dir.deleteTree()
    }

    override suspend fun addGrant(extensionId: String, input: String) {
        val ext = db.extensions().installed(extensionId) ?: throw ExtensionRejected("$extensionId is not installed")
        db.extensions().addGrants(listOf(Grant(extensionId, acceptGrant(ext.parsedManifest(), input))))
    }

    override suspend fun removeGrant(extensionId: String, domain: String): Unit = db.extensions().removeGrant(extensionId, normalizeDomain(domain))

    override suspend fun openRuntime(extensionId: String, sourceId: String?): QuickJsRuntime? {
        if (isBuiltInSource(extensionId)) return null
        val dao = db.extensions()
        // why: a store's writes are fire-and-forget, so wait for them or a new runtime reads stale values
        storeWrites.await()
        val ext = dao.installed(extensionId) ?: return null
        // why: an installed extension is checked again on every open, so one that a newer app rejects throws here, once, as ExtensionUnloadable
        val verified = try {
            if (ext.isLocal) {
                parseUnsignedExtension(ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray()).let { VerifiedExtension(it.manifest, ext.code) }
            } else {
                val repo = dao.repo(ext.repoUrl) ?: return null
                verifyExtension(decodeKey(repo.publicKey), ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray(), ext.signature)
            }
        } catch (e: ExtensionRejected) {
            throw ExtensionUnloadable(extensionId, e.errorText(), e)
        }
        val webViewSession = if (Capability.WEBVIEW in verified.manifest.capabilities) {
            // why: read before the stored cookies are, so a clear between the two outdates this session and never leaves it with the old ones
            val openedAt = clearsOf(extensionId)
            DbWebViewSessionStore(
                extensionId,
                prefs.prefValue(webViewCookiesPref(extensionId)),
                prefs.prefValue(webViewUserAgentPref(extensionId)),
                db.settings(),
                prefs,
                storeWrites,
                openedAt,
            ) { clearsOf(extensionId) }
        } else {
            null
        }
        val appTag = deviceLanguageTag()
        val rule = titlesLanguagePick(
            prefs.prefValue(sourceTitlesLanguagePref(extensionId)),
            otherLanguagesRule(prefs.prefValue(OtherLanguagesPref), prefs.prefValue(TitlesLanguagePref)),
        )
        val rateLimit = prefs.prefValue(rateLimitPref(extensionId))
        return ExtensionRuntime.load(
            verified,
            RateLimitedHttp(sourceRelay.fetcher(extensionId, extensionHttp), extensionId, rateLimit, pacers) { sourceRelay.peerFor(extensionId) },
            DbExtensionStore(extensionId, dao.storeOf(extensionId), dao, storeWrites),
            if (verified.manifest.userDomains) dao.grantsOf(extensionId) else emptyList(),
            settings(verified.manifest),
            sourceId = sourceId,
            images = prefs.currentImagePrefs(device.metered.value).let { if (networkPolicy.isHeavyLoad(extensionId)) it.underHeavyLoad() else it },
            contentLanguage = contentLanguageFor(rule, appTag),
            keptLanguages = keptLanguagesFor(prefs.prefValue(KeptLanguagesPref), appTag),
            filter = ContentFilter(
                maxRating = prefs.prefValue(MaxContentRatingPref),
                audience = verified.manifest.audienceOf(sourceId ?: verified.manifest.defaultSource()),
                readingLanguages = readingLanguagesFor(prefs.prefValue(ReadingLanguagesPref), appTag),
            ),
            webView = device.webView,
            webViewSession = webViewSession,
            webViewStorageDir = webViewStorageDir(extensionId),
            clock = clock,
            webViewProxies = webViewProxies,
            pacers = pacers,
            rateLimit = rateLimit,
            sourceRelay = sourceRelay,
            usage = usage,
        )
    }

    override suspend fun settings(m: Manifest): Map<String, String> = m.settings.mapNotNull { s -> prefs.secrets.get(if (s.type == SETTING_SECRET) extensionSecretKey(m.id, s.key) else extensionSettingKey(m.id, s.key))?.let { s.key to it } }.toMap()

    override suspend fun hasChat(source: String, sourceId: String?): Boolean = !isBuiltInSource(source) && db.extensions().installed(source)?.manifestOrNull()?.capabilitiesOf(sourceId)?.contains(Capability.CHAT) == true

    override fun chat(source: String, itemId: String, sourceId: String?): Flow<ChatEvent> = flow {
        // why: not callSourceOrNull, which would count an exception thrown by the collector as a source failure and may reroute
        val rt = try {
            openRuntime(source, sourceId)
        } catch (e: ExtensionUnloadable) {
            emit(ChatEvent.Failed(e.errorText()))
            return@flow
        }
        if (rt == null) emit(ChatEvent.Failed(notInstalled(source).message.orEmpty())) else rt.use { emitAll(chatSession(it, itemId, chatConnector)) }
    }

    override fun imagePrefs(): Flow<ImagePrefs> = prefs.imagePrefs()

    // why: under the cache dir on purpose; the saved cookie jar and User-Agent live in prefs, so the OS clearing it only drops engine caches
    override fun webViewStorageDir(extensionId: String): Path = cacheDir / "webview" / sanitizedExtensionStorageName(extensionId)

    override fun observeWebViewSession(extensionId: String): Flow<WebViewSessionSummary> = combine(
        prefs.pref(webViewCookiesPref(extensionId)),
        prefs.pref(webViewUserAgentPref(extensionId)),
    ) { cookies, ua ->
        WebViewSessionSummary(cookieCount = cookies.count { it.isValidAt(clock()) }, hasUserAgent = !ua.isNullOrBlank())
    }

    override suspend fun openInteractiveWebView(extensionId: String, url: String?, challenge: ChallengeKind?): WebViewSessionSnapshot {
        storeWrites.await()
        val dao = db.extensions()
        val ext = dao.installed(extensionId) ?: throw notInstalled(extensionId)
        val verified = verifyInstalledExtension(dao, ext)
        val manifest = verified.manifest
        if (Capability.WEBVIEW !in manifest.capabilities) {
            throw ExtensionRejected("$extensionId does not declare webview capability")
        }
        val backend = device.webView?.takeIf { it.available } ?: throw ExtensionRejected("No WebView engine is available on this device")
        val policy = buildWebViewPolicy(manifest, dao.grantsOf(extensionId), settings(manifest))
        val startUrl = resolveInteractiveStartUrl(manifest, policy, settings(manifest), url)
        val cookiesPref = webViewCookiesPref(extensionId)
        val uaPref = webViewUserAgentPref(extensionId)
        return pacers.extensionLock(extensionId).withLock {
            val relay = sourceRelay.proxyFor(extensionId)
            val openedAt = clearsOf(extensionId)
            val existingCookies = prefs.prefValue(cookiesPref).filter(policy::isCookieAllowed)
            val snapshot = webViewProxies.open(policy, relay).use { proxy ->
                backend.openInteractive(policy, proxy, startUrl, manifest.name, existingCookies, webViewStorageDir(extensionId))
            }
            if (!snapshot.cancelled) {
                if (challenge == ChallengeKind.VERIFY) usage.record(extensionId, Url(startUrl).host.lowercase(), setOf(ExtensionUse.BROWSER_CHECK))
                // why: replace the full cookie list so deletions or clears made inside the interactive WebView propagate to http.fetch
                val filtered = snapshot.cookies.filter(policy::isCookieAllowed)
                storeWrites.inTurn {
                    // why: a clear or an uninstall while the window was open took the session it started with
                    if (clearsOf(extensionId) == openedAt && dao.installed(extensionId) != null) {
                        prefs.set(cookiesPref, filtered)
                        prefs.set(uaPref, snapshot.userAgent?.takeIf { it.isNotBlank() })
                    }
                }
            }
            snapshot
        }
    }

    // why: in the background scope, since the page that asks can be left while a load holds the lock
    override suspend fun clearWebViewSession(extensionId: String) {
        backgroundScope.async {
            // why: before the lock, so the session is gone at once and no open call can save it again
            removeSession(extensionId)
            // why: an open load or window uses the storage until it ends
            pacers.extensionLock(extensionId).withLock {
                // why: again, since a call that looked at its session meanwhile can have the cookies of its load back in memory
                removeSession(extensionId)
                val storageDir = webViewStorageDir(extensionId)
                device.webView?.clearStorage(extensionId, storageDir)
                storageDir.deleteTree()
            }
        }.await()
    }

    // why: in the queue of the sessions' writes, so none of them falls between the removal and the count that outdates it
    private suspend fun removeSession(extensionId: String) = storeWrites.inTurn {
        prefs.set(webViewCookiesPref(extensionId), emptyList())
        prefs.set(webViewUserAgentPref(extensionId), null)
        outdateSessions(extensionId)
    }

    override suspend fun webViewSessionFor(extensionId: String): WebViewSessionRequest? = runCatchingExceptions {
        storeWrites.await()
        val dao = db.extensions()
        val ext = dao.installed(extensionId) ?: return@runCatchingExceptions null
        val manifest = ext.manifestOrNull() ?: return@runCatchingExceptions null
        if (Capability.WEBVIEW !in manifest.capabilities) return@runCatchingExceptions null
        val policy = buildWebViewPolicy(manifest, dao.grantsOf(extensionId), settings(manifest))
        val session = storedWebViewSessionSnapshot(extensionId, prefs, storeWrites)
        WebViewSessionRequest(extensionId, policy, session.cookies, session.userAgent, clock())
    }.getOrNull()

    override suspend fun webViewSessionHeaders(extensionId: String, urls: Collection<String>, existingHeaders: Collection<String>): Map<String, String> = webViewSessionFor(extensionId)?.headersFor(urls, existingHeaders).orEmpty()

    override suspend fun importExtensions(): List<ImportExtension> = db.extensions().list().map { ImportExtension(it.id, it.name) }.sortedBy { it.name.lowercase() }

    override suspend fun fetchMihonSourceHosts(repos: List<MihonRepo>): SourceHosts {
        val urls = LinkedHashMap<Long, String>()
        val failed = mutableListOf<String>()
        for (repo in repos) {
            val url = mihonIndexUrl(repo.url)
            if (url == null) {
                failed += repo.url
                continue
            }
            // why: the index is read as data only and nothing from the repo is run (docs/backup.md)
            runCatchingExceptions { urls.putAll(parseMihonIndex(http.getLimited(url, MIHON_INDEX_MAX).decodeToString())) }.onFailure { failed += repo.url }
        }
        return SourceHosts(urls, failed)
    }

    private fun buildWebViewPolicy(
        manifest: Manifest,
        grantedDomains: List<String>,
        settings: Map<String, String>,
    ): WebViewPolicy = webViewPolicyFor(manifest, grantedDomains, settings)
}

/**
 * Installs again every backed-up extension that is not installed, from its repo when that repo is pinned here (trusted in the preview), with the
 * domains and the hidden browser approved on the device that made the backup. [repository] previews the repos and installs.
 */
internal suspend fun reinstallExtensions(db: TybaDatabase, repository: ExtensionRepository, backed: List<BExtension>): List<ExtensionRestore> {
    val outcomes = mutableListOf<ExtensionRestore>()
    for (e in backed.distinctBy { it.id }) {
        if (db.extensions().installed(e.id) != null) continue
        // why: a cancelled restore stops here instead of recording every remaining extension as failed
        outcomes += runCatchingExceptions { restoreExtension(db, repository, e) }.getOrElse { t ->
            ExtensionRestore(e.id, e.name, false, t.message ?: t::class.simpleName)
        }
    }
    return outcomes
}

private suspend fun restoreExtension(db: TybaDatabase, repository: ExtensionRepository, e: BExtension): ExtensionRestore {
    if (db.extensions().repo(e.repoUrl) == null) return ExtensionRestore(e.id, e.name, false, "repo not trusted")
    val repo = repository.previewRepo(e.repoUrl)
    if (repo.key != KeyCheck.Trusted) return ExtensionRestore(e.id, e.name, false, "repo key changed")
    val entry = repo.index.extensions.filter { it.id == e.id }.maxWithOrNull(compareBy({ semver(it.version).first }, { semver(it.version).second }, { semver(it.version).third }))
        ?: return ExtensionRestore(e.id, e.name, false, "no longer in its repo")
    // why: only a backup that says the extension had no hidden browser (false) leaves it to be asked for; true was approved, and null is a backup made before it needed approval, whose extensions keep what they could do
    return when (val r = repository.install(e.repoUrl, entry, e.domains.toSet(), approvedHiddenBrowser = e.hiddenBrowser != false)) {
        InstallResult.Installed -> ExtensionRestore(e.id, e.name, true)
        is InstallResult.NeedsApproval -> ExtensionRestore(e.id, e.name, false, r.missing(e))
    }
}

/** What the version its repo has now needs and the backed-up one did not have. */
private fun InstallResult.NeedsApproval.missing(e: BExtension): String = listOfNotNull(
    (domains - e.domains.toSet()).takeIf { it.isNotEmpty() }?.let { "needs new domains: ${it.sorted().joinToString()}" },
    if (hiddenBrowser && e.hiddenBrowser == false) "needs the hidden browser" else null,
).joinToString("; ")

/** The stored values of installed extensions from a backup's Secrets section (ADR 0008), a few at a time: on a merge only the keys this device lacks. */
internal suspend fun restoreStore(db: TybaDatabase, values: Flow<List<BStored>>, replace: Boolean) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val here = mutableMapOf<String, Boolean>()
            val kept = mutableMapOf<String, Set<String>>()
            values.collect { chunk ->
                for (v in chunk) {
                    if (!here.getOrPut(v.extensionId) { db.extensions().installed(v.extensionId) != null }) continue
                    val keys = kept.getOrPut(v.extensionId) {
                        if (replace) db.extensions().deleteStoreOf(v.extensionId)
                        db.extensions().storeKeys(v.extensionId).toSet()
                    }
                    if (v.key !in keys) db.extensions().putStore(StoredValue(v.extensionId, v.key, v.value))
                }
            }
        }
    }
}
