package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.ktor.client.HttpClient
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.completeWith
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

// why: a repo is untrusted until its key is pinned, so a download must not be able to fill memory
internal suspend fun HttpClient.getLimited(url: String, max: Int): ByteArray = getCapped(url, max.toLong()) ?: throw ExtensionRejected("$url is larger than $max bytes")

public data class RepoPreview(val url: String, val index: RepoIndex, val key: KeyCheck)

public fun Repo.fingerprint(): String = fingerprint(decodeKey(publicKey))

/** An extension a repo offers, with the [manifest] its row describes it by. The manifest is not checked against the signature before the install, which reads it again. */
public data class ExtensionOffer(val entry: IndexEntry, val manifest: Manifest)

/** What the official repo offers; [unread] counts the extensions left out because their manifest could not be read or needs another version of the app. */
public data class OfficialOffers(val offers: List<ExtensionOffer>, val unread: Int)

public sealed interface InstallResult {
    public data object Installed : InstallResult

    /**
     * [manifest] asks for [domains], or for the hidden browser when [hiddenBrowser], that nobody approved: on a first install all it has, on an
     * update ([isUpdate]) what the installed version did not have. Installing again with both approved goes ahead.
     */
    public data class NeedsApproval(val manifest: Manifest, val domains: Set<String>, val hiddenBrowser: Boolean, val isUpdate: Boolean) : InstallResult
}

public fun InstalledExtension.parsedManifest(): Manifest {
    decoded[manifest]?.let { return it }
    val read: Manifest = lenientJson.decodeFromString(manifest)
    // why: a manifest text changes only on install and update, so dropping them all now and then costs next to nothing
    if (decoded.size >= DECODED_MAX) decoded.clear()
    return decoded.putIfMissing(manifest, read) ?: read
}

// why: every observer of the installed list decodes every manifest again on each change, most of them on the UI thread (#2251)
private val decoded = concurrentMap<String, Manifest>()

private const val DECODED_MAX = 128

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
    private val dao: ExtensionDao,
    private val writes: StoreWrites,
) : ExtensionStore {
    private val map = initial.associate { it.key to it.value }.toMutableMap()

    override fun get(key: String): String? = map[key]

    override fun set(key: String, value: String?) {
        if (key.length > STORE_KEY_MAX || (value?.length ?: 0) > STORE_VALUE_MAX) throw ExtensionRejected("store entry too large")
        if (value != null && key !in map && map.size >= STORE_KEYS_MAX) throw ExtensionRejected("store has too many keys")
        val total = map.entries.sumOf { (k, v) -> if (k == key) 0 else k.length + v.length } + if (value == null) 0 else key.length + value.length
        if (total > STORE_TOTAL_MAX) throw ExtensionRejected("store is full")
        if (value == null) map.remove(key) else map[key] = value
        writes.trySend { if (value == null) dao.removeStore(extensionId, key) else dao.putStore(StoredValue(extensionId, key, value)) }
    }
}

/**
 * Extension store and WebView session writes, run one at a time in call order on [scope], the background scope; a failed write is logged and
 * the next one runs.
 */
public class StoreWrites(scope: CoroutineScope) {
    // why: a single-thread dispatcher did not order them, since each write suspends inside Room and lets the next one start
    private val channel = Channel<suspend () -> Unit>(Channel.UNLIMITED).also { ch ->
        // why: on the scope's own dispatcher (BackgroundScope's IoDispatcher in the app), so a test graph's Unconfined scope runs a write on its caller as its database does
        scope.launch {
            for (write in ch) {
                // why: a cancelled scope must end the loop, not log each queued write as a failure; an Error from one write is logged too, since one that left would end the loop and every later write with it
                runCatchingContained { write() }.onFailure { CrashReports.error("extension-store", it) }
            }
        }.invokeOnCompletion { ch.close() }
    }

    /** Queues [write] behind the writes already waiting. */
    internal fun trySend(write: suspend () -> Unit) {
        channel.trySend(write)
    }

    /** Runs [write] in its turn behind the writes already waiting and returns its result, failing as it does. It runs to its end even when the caller is cancelled. */
    internal suspend fun <T> inTurn(write: suspend () -> T): T {
        val done = CompletableDeferred<T>()
        channel.send { done.completeWith(runCatchingContained { write() }) }
        return done.await()
    }

    /** Returns once every write queued before the call is in the database. */
    internal suspend fun await() {
        CompletableDeferred<Unit>().also { done -> channel.send { done.complete(Unit) } }.await()
    }
}
