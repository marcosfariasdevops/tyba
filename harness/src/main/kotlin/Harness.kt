package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewBackend
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEndpoint
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MemoryStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MemoryWebViewSessionStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.QuickJsRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.nextBatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.normalizeServerUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requireLoadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sendFrame
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.signedMessage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.verifyExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.widestAudience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.encodeToJsonElement
import okio.Path
import okio.Path.Companion.toOkioPath
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.io.File
import java.net.URLEncoder
import java.security.SecureRandom
import kotlin.io.encoding.Base64
import kotlin.io.path.createTempDirectory

internal val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
}

@Serializable
data class Exchange(val request: HttpRequest, val response: HttpResponse)

@Serializable
data class WebViewExchange(val request: WebViewRequest, val outcome: WebViewLoadOutcome)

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
    val webViewExchanges: List<WebViewExchange> = emptyList(),
    val cookies: List<WebViewCookie> = emptyList(),
    val userAgent: String? = null,
    // why: the cookies a web engine brings back carry the date they end, so a replay runs at the time of the recording
    val recordedAtMillis: Long? = null,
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

suspend fun QuickJsRuntime.invoke(call: String, args: List<String?>): JsonElement {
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
        "resolveUrl" -> json.encodeToJsonElement(resolveUrl(arg(0)))
        "segments" -> json.encodeToJsonElement(segments(arg(0), arg(1), arg(2)))
        else -> throw IllegalArgumentException("unknown call: $call")
    }
}

// why: the harness runs without the app's Koin graph, so its fetches, chat sockets and WebView proxies share one network of its own,
// on the default settings
internal val harnessNetwork: AppNetwork by lazy { AppNetwork(OkHttpNetworkEngine) }
private val harnessWebViewProxies: WebViewProxies by lazy { WebViewProxies(harnessNetwork, SocketLoopbackProxies(harnessNetwork)) }

/** [settings] given on the command line, checked against the manifest: an unknown key or a `server` value that does not normalise is an error. Returned unchanged; the runtime normalises (ADR 0003). */
internal fun checkedSettings(m: Manifest, settings: Map<String, String>): Map<String, String> {
    for ((k, v) in settings) {
        val spec = m.settings.firstOrNull { it.key == k } ?: throw IllegalArgumentException("${m.id} declares no setting $k")
        if (spec.type == SETTING_SERVER) normalizeServerUrl(v)
    }
    return settings
}

/** The engine of the desktop this runs on, with the app's allowlist, proxy and cookie rules; what it keeps on the disk goes with the recording. */
internal fun systemWebView(): WebViewBackend = DesktopWebViewBackend { System.err.println("webview: $it") }

suspend fun record(
    ext: VerifiedExtension,
    call: String,
    args: List<String?>,
    live: HttpFetcher,
    grants: List<String> = emptyList(),
    settings: Map<String, String> = emptyMap(),
    sourceId: String? = null,
    webView: WebViewBackend? = null,
    cookies: List<WebViewCookie> = emptyList(),
    userAgent: String? = null,
): Recording {
    val run = LiveRun(ext, live, webView, cookies, userAgent)
    val output = run.use(grants, settings, sourceId) { rt -> rt.invoke(call, args) }
    val secrets = settings.filterKeys { k -> ext.manifest.settings.any { it.key == k && it.type == SETTING_SECRET } }
    return run.recording(call, args, output, secrets).copy(grants = grants, settings = settings - secrets.keys, sourceId = sourceId)
}

