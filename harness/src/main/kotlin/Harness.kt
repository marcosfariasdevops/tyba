package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEndpoint
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MemoryStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.nextBatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.normalizeServerUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requireLoadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sendFrame
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.signedMessage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.verifyExtension
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.encodeToJsonElement
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.io.File
import java.net.URLEncoder
import java.security.SecureRandom
import kotlin.io.encoding.Base64

internal val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
}

@Serializable
data class Exchange(val request: HttpRequest, val response: HttpResponse)

@Serializable
data class Recording(
    val call: String,
    val args: List<String?>,
    val exchanges: List<Exchange>,
    val output: JsonElement,
    val grants: List<String> = emptyList(),
    val chatBatches: List<List<String>> = emptyList(),
    val chatOutputs: List<JsonElement> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val sourceId: String? = null,
)

class ExtensionDir(val dir: File) {
    val manifestFile = File(dir, "manifest.json")
    val bundleFile = File(dir, "dist/index.js")
    val testsDir = File(dir, "tests")

    fun load(): VerifiedExtension {
        val manifest = json.decodeFromString<Manifest>(manifestFile.readText())
        requireLoadable(manifest)
        return VerifiedExtension(manifest, bundleFile.readText())
    }
}

suspend fun ExtensionRuntime.invoke(call: String, args: List<String?>): JsonElement {
    fun arg(i: Int) = requireNotNull(args.getOrNull(i)) { "$call: argument ${i + 1} is required" }
    return when (call) {
        "search" -> json.encodeToJsonElement(search(arg(0), args.getOrNull(1)))
        "feed" -> json.encodeToJsonElement(feed(args.getOrNull(0), args.getOrNull(1)))
        "feeds" -> json.encodeToJsonElement(feeds())
        "creator" -> json.encodeToJsonElement(creator(arg(0)))
        "uploads" -> json.encodeToJsonElement(uploads(arg(0), args.getOrNull(1)))
        "tabItems" -> json.encodeToJsonElement(tabItems(arg(0), json.decodeFromString<CreatorTab>("\"${arg(1)}\""), args.getOrNull(2)))
        "playlists" -> json.encodeToJsonElement(playlists(arg(0), args.getOrNull(1)))
        "playlist" -> json.encodeToJsonElement(playlist(arg(0), args.getOrNull(1)))
        "resolvePlaylist" -> json.encodeToJsonElement(resolvePlaylist(arg(0)))
        "suggestions" -> json.encodeToJsonElement(suggestions(arg(0)))
        "posts" -> json.encodeToJsonElement(posts(arg(0), args.getOrNull(1)))
        "series" -> json.encodeToJsonElement(series(arg(0)))
        "section" -> json.encodeToJsonElement(section(arg(0), arg(1), args.getOrNull(2)))
        "tagged" -> json.encodeToJsonElement(tagged(arg(0), args.getOrNull(1)))
        "pages" -> json.encodeToJsonElement(pages(arg(0)))
        "book" -> json.encodeToJsonElement(book(arg(0)))
        "progress" -> json.encodeToJsonElement(progress(arg(0)))
        "setProgress" -> setProgress(arg(0), arg(1), arg(2).toDouble(), arg(3).toBooleanStrict()).let { JsonNull }
        "comments" -> json.encodeToJsonElement(comments(arg(0), args.getOrNull(1), args.getOrNull(2)?.let { requireNotNull(CommentSort.of(it)) { "comments: unknown sort $it" } }))
        "detail" -> json.encodeToJsonElement(detail(arg(0)))
        "streams" -> json.encodeToJsonElement(streams(arg(0)))
        "chat" -> json.encodeToJsonElement(chat(arg(0)))
        "timedComments" -> json.encodeToJsonElement(timedComments(arg(0), args.getOrNull(1)?.toDouble() ?: 0.0))
        "segments" -> json.encodeToJsonElement(segments(arg(0), arg(1), arg(2)))
        else -> throw IllegalArgumentException("unknown call: $call")
    }
}

/** [settings] given on the command line, checked against the manifest: an unknown key or a `server` value that does not normalise is an error. Returned unchanged; the runtime normalises (ADR 0121). */
internal fun checkedSettings(m: Manifest, settings: Map<String, String>): Map<String, String> {
    for ((k, v) in settings) {
        val spec = m.settings.firstOrNull { it.key == k } ?: throw IllegalArgumentException("${m.id} declares no setting $k")
        if (spec.type == SETTING_SERVER) normalizeServerUrl(v)
    }
    return settings
}

