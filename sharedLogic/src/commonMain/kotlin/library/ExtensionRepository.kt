package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.DbExtensionStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.DbWebViewSessionStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUnloadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_KEY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialRepoRemovedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimitedHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.acceptGrant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.audienceOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.capabilitiesOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.chatSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.checkInstall
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.checkRepoKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.decodeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.defaultSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.dropExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.dropRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.getLimited
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.normalizeDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.normalizeRepoUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.normalizedSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.notInstalled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.resolveInteractiveStartUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sanitizedExtensionStorageName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.semver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.serverGrants
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.titlesLanguagePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.usableGrants
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.verifyExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.verifyInstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewUserAgentPref
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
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

    /** Installs an extension from a hand-picked file, which no repo vouches for (ADR 0009). */
    public suspend fun installUnsigned(ext: UnsignedExtension, approved: Set<String> = emptySet()): InstallResult

    /** [approved] is the set of new domains the user agreed to; a manifest that needs any other domain asks again. */
    public suspend fun install(repoUrl: String, entry: IndexEntry, approved: Set<String> = emptySet()): InstallResult

    /** Removes [id] with its grants and its WebView session. */
    public suspend fun uninstall(id: String)

    /** Grants [extensionId] the domain in [input]; throws [ExtensionRejected] when it does not take user-added domains or the domain is bad. */
    public suspend fun addGrant(extensionId: String, input: String)

    public suspend fun removeGrant(extensionId: String, domain: String)

    /** The runtime of [extensionId] (one of its sources, [sourceId]); null when it is not installed. Throws [ExtensionUnloadable] when this app no longer loads it. */
    public suspend fun openRuntime(extensionId: String, sourceId: String? = null): ExtensionRuntime?

    /** The pace set for [extensionId] on this device. */
    public suspend fun rateLimitOf(extensionId: String): RateLimit

    /** The values set for [m]'s settings, secrets included, by setting key. */
    public suspend fun settings(m: Manifest): Map<String, String>

    /** True when [source] (under [sourceId], API 1.14.0) is installed and declares [Capability.CHAT]. */
    public suspend fun hasChat(source: String, sourceId: String? = null): Boolean

    /** Chat for one item: opens the source's runtime, runs [chatSession] with [Library.chatConnector], closes the runtime when the flow ends. Emits [ChatEvent.Failed] when the source is not installed or no longer loads. */
    public fun chat(source: String, itemId: String, sourceId: String? = null): Flow<ChatEvent>

    /** The image quality picked for each [ImageKind]. */
    public fun imagePrefs(): Flow<ImagePrefs>

    /** Per-extension isolated disk storage directory for native WebView engines. */
    public fun webViewStorageDir(extensionId: String): Path

    /** Observes how many cookies and whether a `User-Agent` are stored for [extensionId]. */
    public fun observeWebViewSession(extensionId: String): Flow<WebViewSessionSummary>

    /** Opens an interactive browser session for [extensionId] at [url] (or its manifest/domain default) and persists synced cookies and UA. */
    public suspend fun openInteractiveWebView(extensionId: String, url: String? = null): WebViewSessionSnapshot

    /** Clears saved cookies, `User-Agent`, and native WebView storage for [extensionId]. */
    public suspend fun clearWebViewSession(extensionId: String)

    /** The installed extensions a source can go to, by name; local ones too. */
    public suspend fun importExtensions(): List<ImportExtension>

    /** Fetches each repo's index.min.json (data only, docs/backup.md); asked for by the user each time. */
    public suspend fun fetchMihonSourceHosts(repos: List<MihonRepo>): SourceHosts
}

// why: the repo's first home (GitLab Pages) now only redirects; installs made before the move still store it
private const val OLD_OFFICIAL_REPO_URL = "https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json"

private const val INDEX_MAX_BYTES = 1024 * 1024

private const val MIHON_INDEX_MAX = 8 * 1024 * 1024

