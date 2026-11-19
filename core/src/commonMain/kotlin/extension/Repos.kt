package io.gitlab.marcosfariasdev.tyba.core.extension

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.core.library.currentImagePrefs
import io.gitlab.marcosfariasdev.tyba.core.library.Grant
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Repo
import io.gitlab.marcosfariasdev.tyba.core.library.StoredValue
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import io.ktor.http.takeFrom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

public fun normalizeRepoUrl(input: String): String {
    val s = input.trim()
    val url = runCatching { Url(if ("://" in s) s else "https://$s") }.getOrElse { throw ExtensionRejected("bad repo url") }
    if (url.protocol.name != "https" && url.protocol.name != "http") throw ExtensionRejected("repo url must be http(s)")
    if (url.protocol.name == "http" && url.host !in setOf("localhost", "127.0.0.1")) throw ExtensionRejected("repo url must be https")
    if (url.host.isEmpty()) throw ExtensionRejected("bad repo url")
    val path = url.encodedPath.trimEnd('/')
    return URLBuilder(url).apply {
        parameters.clear()
        fragment = ""
        encodedPath = if (path.endsWith(".json")) path else "$path/index.json"
    }.buildString()
}

public data class RepoPreview(val url: String, val index: RepoIndex, val key: KeyCheck)

public suspend fun Library.previewRepo(input: String): RepoPreview {
    val url = normalizeRepoUrl(input)
    val index = parseIndex(http.get(url).bodyAsText())
    val presented = decodeKey(index.publicKey)
    val pinned = db.extensions().repo(url)?.publicKey?.let(::decodeKey)
    return RepoPreview(url, index, checkRepoKey(pinned, presented))
}

public suspend fun Library.trustRepo(preview: RepoPreview) {
    when (preview.key) {
        KeyCheck.Mismatch -> throw ExtensionRejected("repo key changed; remove and re-add the repo")
        is KeyCheck.FirstUse -> db.extensions().insertRepos(listOf(Repo(preview.url, preview.index.publicKey, clock())))
        KeyCheck.Trusted -> {}
    }
}

public fun Repo.fingerprint(): String = fingerprint(decodeKey(publicKey))

public sealed interface InstallResult {
    public data object Installed : InstallResult
    public data class NeedsApproval(val domains: Set<String>) : InstallResult
}

public suspend fun Library.install(repoUrl: String, entry: IndexEntry, approved: Boolean = false): InstallResult {
    val dao = db.extensions()
    val repo = dao.repo(repoUrl) ?: throw ExtensionRejected("repo not trusted")
    fun resolve(rel: String) = URLBuilder(repoUrl).takeFrom(rel).buildString()
    // why: the signature covers the downloaded bytes, so keep them raw
    val manifestBytes = http.get(resolve(entry.manifest)).readRawBytes()
    val bundleBytes = http.get(resolve(entry.bundle)).readRawBytes()
    val verified = verifyExtension(decodeKey(repo.publicKey), manifestBytes, bundleBytes, entry.signature)
    val m = verified.manifest
    val existing = dao.installed(m.id)
    if (existing != null && existing.repoUrl != repoUrl) throw ExtensionRejected("${m.id} is installed from another repo")
    if (existing != null && semver(m.version) < semver(existing.version)) throw ExtensionRejected("${m.id} ${m.version} is older than the installed ${existing.version}")
    val newDomains = domainsNeedingApproval(existing?.parsedManifest(), m)
    if (newDomains.isNotEmpty() && !approved) return InstallResult.NeedsApproval(newDomains)
    dao.upsertInstalled(
        InstalledExtension(m.id, repoUrl, m.name, m.version, manifestBytes.decodeToString(), verified.code, entry.signature, clock()),
    )
    return InstallResult.Installed
}

// why: grants are keyed by id with no foreign key, so a later unsigned install of the same id must not inherit them
public suspend fun Library.uninstall(id: String): Unit = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        db.extensions().deleteGrantsOf(id)
        db.extensions().deleteInstalled(id)
    }
}

public suspend fun Library.removeRepo(url: String): Unit = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val dao = db.extensions()
        dao.installedFrom(url).forEach { dao.deleteGrantsOf(it.id) }
        dao.deleteRepo(url)
    }
}

public fun InstalledExtension.parsedManifest(): Manifest = lenientJson.decodeFromString(manifest)

public fun normalizeDomain(input: String): String =
    input.trim().lowercase().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        .substringBefore(':').trimEnd('.')

public suspend fun Library.addGrant(extensionId: String, input: String) {
    val ext = db.extensions().installed(extensionId) ?: throw ExtensionRejected("$extensionId is not installed")
    val domain = normalizeDomain(input)
    requireGrantable(ext.parsedManifest(), domain)
    db.extensions().addGrants(listOf(Grant(extensionId, domain)))
}

public suspend fun Library.removeGrant(extensionId: String, domain: String): Unit =
    db.extensions().removeGrant(extensionId, normalizeDomain(domain))

private val writes = Dispatchers.IO.limitedParallelism(1)

internal class DbExtensionStore(
    private val extensionId: String,
    initial: List<StoredValue>,
    private val library: Library,
) : ExtensionStore {
    private val map = initial.associate { it.key to it.value }.toMutableMap()
    private val scope: CoroutineScope get() = library.scope

    override fun get(key: String): String? = map[key]

    override fun set(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
        val dao = library.db.extensions()
        scope.launch(writes) { if (value == null) dao.removeStore(extensionId, key) else dao.putStore(StoredValue(extensionId, key, value)) }
    }
}

public suspend fun Library.openRuntime(extensionId: String, sourceId: String? = null): ExtensionRuntime? {
    val dao = db.extensions()
    val ext = dao.installed(extensionId) ?: return null
    val verified = if (ext.isLocal) {
        parseUnsignedExtension(ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray()).let { VerifiedExtension(it.manifest, ext.code) }
    } else {
        val repo = dao.repo(ext.repoUrl) ?: return null
        verifyExtension(decodeKey(repo.publicKey), ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray(), ext.signature)
    }
    return ExtensionRuntime.load(
        verified,
        RateLimitedHttp(extensionHttp, extensionId, rateLimitOf(extensionId), pacers),
        DbExtensionStore(extensionId, dao.storeOf(extensionId), this),
        if (verified.manifest.userDomains) dao.grantsOf(extensionId) else emptyList(),
        extensionSettings(verified.manifest),
        sourceId = sourceId,
        images = currentImagePrefs(),
    )
}