suspend fun record(
    ext: VerifiedExtension,
    call: String,
    args: List<String?>,
    live: HttpFetcher,
    grants: List<String> = emptyList(),
    settings: Map<String, String> = emptyMap(),
    sourceId: String? = null,
): Recording {
    val exchanges = mutableListOf<Exchange>()
    val tap = HttpFetcher { req -> live.fetchWithoutRedirects(req).also { synchronized(exchanges) { exchanges += Exchange(req, it) } } }
    val output = ExtensionRuntime.load(ext, tap, MemoryStore(), grants, settings, sourceId = sourceId).use { it.invoke(call, args) }
    // why: a secret setting must not land in a file that is committed; replay is given it on the command line (ADR 0121)
    val secrets = settings.filterKeys { k -> ext.manifest.settings.any { it.key == k && it.type == SETTING_SECRET } }
    val kept = settings - secrets.keys
    val savedOutput = json.parseToJsonElement(redact(json.encodeToString(output), secrets))
    return Recording(call, args.map { a -> a?.let { redact(it, secrets) } }, exchanges.map { it.mapText { t -> redact(t, secrets) } }, savedOutput, grants, settings = kept, sourceId = sourceId)
}

private fun placeholder(key: String, form: String = "") = "{{secret:$key$form}}"

/**
 * The ways a secret value can appear in a request: raw, form-encoded (`+` for a space), percent-encoded (`%20`) and as
 * encodeURIComponent writes it (which leaves `! ' ( ) ~` as they are). A derived form (base64, a hash) is not covered (ADR 0121).
 */
private fun encodings(v: String): List<Pair<String, String>> {
    val form = URLEncoder.encode(v, Charsets.UTF_8)
    val uri = form.replace("+", "%20")
    val js = JS_KEPT.entries.fold(uri) { acc, (escaped, kept) -> acc.replace(escaped, kept) }
    return listOf("" to v, ":form" to form, ":uri" to uri, ":js" to js).distinctBy { it.second }
}

private val JS_KEPT = mapOf("%21" to "!", "%27" to "'", "%28" to "(", "%29" to ")", "%7E" to "~")

private fun Exchange.mapText(f: (String) -> String) = Exchange(
    HttpRequest(f(request.url), request.method, request.headers.mapValues { f(it.value) }, request.body?.let(f), request.binary),
    HttpResponse(f(response.url), response.status, response.headers.mapValues { f(it.value) }, f(response.body)),
)

/** Swaps each secret value in [text], in every encoding, for its placeholder. */
private fun redact(text: String, secrets: Map<String, String>): String = secrets.entries.filter { it.value.isNotEmpty() }.fold(text) { t, (k, v) ->
    encodings(v).sortedByDescending { it.second.length }.fold(t) { acc, (tag, form) -> acc.replace(form, placeholder(k, tag)) }
}

private val PLACEHOLDER = Regex("""\{\{secret:[^}]*}}""")

/** Swaps each placeholder in [text] for its value in [values]; a placeholder with no value fails the replay. */
private fun restore(text: String, values: Map<String, String>): String {
    val out = values.entries.fold(text) { t, (k, v) -> encodings(v).fold(t) { acc, (tag, form) -> acc.replace(placeholder(k, tag), form) } }
    PLACEHOLDER.find(out)?.let { throw ReplayFailure("recording needs a value for ${it.value}; pass --setting=${it.value.removePrefix("{{secret:").removeSuffix("}}").substringBefore(':')}=<value>") }
    return out
}

private suspend fun recordChat(
    ext: VerifiedExtension,
    itemId: String,
    live: HttpFetcher,
    grants: List<String>,
    sourceId: String?,
    feed: suspend (ExtensionRuntime, endpoint: ChatEndpoint, add: suspend (List<String>) -> Unit) -> Unit,
): Recording {
    val exchanges = mutableListOf<Exchange>()
    val tap = HttpFetcher { req -> live.fetchWithoutRedirects(req).also { synchronized(exchanges) { exchanges += Exchange(req, it) } } }
    val batches = mutableListOf<List<String>>()
    val outputs = mutableListOf<JsonElement>()
    val output = ExtensionRuntime.load(ext, tap, MemoryStore(), grants, sourceId = sourceId).use { rt ->
        val out = rt.invoke("chat", listOf(itemId))
        val ep = rt.chat(itemId)
        if (ep.unavailable == null) {
            feed(rt, ep) { frames ->
                batches += frames
                outputs += json.encodeToJsonElement(rt.chatParse(frames))
            }
        }
        out
    }
    return Recording("chat", listOf(itemId), exchanges, output, grants, batches, outputs, sourceId = sourceId)
}

