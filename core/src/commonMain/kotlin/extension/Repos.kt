package io.gitlab.marcosfariasdev.tyba.core.extension

import io.gitlab.marcosfariasdev.tyba.core.library.currentImagePrefs
import io.gitlab.marcosfariasdev.tyba.core.library.isHeavyLoad
import io.gitlab.marcosfariasdev.tyba.core.library.underHeavyLoad
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Repo
import io.gitlab.marcosfariasdev.tyba.core.library.StoredValue
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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


public fun Repo.fingerprint(): String = fingerprint(decodeKey(publicKey))

public sealed interface InstallResult {
    public data object Installed : InstallResult
    public data class NeedsApproval(val domains: Set<String>) : InstallResult
}



public fun InstalledExtension.parsedManifest(): Manifest = lenientJson.decodeFromString(manifest)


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
    // why: a store's writes are queued fire-and-forget, so wait for them or a new runtime reads stale values
    withContext(writes) {}
    val ext = dao.installed(extensionId) ?: return null
    val verified = if (ext.isLocal) {
        parseUnsignedExtension(ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray()).let { VerifiedExtension(it.manifest, ext.code) }
    } else {
        val repo = dao.repo(ext.repoUrl) ?: return null
        verifyExtension(decodeKey(repo.publicKey), ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray(), ext.signature)
    }
    return ExtensionRuntime.load(
        verified,
        RateLimitedHttp(sourceRelay.fetcher(extensionId, extensionHttp), extensionId, rateLimitOf(extensionId), pacers) { sourceRelay.peerFor(extensionId) },
        DbExtensionStore(extensionId, dao.storeOf(extensionId), this),
        if (verified.manifest.userDomains) dao.grantsOf(extensionId) else emptyList(),
        extensionSettings(verified.manifest),
        sourceId = sourceId,
        images = currentImagePrefs().let { if (isHeavyLoad(extensionId)) it.underHeavyLoad() else it },
    )
}