/** One live run of [ext]: what it fetched and which pages it loaded, and the recording of it without the secrets. */
private class LiveRun(
    private val ext: VerifiedExtension,
    private val live: HttpFetcher,
    private val webView: WebViewBackend?,
    private val cookies: List<WebViewCookie> = emptyList(),
    private val userAgent: String? = null,
) {
    private val exchanges = mutableListOf<Exchange>()
    private val webViewExchanges = mutableListOf<WebViewExchange>()
    private val session = MemoryWebViewSessionStore(cookies, userAgent)
    private val recordedAt = System.currentTimeMillis().takeIf { Capability.WEBVIEW in ext.manifest.capabilities }

    suspend fun <T> use(grants: List<String>, settings: Map<String, String>, sourceId: String?, block: suspend (QuickJsRuntime) -> T): T {
        val tap = HttpFetcher { req -> live.fetchWithoutRedirects(req).also { synchronized(exchanges) { exchanges += Exchange(req, it) } } }
        val pages = webView?.let { TapWebView(it, "tyba-harness.${ext.manifest.id}") { request, outcome -> synchronized(webViewExchanges) { webViewExchanges += WebViewExchange(request, outcome) } } }
        try {
            return ExtensionRuntime.load(
                ext,
                tap,
                MemoryStore(),
                grants,
                settings,
                sourceId = sourceId,
                webView = pages,
                webViewSession = session,
                webViewProxies = harnessWebViewProxies,
            ).use { block(it) }
        } finally {
            withContext(NonCancellable) { pages?.clear() }
        }
    }

    // why: a secret setting must not land in a file that is committed; replay is given it on the command line (ADR 0003)
    fun recording(call: String, args: List<String?>, output: JsonElement, secrets: Map<String, String> = emptyMap(), chatBatches: List<List<String>> = emptyList(), chatOutputs: List<JsonElement> = emptyList()): Recording {
        val signedIn = sessionValues(args)
        fun hide(text: String) = hideCookies(redact(text, secrets), signedIn)
        fun hide(value: JsonElement) = json.parseToJsonElement(hide(json.encodeToString(value)))
        return Recording(
            call = call,
            args = args.map { a -> a?.let(::hide) },
            exchanges = exchanges.map { it.mapText(::hide) },
            output = hide(output),
            chatBatches = chatBatches.map { it.map(::hide) },
            chatOutputs = chatOutputs.map(::hide),
            webViewExchanges = webViewExchanges.map { it.mapText(::hide) },
            cookies = cookies.map { it.copy(value = hide(it.value)) },
            userAgent = userAgent?.let(::hide),
            recordedAtMillis = recordedAt,
        )
    }

    // why: the given cookies are a person's signed-in session, and so is every value the server replaces them with on the way. A web engine
    // comes back with cookies of any name and with the credentials the page itself sent, so all of those count too
    private fun sessionValues(args: List<String?>): List<String> {
        val seen = webViewExchanges.flatMap { it.outcome.result.intercepted }.flatMap { it.headers.entries }
        val seenCookies = seen.filter { it.key.equals("Cookie", ignoreCase = true) }.flatMap { it.value.split(';') }
        val engineCookies = webViewExchanges.flatMap { it.outcome.cookies }
        val given = cookies.map { it.name }.toSet()
        val named = given + engineCookies.map { it.name } + seenCookies.map { it.substringBefore('=').trim() }

        val carried = exchanges.flatMap { e -> e.response.setCookies.map { it.substringBefore(';') } + e.request.headers.filterKeys { it.equals("Cookie", ignoreCase = true) }.values.flatMap { it.split(';') } } + seenCookies
        val fromHttp = carried.filter { it.substringBefore('=').trim() in named }.map { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }
        val fromJars = (cookies + session.snapshot().cookies + engineCookies).filter { it.name in named }.map { it.name to it.value }
        val authorizations = seen.filter { it.key.equals("Authorization", ignoreCase = true) }.map { "" to it.value.substringAfter(' ').trim() }

        // why: a word the published extension or the call itself holds is no secret, and hiding it would change what the replay asks for
        val public = (args.filterNotNull() + ext.code + json.encodeToString(ext.manifest)).joinToString("\n")
        return (fromJars + fromHttp + authorizations).filter { (name, value) -> name in given || value !in public }.map { it.second }.distinct()
    }
}

/**
 * [engine] with every load handed to [onLoad]. It works in a private folder that [clear] deletes, since a signed-in session must not stay on the
 * disk, and under [id] in place of the extension's own, so it never touches what the app keeps for the same extension.
 */