// why: takes Library for what is not the extensions' own: the HTTP clients, the source relay, the prefs, the store write queue and the WebView engine
internal class RoomExtensionRepository(private val library: Library) : ExtensionRepository {
    private val db get() = library.db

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
        if (library.prefValue(OfficialRepoRemovedPref)) return
        db.extensions().insertRepos(listOf(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY, library.clock())))
    }

    override suspend fun addOfficialRepo() {
        library.set(OfficialRepoRemovedPref, false)
        seedOfficialRepo()
    }

    override suspend fun previewRepo(input: String): RepoPreview {
        val url = normalizeRepoUrl(input)
        val index = parseIndex(library.http.getLimited(url, INDEX_MAX_BYTES).decodeToString())
        val presented = decodeKey(index.publicKey)
        // why: ADR 0004: the official repo's key ships with the app, so it never asks for trust on first use
        val pinned = (db.extensions().repo(url)?.publicKey ?: OFFICIAL_REPO_KEY.takeIf { url == OFFICIAL_REPO_URL })?.let(::decodeKey)
        return RepoPreview(url, index, checkRepoKey(pinned, presented))
    }

    override suspend fun trustRepo(preview: RepoPreview) {
        when (preview.key) {
            KeyCheck.Mismatch -> throw ExtensionRejected("repo key changed; remove and re-add the repo")
            is KeyCheck.FirstUse -> db.extensions().insertRepos(listOf(Repo(preview.url, preview.index.publicKey, library.clock())))
            KeyCheck.Trusted -> if (preview.url == OFFICIAL_REPO_URL && db.extensions().repo(preview.url) == null) addOfficialRepo()
        }
    }

    override suspend fun removeRepo(url: String) {
        library.storeWrites.await()
        val removedIds = db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val dao = db.extensions()
                val ids = dao.installedFrom(url).map { it.id }
                dropRepo(dao, url)
                for (id in ids) {
                    db.settings().delete(webViewCookiesPref(id).key)
                    db.settings().delete(webViewUserAgentPref(id).key)
                }
                ids
            }
        }
        if (url == OFFICIAL_REPO_URL) library.set(OfficialRepoRemovedPref, true)
        for (id in removedIds) {
            val dir = webViewStorageDir(id)
            library.device.webView?.clearStorage(id, dir)
            dir.deleteTree()
        }
    }

    // why: no repo vouches for the code, so even a first install asks to approve every domain; updates are a reinstall
    override suspend fun installUnsigned(ext: UnsignedExtension, approved: Set<String>): InstallResult = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val dao = db.extensions()
            val m = ext.manifest
            val existing = dao.installed(m.id)
            checkInstall(existing, m, LOCAL_REPO, approved)?.let { return@immediateTransaction it }
            if (existing == null) dao.deleteGrantsOf(m.id)
            dao.insertRepos(listOf(Repo(LOCAL_REPO, "", library.clock())))
            dao.upsertInstalled(InstalledExtension(m.id, LOCAL_REPO, m.name, m.version, ext.manifestBytes.decodeToString(), ext.bundleBytes.decodeToString(), "", library.clock()))
            InstallResult.Installed
        }
    }

    override suspend fun install(repoUrl: String, entry: IndexEntry, approved: Set<String>): InstallResult {
        val dao = db.extensions()
        val repo = dao.repo(repoUrl) ?: throw ExtensionRejected("repo not trusted")
        fun resolve(rel: String) = URLBuilder(repoUrl).takeFrom(rel).buildString()
        // why: the signature covers the downloaded bytes, so keep them raw
        val manifestBytes = library.http.getLimited(resolve(entry.manifest), MAX_BYTES)
        val bundleBytes = library.http.getLimited(resolve(entry.bundle), MAX_BYTES)
        val verified = verifyExtension(decodeKey(repo.publicKey), manifestBytes, bundleBytes, entry.signature)
        val m = verified.manifest
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                checkInstall(dao.installed(m.id), m, repoUrl, approved)?.let { return@immediateTransaction it }
                dao.upsertInstalled(
                    InstalledExtension(m.id, repoUrl, m.name, m.version, manifestBytes.decodeToString(), verified.code, entry.signature, library.clock()),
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

    // why: grants are keyed by id with no foreign key, so a later unsigned install of the same id must not inherit them
    override suspend fun uninstall(id: String) {
        library.storeWrites.await()
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                dropExtension(db.extensions(), id)
                db.settings().delete(webViewCookiesPref(id).key)
                db.settings().delete(webViewUserAgentPref(id).key)
            }
        }
        val dir = webViewStorageDir(id)
        library.device.webView?.clearStorage(id, dir)
        dir.deleteTree()
    }

    override suspend fun addGrant(extensionId: String, input: String) {
        val ext = db.extensions().installed(extensionId) ?: throw ExtensionRejected("$extensionId is not installed")
        db.extensions().addGrants(listOf(Grant(extensionId, acceptGrant(ext.parsedManifest(), input))))
    }

    override suspend fun removeGrant(extensionId: String, domain: String): Unit = db.extensions().removeGrant(extensionId, normalizeDomain(domain))

    override suspend fun openRuntime(extensionId: String, sourceId: String?): ExtensionRuntime? {
        val dao = db.extensions()
        // why: a store's writes are fire-and-forget, so wait for them or a new runtime reads stale values
        library.storeWrites.await()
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
            DbWebViewSessionStore(
                extensionId,
                library.prefValue(webViewCookiesPref(extensionId)),
                library.prefValue(webViewUserAgentPref(extensionId)),
                library,
            )
        } else {
            null
        }
        return ExtensionRuntime.load(
            verified,
            RateLimitedHttp(library.sourceRelay.fetcher(extensionId, library.extensionHttp), extensionId, rateLimitOf(extensionId), library.pacers) { library.sourceRelay.peerFor(extensionId) },
            DbExtensionStore(extensionId, dao.storeOf(extensionId), library),
            if (verified.manifest.userDomains) dao.grantsOf(extensionId) else emptyList(),
            settings(verified.manifest),
            sourceId = sourceId,
            images = library.currentImagePrefs().let { if (library.isHeavyLoad(extensionId)) it.underHeavyLoad() else it },
            contentLanguage = contentLanguageFor(titlesLanguagePick(library.prefValue(sourceTitlesLanguagePref(extensionId)), library.prefValue(TitlesLanguagePref)), java.util.Locale.getDefault().toLanguageTag()),
            filter = ContentFilter(
                maxRating = library.prefValue(MaxContentRatingPref),
                audience = verified.manifest.audienceOf(sourceId ?: verified.manifest.defaultSource()),
                readingLanguages = readingLanguagesFor(library.prefValue(ReadingLanguagesPref), java.util.Locale.getDefault().toLanguageTag()),
            ),
            webView = library.device.webView,
            webViewSession = webViewSession,
            webViewStorageDir = webViewStorageDir(extensionId),
            clock = library.clock,
        )
    }

    override suspend fun rateLimitOf(extensionId: String): RateLimit = library.prefValue(rateLimitPref(extensionId))

    override suspend fun settings(m: Manifest): Map<String, String> = m.settings.mapNotNull { s -> library.secrets.get(if (s.type == SETTING_SECRET) extensionSecretKey(m.id, s.key) else extensionSettingKey(m.id, s.key))?.let { s.key to it } }.toMap()

    override suspend fun hasChat(source: String, sourceId: String?): Boolean = db.extensions().installed(source)?.manifestOrNull()?.capabilitiesOf(sourceId)?.contains(Capability.CHAT) == true

    override fun chat(source: String, itemId: String, sourceId: String?): Flow<ChatEvent> = flow {
        // why: not callSourceOrNull, which would count an exception thrown by the collector as a source failure and may reroute
        val rt = try {
            openRuntime(source, sourceId)
        } catch (e: ExtensionUnloadable) {
            emit(ChatEvent.Failed(e.errorText()))
            return@flow
        }
        if (rt == null) emit(ChatEvent.Failed(notInstalled(source).message.orEmpty())) else rt.use { emitAll(chatSession(it, itemId, library.chatConnector)) }
    }

    override fun imagePrefs(): Flow<ImagePrefs> = combine(ImageKind.entries.map { k -> library.pref(imageQualityPref(k)) }) { qs -> ImagePrefs(ImageKind.entries.zip(qs).toMap()) }

    // why: under the cache dir on purpose; the saved cookie jar and User-Agent live in prefs, so the OS clearing it only drops engine caches
    override fun webViewStorageDir(extensionId: String): Path = library.cacheDir / "webview" / sanitizedExtensionStorageName(extensionId)

    override fun observeWebViewSession(extensionId: String): Flow<WebViewSessionSummary> = combine(
        library.pref(webViewCookiesPref(extensionId)),
        library.pref(webViewUserAgentPref(extensionId)),
    ) { cookies, ua ->
        WebViewSessionSummary(cookieCount = cookies.size, hasUserAgent = !ua.isNullOrBlank())
    }

    override suspend fun openInteractiveWebView(extensionId: String, url: String?): WebViewSessionSnapshot {
        library.storeWrites.await()
        val dao = db.extensions()
        val ext = dao.installed(extensionId) ?: throw notInstalled(extensionId)
        val verified = verifyInstalledExtension(dao, ext)
        val manifest = verified.manifest
        if (Capability.WEBVIEW !in manifest.capabilities) {
            throw ExtensionRejected("$extensionId does not declare webview capability")
        }
        val backend = library.device.webView?.takeIf { it.available } ?: throw ExtensionRejected("No WebView engine is available on this device")
        val policy = buildWebViewPolicy(manifest, dao.grantsOf(extensionId), settings(manifest))
        val startUrl = resolveInteractiveStartUrl(manifest, policy, settings(manifest), url)
        val cookiesPref = webViewCookiesPref(extensionId)
        val uaPref = webViewUserAgentPref(extensionId)
        val existingCookies = library.prefValue(cookiesPref).filter(policy::isCookieAllowed)
        val snapshot = WebViewProxy(policy).use { proxy ->
            backend.openInteractive(policy, proxy, startUrl, manifest.name, existingCookies, webViewStorageDir(extensionId))
        }
        if (!snapshot.cancelled) {
            // why: replace the full cookie list so deletions or clears made inside the interactive WebView propagate to http.fetch
            val filtered = snapshot.cookies.filter(policy::isCookieAllowed)
            library.set(cookiesPref, filtered)
            library.set(uaPref, snapshot.userAgent?.takeIf { it.isNotBlank() })
        }
        return snapshot
    }

    override suspend fun clearWebViewSession(extensionId: String) {
        library.storeWrites.await()
        library.set(webViewCookiesPref(extensionId), emptyList())
        library.set(webViewUserAgentPref(extensionId), null)
        val storageDir = webViewStorageDir(extensionId)
        library.device.webView?.clearStorage(extensionId, storageDir)
        storageDir.deleteTree()
    }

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
            try {
                urls.putAll(parseMihonIndex(library.http.getLimited(url, MIHON_INDEX_MAX).decodeToString()))
            } catch (e: CancellationException) {
                throw e
            } catch (ignored: Exception) {
                failed += repo.url
            }
        }
        return SourceHosts(urls, failed)
    }

    private fun buildWebViewPolicy(
        manifest: Manifest,
        grantedDomains: List<String>,
        settings: Map<String, String>,
    ): WebViewPolicy {
        val grants = usableGrants(manifest, grantedDomains)
        val picked = normalizedSettings(manifest, settings)
        val server = serverGrants(manifest, picked)
        return WebViewPolicy(manifest.id, manifest.domains + grants + server.domains, server.exact)
    }
}