suspend fun recordChatFrames(ext: VerifiedExtension, itemId: String, batches: List<List<String>>, live: HttpFetcher, grants: List<String> = emptyList(), sourceId: String? = null): Recording = recordChat(ext, itemId, live, grants, sourceId) { _, _, add -> batches.forEach { add(it) } }

suspend fun recordChatLive(
    ext: VerifiedExtension,
    itemId: String,
    seconds: Int,
    connector: ChatConnector,
    live: HttpFetcher,
    grants: List<String> = emptyList(),
    sourceId: String? = null,
): Recording = recordChat(ext, itemId, live, grants, sourceId) { rt, ep, add ->
    val conn = connector.connect(checkNotNull(ep.url) { "chat endpoint has no url" }, ep.binary)
    try {
        ep.send.forEach { conn.sendFrame(it, ep.binary) }
        withTimeoutOrNull(seconds * 1000L) {
            while (true) {
                val batch = conn.frames.nextBatch() ?: break
                rt.chatParse(batch).reply.forEach { conn.sendFrame(it, ep.binary) }
                add(batch)
            }
        }
    } finally {
        withContext(NonCancellable) { runCatching { conn.close() } }
    }
}

class ReplayFailure(message: String) : Exception(message)

suspend fun replay(ext: VerifiedExtension, rec: Recording, settings: Map<String, String> = emptyMap()) {
    val values = rec.settings + settings
    val unused = rec.exchanges.map { it.mapText { t -> restore(t, values) } }.toMutableList()
    // why: an extension's parallel requests (Promise.all) reach this from several threads at once
    val offline = HttpFetcher { req ->
        val hit = synchronized(unused) {
            unused.firstOrNull { it.request == req }?.also { unused.remove(it) }
        } ?: throw ReplayFailure("unrecorded request: ${req.method} ${req.url}")
        hit.response
    }
    val args = rec.args.map { a -> a?.let { restore(it, values) } }
    val expected = json.parseToJsonElement(restore(json.encodeToString(rec.output), values))
    ExtensionRuntime.load(ext, offline, MemoryStore(), rec.grants, rec.settings + settings, sourceId = rec.sourceId).use { rt ->
        val output = rt.invoke(rec.call, args)
        if (output != expected) {
            throw ReplayFailure("output changed\n--- recorded\n${json.encodeToString(rec.output)}\n--- now\n${json.encodeToString(output)}")
        }
        if (rec.chatBatches.size != rec.chatOutputs.size) {
            throw ReplayFailure("chat recording has ${rec.chatBatches.size} batches but ${rec.chatOutputs.size} outputs")
        }
        rec.chatBatches.forEachIndexed { i, frames ->
            val now = json.encodeToJsonElement(rt.chatParse(frames))
            if (now != rec.chatOutputs[i]) {
                throw ReplayFailure("chat batch ${i + 1} changed\n--- recorded\n${json.encodeToString(rec.chatOutputs[i])}\n--- now\n${json.encodeToString(now)}")
            }
        }
    }
}

fun keygen(): Pair<ByteArray, ByteArray> {
    val secret = ByteArray(Ed25519.SECRET_KEY_SIZE).also { Ed25519.generatePrivateKey(SecureRandom(), it) }
    val public = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(secret, 0, it, 0) }
    return secret to public
}

fun publicKeyOf(secret: ByteArray): ByteArray = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(secret, 0, it, 0) }

fun sign(secret: ByteArray, manifest: ByteArray, bundle: ByteArray): String {
    val msg = signedMessage(manifest, bundle)
    val sig = ByteArray(Ed25519.SIGNATURE_SIZE)
    Ed25519.sign(secret, 0, msg, 0, msg.size, sig, 0)
    return Base64.encode(sig)
}

fun buildIndex(out: File, secret: ByteArray, extensions: List<ExtensionDir>): RepoIndex {
    val public = publicKeyOf(secret)
    val entries = extensions.map { ext ->
        val manifest = ext.manifestFile.readBytes()
        val bundle = ext.bundleFile.readBytes()
        val signature = sign(secret, manifest, bundle)
        val verified = verifyExtension(public, manifest, bundle, signature)
        val id = verified.manifest.id
        File(out, id).mkdirs()
        File(out, "$id/manifest.json").writeBytes(manifest)
        File(out, "$id/index.js").writeBytes(bundle)
        IndexEntry(id, verified.manifest.name, verified.manifest.version, "$id/manifest.json", "$id/index.js", signature)
    }
    return RepoIndex(Base64.encode(public), entries).also { File(out, "index.json").writeText(json.encodeToString(it)) }
}