private class TapWebView(private val engine: WebViewBackend, private val id: String, private val onLoad: (WebViewRequest, WebViewLoadOutcome) -> Unit) : WebViewBackend {
    private val folder = lazy { createTempDirectory("tyba-harness-webview") }

    // why: an interrupted recording (Ctrl+C) ends without its finally blocks
    private val onExit = Thread { runBlocking { deleteSession() } }.also(Runtime.getRuntime()::addShutdownHook)

    // why: the runtime would refuse a load without naming the engine, which the engine's own refusal does
    override val available: Boolean get() = true

    override suspend fun loadHeadless(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        request: WebViewRequest,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewLoadOutcome = engine.loadHeadless(policy.copy(extensionId = id), proxy, request, cookies, folder.value.toOkioPath()).also { onLoad(request, it) }

    override suspend fun openInteractive(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        url: String,
        title: String,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewSessionSnapshot = throw ExtensionRejected("the harness opens no sign-in window; pass the session with --cookies")

    override suspend fun clearStorage(extensionId: String, storageDir: Path) = engine.clearStorage(extensionId, storageDir)

    suspend fun clear() {
        deleteSession()
        Runtime.getRuntime().removeShutdownHook(onExit)
    }

    private suspend fun deleteSession() {
        if (!folder.isInitialized()) return
        // why: an engine that does not stop cleanly must not lose the recording, nor keep the folder from going
        runCatchingContained { engine.clearStorage(id, folder.value.toOkioPath()) }
        folder.value.toFile().deleteRecursively()
    }
}

private fun placeholder(key: String, form: String = "") = "{{secret:$key$form}}"

/**
 * The ways a secret value can appear in a request: raw, form-encoded (`+` for a space), percent-encoded (`%20`) and as
 * encodeURIComponent writes it (which leaves `! ' ( ) ~` as they are). A derived form (base64, a hash) is not covered (ADR 0003).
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
    HttpResponse(f(response.url), response.status, response.headers.mapValues { f(it.value) }, f(response.body), response.setCookies.map(f)),
)

// why: copies, so that a field the API adds is kept in recordings without a change here
private fun WebViewExchange.mapText(f: (String) -> String) = WebViewExchange(
    request = request.copy(
        url = f(request.url),
        headers = request.headers.mapValues { f(it.value) },
        waitForSelector = request.waitForSelector?.let(f),
        script = request.script?.let(f),
        initScript = request.initScript?.let(f),
        intercept = request.intercept.map(f),
    ),
    outcome = WebViewLoadOutcome(
        result = outcome.result.copy(
            url = f(outcome.result.url),
            html = f(outcome.result.html),
            scriptResult = outcome.result.scriptResult?.let(f),
            scriptError = outcome.result.scriptError?.let(f),
            intercepted = outcome.result.intercepted.map {
                it.copy(
                    url = f(it.url),
                    headers = it.headers.mapValues { h -> f(h.value) },
                    responseBody = it.responseBody?.let(f),
                    responseHeaders = it.responseHeaders.mapValues { h -> f(h.value) },
                )
            },
            userAgent = outcome.result.userAgent?.let(f),
        ),
        cookies = outcome.cookies.map { it.copy(value = f(it.value)) },
        userAgent = outcome.userAgent?.let(f),
    ),
)

/** Swaps each secret value in [text], in every encoding, for its placeholder. */
private fun redact(text: String, secrets: Map<String, String>): String = secrets.entries.filter { it.value.isNotEmpty() }.fold(text) { t, (k, v) ->
    encodings(v).sortedByDescending { it.second.length }.fold(t) { acc, (tag, form) -> acc.replace(form, placeholder(k, tag)) }
}

// why: a shorter value is no token, and replacing it everywhere would mangle the recording
private const val MIN_HIDDEN_COOKIE_CHARS = 6

// why: the placeholder is of characters no URL encoding touches, so a replay that encodes it still finds the recorded request

/** Swaps each cookie value in [text] for a placeholder, which replay keeps as the value, so it needs none of them. */
private fun hideCookies(text: String, values: List<String>): String = values.withIndex()
    .filter { it.value.length >= MIN_HIDDEN_COOKIE_CHARS }
    .sortedByDescending { it.value.length }
    .fold(text) { t, (i, value) -> encodings(value).fold(t) { acc, (_, form) -> acc.replace(form, "tyba-cookie-$i") } }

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
    webView: WebViewBackend?,
    feed: suspend (QuickJsRuntime, endpoint: ChatEndpoint, add: suspend (List<String>) -> Unit) -> Unit,
): Recording {
    val run = LiveRun(ext, live, webView)
    val batches = mutableListOf<List<String>>()
    val outputs = mutableListOf<JsonElement>()
    val output = run.use(grants, emptyMap(), sourceId) { rt ->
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
    return run.recording("chat", listOf(itemId), output, chatBatches = batches, chatOutputs = outputs).copy(grants = grants, sourceId = sourceId)
}

suspend fun recordChatFrames(ext: VerifiedExtension, itemId: String, batches: List<List<String>>, live: HttpFetcher, grants: List<String> = emptyList(), sourceId: String? = null, webView: WebViewBackend? = null): Recording = recordChat(ext, itemId, live, grants, sourceId, webView) { _, _, add -> batches.forEach { add(it) } }

suspend fun recordChatLive(
    ext: VerifiedExtension,
    itemId: String,
    seconds: Int,
    connector: ChatConnector,
    live: HttpFetcher,
    grants: List<String> = emptyList(),
    sourceId: String? = null,
    webView: WebViewBackend? = null,
): Recording = recordChat(ext, itemId, live, grants, sourceId, webView) { rt, ep, add ->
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
        withContext(NonCancellable) { runCatchingContained { conn.close() } }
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
    val unusedWebView = rec.webViewExchanges.map { it.mapText { t -> restore(t, values) } }.toMutableList()
    val offlineWebView = object : WebViewBackend {
        override suspend fun loadHeadless(
            policy: WebViewPolicy,
            proxy: WebViewProxy,
            request: WebViewRequest,
            cookies: List<WebViewCookie>,
            storageDir: Path,
        ): WebViewLoadOutcome {
            val hit = synchronized(unusedWebView) {
                unusedWebView.firstOrNull { it.request == request }?.also { unusedWebView.remove(it) }
            } ?: throw ReplayFailure("unrecorded webview load: ${request.url}")
            return hit.outcome
        }

        override suspend fun openInteractive(
            policy: WebViewPolicy,
            proxy: WebViewProxy,
            url: String,
            title: String,
            cookies: List<WebViewCookie>,
            storageDir: Path,
        ): WebViewSessionSnapshot = throw ReplayFailure("interactive webview cannot replay offline")

        override suspend fun clearStorage(extensionId: String, storageDir: Path) {}
    }
    val initialCookies = rec.cookies.map { it.copy(value = restore(it.value, values)) }
    val initialUa = rec.userAgent?.let { restore(it, values) }
    val session = MemoryWebViewSessionStore(initialCookies, initialUa)
    ExtensionRuntime.load(
        ext,
        offline,
        MemoryStore(),
        rec.grants,
        rec.settings + settings,
        sourceId = rec.sourceId,
        webView = offlineWebView,
        webViewSession = session,
        clock = { rec.recordedAtMillis ?: System.currentTimeMillis() },
        webViewProxies = harnessWebViewProxies,
    ).use { rt ->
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
        val verifiedManifest = verifyExtension(public, manifest, bundle, signature).manifest
        val id = verifiedManifest.id
        File(out, id).mkdirs()
        File(out, "$id/manifest.json").writeBytes(manifest)
        File(out, "$id/index.js").writeBytes(bundle)
        val audience = verifiedManifest.widestAudience()
        IndexEntry(id, verifiedManifest.name, verifiedManifest.version, "$id/manifest.json", "$id/index.js", signature, audience = audience)
    }
    return RepoIndex(Base64.encode(public), entries).also { File(out, "index.json").writeText(json.encodeToString(it)) }
}
