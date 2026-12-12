package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.currentImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.isHeavyLoad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.underHeavyLoad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.ktor.client.HttpClient
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first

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

private const val INDEX_MAX_BYTES = 1024 * 1024

// why: a repo is untrusted until its key is pinned, so a download must not be able to fill memory
internal suspend fun HttpClient.getLimited(url: String, max: Int): ByteArray = getCapped(url, max.toLong()) ?: throw ExtensionRejected("$url is larger than $max bytes")

public data class RepoPreview(val url: String, val index: RepoIndex, val key: KeyCheck)

public suspend fun Library.previewRepo(input: String): RepoPreview {
    val url = normalizeRepoUrl(input)
    val index = parseIndex(http.getLimited(url, INDEX_MAX_BYTES).decodeToString())
    val presented = decodeKey(index.publicKey)
    // why: ADR 0004: the official repo's key ships with the app, so it never asks for trust on first use
    val pinned = (db.extensions().repo(url)?.publicKey ?: OFFICIAL_REPO_KEY.takeIf { url == OFFICIAL_REPO_URL })?.let(::decodeKey)
    return RepoPreview(url, index, checkRepoKey(pinned, presented))
}

public fun Repo.fingerprint(): String = fingerprint(decodeKey(publicKey))

public sealed interface InstallResult {
    public data object Installed : InstallResult
    public data class NeedsApproval(val domains: Set<String>) : InstallResult
}

public fun InstalledExtension.parsedManifest(): Manifest = lenientJson.decodeFromString(manifest)

// why: an extension installed under API 1.x keeps a manifest without `audience` until it is updated; callers that only ask what it offers treat it as offering nothing

/** The stored manifest, or null when it no longer decodes. */
public fun InstalledExtension.manifestOrNull(): Manifest? = runCatching { parsedManifest() }.getOrNull()

/** An installed extension that this app no longer loads (its manifest fails [requireLoadable] or its signature check); [reason] says why. */
public class ExtensionUnloadable(public val extensionId: String, public val reason: String, cause: Throwable? = null) : ExtensionRejected("$extensionId cannot load: $reason", cause)

/** Why this app would refuse to load the installed extension's manifest, or null when it loads. The signature is checked only on open. */
public fun InstalledExtension.loadRejection(): String? = try {
    requireApiOf(manifest)
    requireLoadable(runCatching { parsedManifest() }.getOrElse { throw ExtensionRejected("bad manifest: ${it.message}") })
    null
} catch (e: ExtensionRejected) {
    e.errorText()
}

private const val STORE_KEY_MAX = 256
private const val STORE_VALUE_MAX = 1024 * 1024
private const val STORE_KEYS_MAX = 1000
private const val STORE_TOTAL_MAX = 8 * 1024 * 1024

internal class DbExtensionStore(
    private val extensionId: String,
    initial: List<StoredValue>,
    private val library: Library,
) : ExtensionStore {
    private val map = initial.associate { it.key to it.value }.toMutableMap()

    override fun get(key: String): String? = map[key]

    override fun set(key: String, value: String?) {
        if (key.length > STORE_KEY_MAX || (value?.length ?: 0) > STORE_VALUE_MAX) throw ExtensionRejected("store entry too large")
        if (value != null && key !in map && map.size >= STORE_KEYS_MAX) throw ExtensionRejected("store has too many keys")
        val total = map.entries.sumOf { (k, v) -> if (k == key) 0 else k.length + v.length } + if (value == null) 0 else key.length + value.length
        if (total > STORE_TOTAL_MAX) throw ExtensionRejected("store is full")
        if (value == null) map.remove(key) else map[key] = value
        val dao = library.db.extensions()
        library.storeWrites.trySend { if (value == null) dao.removeStore(extensionId, key) else dao.putStore(StoredValue(extensionId, key, value)) }
    }
}

/** Returns once every store write queued before the call is in the database. */
internal suspend fun Library.awaitStoreWrites() {
    CompletableDeferred<Unit>().also { done -> storeWrites.send { done.complete(Unit) } }.await()
}

public suspend fun Library.openRuntime(extensionId: String, sourceId: String? = null): ExtensionRuntime? {
    val dao = db.extensions()
    // why: a store's writes are fire-and-forget, so wait for them or a new runtime reads stale values
    awaitStoreWrites()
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
            prefValue(webViewCookiesPref(extensionId)),
            prefValue(webViewUserAgentPref(extensionId)),
            this,
        )
    } else {
        null
    }
    return ExtensionRuntime.load(
        verified,
        RateLimitedHttp(sourceRelay.fetcher(extensionId, extensionHttp), extensionId, rateLimitOf(extensionId), pacers) { sourceRelay.peerFor(extensionId) },
        DbExtensionStore(extensionId, dao.storeOf(extensionId), this),
        if (verified.manifest.userDomains) dao.grantsOf(extensionId) else emptyList(),
        extensionSettings(verified.manifest),
        sourceId = sourceId,
        images = currentImagePrefs().let { if (isHeavyLoad(extensionId)) it.underHeavyLoad() else it },
        contentLanguage = contentLanguageFor(titlesLanguagePick(prefValue(sourceTitlesLanguagePref(extensionId)), prefValue(TitlesLanguagePref)), java.util.Locale.getDefault().toLanguageTag()),
        filter = ContentFilter(
            maxRating = prefValue(MaxContentRatingPref),
            audience = verified.manifest.audienceOf(sourceId ?: verified.manifest.defaultSource()),
            readingLanguages = readingLanguagesFor(prefValue(ReadingLanguagesPref), java.util.Locale.getDefault().toLanguageTag()),
        ),
        webView = webView,
        webViewSession = webViewSession,
        webViewStorageDir = webViewStorageDir(extensionId),
        clock = clock,
    )
}