/**
 * Installs again every backed-up extension that is not installed, from its repo when that repo is pinned here (trusted in the preview), with the
 * domains approved on the device that made the backup. [repository] previews the repos and installs.
 */
internal suspend fun TybaDatabase.reinstallExtensions(repository: ExtensionRepository, backed: List<BExtension>): List<ExtensionRestore> {
    val outcomes = mutableListOf<ExtensionRestore>()
    for (e in backed.distinctBy { it.id }) {
        if (extensions().installed(e.id) != null) continue
        outcomes += try {
            restoreExtension(repository, e)
        } catch (c: CancellationException) {
            // why: a cancelled restore stops here instead of recording every remaining extension as failed
            throw c
        } catch (@Suppress("TooGenericExceptionCaught") t: Exception) {
            ExtensionRestore(e.id, e.name, false, t.message ?: t::class.simpleName)
        }
    }
    return outcomes
}

private suspend fun TybaDatabase.restoreExtension(repository: ExtensionRepository, e: BExtension): ExtensionRestore {
    if (extensions().repo(e.repoUrl) == null) return ExtensionRestore(e.id, e.name, false, "repo not trusted")
    val repo = repository.previewRepo(e.repoUrl)
    if (repo.key != KeyCheck.Trusted) return ExtensionRestore(e.id, e.name, false, "repo key changed")
    val entry = repo.index.extensions.filter { it.id == e.id }.maxWithOrNull(compareBy({ semver(it.version).first }, { semver(it.version).second }, { semver(it.version).third }))
        ?: return ExtensionRestore(e.id, e.name, false, "no longer in its repo")
    return when (val r = repository.install(e.repoUrl, entry, e.domains.toSet())) {
        InstallResult.Installed -> ExtensionRestore(e.id, e.name, true)
        is InstallResult.NeedsApproval -> ExtensionRestore(e.id, e.name, false, "needs new domains: ${r.domains.sorted().joinToString()}")
    }
}

/** The stored values of installed extensions from a backup's Secrets section (ADR 0008): on a merge only the keys this device lacks. */
internal suspend fun TybaDatabase.restoreStore(values: List<BStored>, replace: Boolean) {
    val store = values.groupBy { it.extensionId }
    useWriterConnection { tx ->
        tx.immediateTransaction {
            for ((id, values) in store) {
                if (extensions().installed(id) == null) continue
                if (replace) extensions().deleteStoreOf(id)
                val have = extensions().storeOf(id).map { it.key }.toSet()
                values.filter { it.key !in have }.forEach { extensions().putStore(StoredValue(id, it.key, it.value)) }
            }
        }
    }
}
