package io.gitlab.marcosfariasdev.tyba.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.gitlab.marcosfariasdev.tyba.desktop.player.CHUNK_BYTES
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.ErrorHandler
import org.xml.sax.SAXParseException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

private const val MAX_MANIFEST_BYTES = 1_000_000L
private const val MAX_REDIRECTS = 20
private const val STREAM_BUFFER_BYTES = 64 * 1024
private const val MANIFEST_BUFFER_BYTES = 16 * 1024
private val OPEN_RANGE = Regex("bytes=(\\d+)-")
private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+)")
private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
private val EXCLUDED_RESPONSE_HEADERS = setOf(
    "connection",
    "content-length",
    "keep-alive",
    "location",
    "proxy-authenticate",
    "proxy-authorization",
    "set-cookie",
    "te",
    "trailer",
    "transfer-encoding",
    "upgrade",
)
private val HLS_URI_ATTRIBUTE = Regex("""(?i)(?<![A-Za-z0-9-])(URI\s*=\s*)("[^"]*"|[^,"]*)""")
private val DASH_PLACEHOLDER_BODY = Regex("[A-Za-z0-9_]+(?:%[0-9A-Za-z+-]+)?")
private val DASH_AUTHORITY_SAFE = Regex("^(?i)https?://[^/?#]+/.*$")

/**
 * Opaque loopback HTTP bridge for native desktop clients whose static headers cannot resolve WebView session headers per hop.
 * Each registered resource gets a random route and only those registered URLs are fetched; there is no general proxy path.
 * Redirects are followed inside the bridge with [headersFor] resolved for every hop, and HLS/DASH manifests are rewritten to
 * route their media resources back through the same bridge. A range with no end is asked for in parts of [partBytes] and answered whole.
 */
internal class SessionMediaBridge(
    client: OkHttpClient,
    private val headersFor: (String) -> Map<String, String>,
    private val partBytes: Long = CHUNK_BYTES,
) : AutoCloseable {
    private val http: OkHttpClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private val random = SecureRandom()
    private val closed = AtomicBoolean(false)
    private val executor: ExecutorService = Executors.newFixedThreadPool(8) { task ->
        Thread(task, "tyba-session-media").apply { isDaemon = true }
    }
    private val registryLock = Any()
    private val routes = ConcurrentHashMap<String, Route>()
    private val exactTokens = HashMap<String, String>()
    private val templateTokens = HashMap<String, String>()
    private val activeCalls = ConcurrentHashMap.newKeySet<Call>()
    private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

    /** The bridge's own address. As mpv's `http-proxy` it takes what a playlist names besides these routes, and answers 404 (#1668). */
    val origin: String

    init {
        server.executor = executor
        server.createContext("/") { exchange -> handle(exchange) }
        server.start()
        origin = "http://127.0.0.1:${server.address.port}"
    }

    /** Registers [url] as a media resource and returns its random opaque bridge URL. */
    fun url(url: String): String {
        check(!closed.get()) { "session media bridge is closed" }
        val upstream = requireWebUrl(url)
        return registerExact(upstream)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        activeCalls.forEach { it.cancel() }
        val _ = runCatching { server.stop(0) }
        executor.shutdownNow()
        synchronized(registryLock) {
            routes.clear()
            exactTokens.clear()
            templateTokens.clear()
        }
    }

    private sealed interface Route {
        data class Exact(val upstream: String) : Route
        data class Template(val resource: TemplateResource) : Route
    }

    private class TemplateResource(val tokens: List<TemplatePart>, val pattern: Regex)

    private sealed interface TemplatePart {
        data class Literal(val text: String) : TemplatePart
        data class Placeholder(val raw: String) : TemplatePart
    }

    private fun handle(exchange: HttpExchange) {
        try {
            if (closed.get()) return
            val method = exchange.requestMethod.uppercase(Locale.ROOT)
            if (method != "GET" && method != "HEAD") {
                respondText(exchange, 405, "Method Not Allowed")
                return
            }
            val target = resolveTarget(exchange.requestURI.rawPath ?: "") ?: run {
                respondText(exchange, 404, "Not Found")
                return
            }
            handleUpstream(exchange, method, target)
        } catch (_: IOException) {
            if (!closed.get()) {
                val _ = runCatching { respondText(exchange, 502, "Bad Gateway") }
            }
        } catch (_: Exception) {
            if (!closed.get()) {
                val _ = runCatching { respondText(exchange, 502, "Bad Gateway") }
            }
        } finally {
            exchange.close()
        }
    }

    fun owns(url: String): Boolean = url.startsWith("$origin/") && resolveTarget(url.removePrefix(origin)) != null

    private fun resolveTarget(rawPath: String): String? {
        if (closed.get()) return null
        if (rawPath.startsWith("/r/")) {
            val token = rawPath.substring(3)
            if (token.isEmpty() || '/' in token) return null
            return (routes[token] as? Route.Exact)?.upstream
        }
        if (!rawPath.startsWith("/t/")) return null
        val rest = rawPath.substring(3)
        val slash = rest.indexOf('/')
        if (slash <= 0 || slash >= rest.lastIndex) return null
        val token = rest.substring(0, slash)
        val suffix = rest.substring(slash + 1)
        val template = (routes[token] as? Route.Template)?.resource ?: return null
        val match = template.pattern.matchEntire(suffix) ?: return null
        val captures = match.groupValues.drop(1)
        if (captures.any { it == "." || it == ".." }) return null
        val out = StringBuilder()
        var captureIndex = 0
        for (part in template.tokens) {
            when (part) {
                is TemplatePart.Literal -> out.append(part.text)

                is TemplatePart.Placeholder -> {
                    if (captureIndex >= captures.size) return null
                    out.append(captures[captureIndex++])
                }
            }
        }
        if (captureIndex != captures.size) return null
        val concrete = out.toString()
        val parsed = concrete.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http" && parsed.scheme != "https") return null
        return concrete
    }

    private fun handleUpstream(exchange: HttpExchange, method: String, url: String) {
        val range = requestHeader(exchange, "Range")
        val ifRange = requestHeader(exchange, "If-Range")
        // why: googlevideo.com answers 403 to a range with no end, and an mpv without curl asks for nothing else
        val from = range?.let(OPEN_RANGE::matchEntire)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { method == "GET" && it <= Long.MAX_VALUE - partBytes }
        val delivered = request(method, url, from?.let { "bytes=$it-${it + partBytes - 1}" } ?: range, ifRange) { response, finalUrl ->
            // why: with no size there is no telling where the parts end
            val sized = from == null || response.code != 206 || partOf(response) != null
            if (sized) deliverResponse(exchange, method, response, finalUrl, openRange = from != null)
            sized
        }
        if (!delivered) request(method, url, range, ifRange) { response, finalUrl -> deliverResponse(exchange, method, response, finalUrl, openRange = false) }
    }

    /** The bytes a 206 answer holds, of [size] in all. */
    private class Part(val first: Long, val last: Long, val size: Long)

    private fun partOf(response: Response): Part? {
        val (first, last, size) = response.header("Content-Range")?.let(CONTENT_RANGE::matchEntire)?.destructured ?: return null
        return Part(first.toLongOrNull() ?: return null, last.toLongOrNull() ?: return null, size.toLongOrNull() ?: return null)
    }

    /** Asks for [initialUrl] and what it redirects to, and hands [use] the answer and the address it came from. */
    private fun <T> request(method: String, initialUrl: String, range: String?, ifRange: String?, use: (Response, String) -> T): T {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS + 1) {
            if (closed.get()) throw IOException("session media bridge is closed")
            val hopHeaders = headersFor(currentUrl)
            val request = try {
                Request.Builder().url(currentUrl).method(method, null).apply {
                    hopHeaders.forEach { (name, value) -> header(name, value) }
                    range?.let { header("Range", it) }
                    ifRange?.let { header("If-Range", it) }
                }.build()
            } catch (_: IllegalArgumentException) {
                throw IOException("invalid upstream request")
            }
            val call = http.newCall(request)
            activeCalls += call
            var complete = false
            var response: Response? = null
            try {
                if (closed.get()) throw IOException("session media bridge is closed")
                response = call.execute()
                val next = redirectOf(response)
                if (next == null) return use(response, currentUrl).also { complete = true }
                currentUrl = next
                complete = true
            } finally {
                if (!complete) call.cancel()
                val _ = runCatching { response?.close() }
                activeCalls.remove(call)
            }
        }
        throw IOException("too many redirects")
    }

    /** Where [response] redirects to; null when it is an answer. */
    private fun redirectOf(response: Response): String? {
        val code = response.code
        if (code !in REDIRECT_CODES) {
            if (code in 300..399 && code != 304) throw IOException("unsupported redirect $code")
            return null
        }
        val location = response.header("Location") ?: throw IOException("redirect without location")
        val target = response.request.url.resolve(location) ?: throw IOException("bad redirect location")
        if (target.scheme != "http" && target.scheme != "https") throw IOException("bad redirect scheme")
        return target.toString()
    }

    private fun requestHeader(exchange: HttpExchange, name: String): String? {
        for ((key, values) in exchange.requestHeaders) {
            if (key.equals(name, ignoreCase = true)) return values.firstOrNull()
        }
        return null
    }

    // A redirect can drop both the manifest suffix and its MIME type. Peek without draining a live stream.
    private fun manifestPrefix(response: Response): String {
        val source = response.body.source().peek()
        if (source.request(1) && source.buffer[0].toInt() == -17 && source.request(3) &&
            source.buffer[1].toInt() == -69 && source.buffer[2].toInt() == -65
        ) {
            source.skip(3)
        }
        repeat(4096) {
            if (!source.request(1)) return ""
            when (source.buffer[0].toInt().toChar()) {
                ' ', '\r', '\n', '\t' -> source.skip(1)
                '#' -> return if (source.request(7)) source.readUtf8(7) else ""
                '<' -> return response.peekBody(4096).string().trimStart()
                else -> return ""
            }
        }
        throw IOException("unclassified media prefix")
    }

    private fun deliverResponse(exchange: HttpExchange, method: String, response: Response, finalUrl: String, openRange: Boolean) {
        val contentType = response.header("Content-Type")
        val prefix = if (method == "GET" && response.isSuccessful) manifestPrefix(response) else ""
        val hls = isHls(finalUrl, contentType) || prefix == "#EXTM3U"
        val dash = !hls && (isDash(finalUrl, contentType) || prefix.contains("<MPD") || prefix.contains(":MPD"))
        if (method == "GET" && (hls || dash)) {
            if (response.code != 200 && response.code != 206) throw IOException("unsupported manifest status ${response.code}")
            val encoding = response.header("Content-Encoding")
            if (encoding != null && !encoding.equals("identity", ignoreCase = true)) {
                throw IOException("unsupported manifest encoding")
            }
            val body = readBounded(response, MAX_MANIFEST_BYTES)
            if (response.code == 206 && response.header("Content-Range") != "bytes 0-${body.lastIndex}/${body.size}") {
                throw IOException("partial media manifest")
            }
            if (hls) {
                val text = body.decodeToString()
                val rewritten = rewriteHls(text, finalUrl)
                // why: a route ends in no .m3u8, and by neither name nor type mpv takes the playlist for a list of separate files
                sendRewrittenManifest(exchange, response, rewritten.toByteArray(Charsets.UTF_8), type = HLS_TYPE)
            } else {
                val rewritten = rewriteDash(body, finalUrl)
                sendRewrittenManifest(exchange, response, rewritten.toByteArray(Charsets.UTF_8))
            }
            return
        }
        val part = if (openRange && response.code == 206) partOf(response) else null
        if (part != null && part.last < part.size - 1) streamParts(exchange, response, part, finalUrl) else streamResponse(exchange, method, response)
    }

    /** Answers with [first], which holds [part], and then with the rest of the file at [url], asked for a part at a time. */
    private fun streamParts(exchange: HttpExchange, first: Response, part: Part, url: String) {
        copyResponseHeaders(exchange, first)
        exchange.responseHeaders.set("Content-Range", "bytes ${part.first}-${part.size - 1}/${part.size}")
        exchange.sendResponseHeaders(206, part.size - part.first)
        exchange.responseBody.use { out ->
            copyBody(first, out)
            var last = part.last
            while (last < part.size - 1) {
                val from = last + 1
                last = request("GET", url, "bytes=$from-${minOf(last + partBytes, part.size - 1)}", null) { response, _ ->
                    val next = partOf(response)?.takeIf { response.code == 206 && it.first == from && it.last >= from && it.size == part.size } ?: throw IOException("the media broke off")
                    copyBody(response, out)
                    next.last
                }
            }
        }
    }

    private fun sendRewrittenManifest(exchange: HttpExchange, response: Response, bytes: ByteArray, type: String? = null) {
        copyResponseHeaders(exchange, response)
        type?.let { exchange.responseHeaders.set("Content-Type", it) }
        exchange.responseHeaders.remove("Content-Length")
        exchange.responseHeaders.remove("Content-Encoding")
        exchange.responseHeaders.remove("Content-Range")
        exchange.responseHeaders.remove("Accept-Ranges")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun streamResponse(exchange: HttpExchange, method: String, response: Response) {
        val code = response.code
        copyResponseHeaders(exchange, response)
        if (method == "HEAD" || code == 204 || code == 304 || code in 100..199) {
            val declared = response.header("Content-Length")?.toLongOrNull()
            if (method == "HEAD" && declared != null) exchange.responseHeaders.set("Content-Length", declared.toString())
            exchange.sendResponseHeaders(code, -1)
            return
        }
        val declared = response.header("Content-Length")?.toLongOrNull()?.takeIf { it >= 0 }
        if (declared == 0L) {
            exchange.sendResponseHeaders(code, -1)
            return
        }
        if (declared != null) exchange.sendResponseHeaders(code, declared) else exchange.sendResponseHeaders(code, 0)
        exchange.responseBody.use { copyBody(response, it) }
    }

    private fun copyBody(response: Response, out: OutputStream) {
        val source = response.body.source()
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        while (true) {
            val read = source.read(buffer, 0, buffer.size)
            if (read == -1) break
            if (read > 0) {
                out.write(buffer, 0, read)
                out.flush()
            }
        }
    }

    private fun copyResponseHeaders(exchange: HttpExchange, response: Response) {
        val headers = response.headers
        for (i in 0 until headers.size) {
            val name = headers.name(i)
            if (name.lowercase(Locale.ROOT) in EXCLUDED_RESPONSE_HEADERS) continue
            exchange.responseHeaders.add(name, headers.value(i))
        }
    }

    private fun readBounded(response: Response, maxBytes: Long): ByteArray {
        val declared = response.header("Content-Length")?.toLongOrNull()
        if (declared != null && declared > maxBytes) throw IOException("manifest too large")
        val source = response.body.source()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(MANIFEST_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = source.read(buffer, 0, buffer.size)
            if (read == -1) break
            total += read
            if (total > maxBytes) throw IOException("manifest too large")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun respondText(exchange: HttpExchange, code: Int, message: String) {
        val bytes = message.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "text/plain; charset=utf-8")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun requireWebUrl(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: throw IllegalArgumentException("unsupported media URL")
        if (parsed.scheme != "http" && parsed.scheme != "https") throw IllegalArgumentException("unsupported media URL")
        return url
    }

    private fun registerExact(upstream: String): String {
        check(!closed.get()) { "session media bridge is closed" }
        synchronized(registryLock) {
            exactTokens[upstream]?.let { return "$origin/r/$it" }
            val token = newToken()
            routes[token] = Route.Exact(upstream)
            exactTokens[upstream] = token
            return "$origin/r/$token"
        }
    }

    private fun registerTemplate(tokens: List<TemplatePart>): String {
        check(!closed.get()) { "session media bridge is closed" }
        val key = tokens.joinToString("\u0000") { part ->
            when (part) {
                is TemplatePart.Literal -> "L${part.text}"
                is TemplatePart.Placeholder -> "P${part.raw}"
            }
        }
        synchronized(registryLock) {
            templateTokens[key]?.let { token -> return "$origin/t/$token/${publicTemplateSuffix(tokens)}" }
            val token = newToken()
            val pattern = buildTemplatePattern(tokens)
            routes[token] = Route.Template(TemplateResource(tokens, pattern))
            templateTokens[key] = token
            return "$origin/t/$token/${publicTemplateSuffix(tokens)}"
        }
    }

    private fun publicTemplateSuffix(tokens: List<TemplatePart>): String = buildString {
        for (part in tokens) {
            when (part) {
                is TemplatePart.Literal -> append(encodeLiteral(part.text))
                is TemplatePart.Placeholder -> append('~').append(part.raw).append('~')
            }
        }
    }

    private fun buildTemplatePattern(tokens: List<TemplatePart>): Regex = buildString {
        append('^')
        for (part in tokens) {
            when (part) {
                is TemplatePart.Literal -> append(Regex.escape(encodeLiteral(part.text)))
                is TemplatePart.Placeholder -> append("~([A-Za-z0-9._:+-]+)~")
            }
        }
        append('$')
    }.toRegex()

    private fun encodeLiteral(text: String): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.toByteArray(StandardCharsets.UTF_8))

    private fun newToken(): String = ByteArray(32).also(random::nextBytes).let {
        Base64.getUrlEncoder().withoutPadding().encodeToString(it)
    }

    private fun resolveRouteUrl(base: String, reference: String): String {
        val raw = reference.trim()
        if (raw.isEmpty()) throw IOException("empty media URL")
        val resolved = try {
            URI(base).resolve(raw).toString()
        } catch (_: Exception) {
            throw IOException("bad media URL")
        }
        return requireWebUrl(resolved.substringBefore('#'))
    }

    private fun routeResolvedUrl(base: String, reference: String): String = registerExact(resolveRouteUrl(base, reference))

    private fun isHls(url: String, contentType: String?): Boolean {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (type in HLS_TYPES) return true
        val path = runCatching { URI(url).path }.getOrNull()?.lowercase(Locale.ROOT).orEmpty()
        return path.endsWith(".m3u8") || path.endsWith(".m3u")
    }

    private fun isDash(url: String, contentType: String?): Boolean {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (type in DASH_TYPES) return true
        val path = runCatching { URI(url).path }.getOrNull()?.lowercase(Locale.ROOT).orEmpty()
        return path.endsWith(".mpd")
    }

    private fun rewriteHls(text: String, manifestUrl: String): String {
        val normalized = text.removePrefix("\uFEFF")
        val lines = normalized.split('\n')
        val out = ArrayList<String>(lines.size)
        var sawHeader = false
        for (rawLine in lines) {
            val hasCr = rawLine.endsWith('\r')
            val line = if (hasCr) rawLine.dropLast(1) else rawLine
            val trimmed = line.trim()
            if (!sawHeader && trimmed.isNotEmpty()) {
                if (!trimmed.startsWith("#EXTM3U")) throw IOException("not an HLS manifest")
                sawHeader = true
            }
            val rewritten = when {
                trimmed.isEmpty() -> line

                trimmed.startsWith("#") -> rewriteHlsAttributes(line, manifestUrl)

                else -> {
                    val start = line.indexOf(trimmed)
                    val end = start + trimmed.length
                    line.substring(0, start) + routeResolvedUrl(manifestUrl, trimmed) + line.substring(end)
                }
            }
            out += if (hasCr) "$rewritten\r" else rewritten
        }
        if (!sawHeader) throw IOException("not an HLS manifest")
        return out.joinToString("\n")
    }

    private fun rewriteHlsAttributes(line: String, manifestUrl: String): String = HLS_URI_ATTRIBUTE.replace(line) { match ->
        val prefix = match.groupValues[1]
        val reference = match.groupValues[2].trim().removeSurrounding("\"").trim()
        if (reference.isEmpty()) throw IOException("empty HLS URI")
        prefix + "\"" + routeResolvedUrl(manifestUrl, reference) + "\""
    }

    private fun rewriteDash(bytes: ByteArray, manifestUrl: String): String {
        val doc = parseDashXml(bytes)
        val root = doc.documentElement ?: throw IOException("empty DASH manifest")
        if (localNameOf(root) != "MPD") throw IOException("not a DASH manifest")
        visitDash(root, manifestUrl)
        return serializeDashXml(doc)
    }

    private fun parseDashXml(bytes: ByteArray): Document {
        val ascii = String(bytes, Charsets.ISO_8859_1).uppercase(Locale.ROOT)
        if ("<!DOCTYPE" in ascii || "<!ENTITY" in ascii) throw IOException("unsafe XML")
        val factory = try {
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isValidating = false
                isXIncludeAware = false
                isExpandEntityReferences = false
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
                setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            }
        } catch (_: Exception) {
            throw IOException("unsafe XML configuration")
        }
        val builder = try {
            factory.newDocumentBuilder().apply {
                setErrorHandler(object : ErrorHandler {
                    override fun warning(e: SAXParseException): Unit = throw e

                    override fun error(e: SAXParseException): Unit = throw e

                    override fun fatalError(e: SAXParseException): Unit = throw e
                })
            }
        } catch (_: Exception) {
            throw IOException("unsafe XML parser")
        }
        return try {
            builder.parse(ByteArrayInputStream(bytes))
        } catch (_: Exception) {
            throw IOException("bad DASH XML")
        }
    }

    private fun serializeDashXml(doc: Document): String {
        val transformer = try {
            TransformerFactory.newInstance().apply {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "")
            }.newTransformer().apply {
                setOutputProperty(OutputKeys.ENCODING, "UTF-8")
                setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
            }
        } catch (_: Exception) {
            throw IOException("bad XML serializer")
        }
        val out = ByteArrayOutputStream()
        transformer.transform(DOMSource(doc), StreamResult(out))
        return out.toByteArray().decodeToString()
    }

    private fun visitDash(element: Element, parentBase: String) {
        if (element.namespaceURI == XINCLUDE_NS && localNameOf(element) == "include") throw IOException("unsupported DASH xinclude")
        rejectInheritedDashBase(element)
        val attributes = element.attributes
        for (i in 0 until attributes.length) {
            val attr = attributes.item(i) as? org.w3c.dom.Attr ?: continue
            if (attr.namespaceURI == XLINK_NS && attr.localName == "href" && attr.value.isNotBlank()) {
                throw IOException("unsupported DASH xlink")
            }
        }
        var base = parentBase
        var firstBase = true
        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            when (localNameOf(child)) {
                "BaseURL" -> {
                    val raw = (child.textContent ?: "").trim()
                    if (raw.isEmpty()) throw IOException("empty DASH BaseURL")
                    val resolved = resolveDashUrl(parentBase, raw)
                    child.textContent = registerExact(resolved)
                    if (firstBase) {
                        base = resolved
                        firstBase = false
                    }
                }

                "Location" -> {
                    val raw = (child.textContent ?: "").trim()
                    if (raw.isNotEmpty()) child.textContent = routeResolvedUrl(parentBase, raw)
                }
            }
        }
        rewriteDashAttributes(element, base)
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            if (localNameOf(child) != "BaseURL" && localNameOf(child) != "Location") visitDash(child, base)
        }
    }

    private fun rejectInheritedDashBase(element: Element) {
        if (!hasRelativeDashUrl(element) || hasRepresentationAncestor(element)) return
        val container = nearestDashContainer(element) ?: return
        if (hasNestedBaseUrl(container)) throw IOException("unsupported DASH inherited template base")
    }

    private fun hasRelativeDashUrl(element: Element): Boolean {
        val names = when (localNameOf(element)) {
            "SegmentTemplate" -> listOf("media", "initialization", "index", "bitstreamSwitching")
            "SegmentURL" -> listOf("media", "index")
            "Initialization", "RepresentationIndex" -> listOf("sourceURL")
            else -> return false
        }
        return names.any { name ->
            if (!element.hasAttribute(name)) return@any false
            val value = element.getAttribute(name).trim()
            value.isNotEmpty() && !ABSOLUTE_WEB_URL.containsMatchIn(value)
        }
    }

    private fun hasRepresentationAncestor(element: Element): Boolean {
        var parent = element.parentNode
        while (parent is Element) {
            if (localNameOf(parent) == "Representation") return true
            parent = parent.parentNode
        }
        return false
    }

    private fun nearestDashContainer(element: Element): Element? {
        var parent = element.parentNode
        while (parent is Element) {
            if (localNameOf(parent) in DASH_CONTAINERS) return parent
            parent = parent.parentNode
        }
        return null
    }

    private fun hasNestedBaseUrl(container: Element): Boolean {
        val children = container.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            if (localNameOf(child) == "BaseURL") continue
            if (containsBaseUrl(child)) return true
        }
        return false
    }

    private fun containsBaseUrl(element: Element): Boolean {
        if (localNameOf(element) == "BaseURL") return true
        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            if (containsBaseUrl(child)) return true
        }
        return false
    }

    private fun rewriteDashAttributes(element: Element, base: String) {
        when (localNameOf(element)) {
            "SegmentTemplate" -> {
                rewriteDashTemplateAttribute(element, "media", base)
                rewriteDashTemplateAttribute(element, "initialization", base)
                rewriteDashTemplateAttribute(element, "index", base)
                rewriteDashTemplateAttribute(element, "bitstreamSwitching", base)
            }

            "SegmentURL" -> {
                rewriteDashExactAttribute(element, "media", base)
                rewriteDashExactAttribute(element, "index", base)
            }

            "Initialization", "RepresentationIndex" -> rewriteDashExactAttribute(element, "sourceURL", base)
        }
    }

    private fun rewriteDashExactAttribute(element: Element, name: String, base: String) {
        if (!element.hasAttribute(name)) return
        val raw = element.getAttribute(name).trim()
        if (raw.isEmpty()) throw IOException("empty DASH URL")
        element.setAttribute(name, routeResolvedUrl(base, raw))
    }

    private fun rewriteDashTemplateAttribute(element: Element, name: String, base: String) {
        if (!element.hasAttribute(name)) return
        val raw = element.getAttribute(name).trim()
        if (raw.isEmpty()) throw IOException("empty DASH template")
        val parsed = parseTemplate(raw)
        val placeholders = parsed.filterIsInstance<TemplatePart.Placeholder>()
        if (placeholders.isEmpty()) {
            val literal = buildString { parsed.forEach { if (it is TemplatePart.Literal) append(it.text) } }
            element.setAttribute(name, routeResolvedUrl(base, literal))
            return
        }
        val resolved = resolveDashTemplate(base, parsed)
        element.setAttribute(name, registerTemplate(resolved))
    }

    private fun resolveDashUrl(base: String, reference: String): String {
        val resolved = try {
            URI(base).resolve(reference).toString()
        } catch (_: Exception) {
            throw IOException("bad DASH URL")
        }
        return requireWebUrl(resolved.substringBefore('#'))
    }

    private fun resolveDashTemplate(base: String, parsed: List<TemplatePart>): List<TemplatePart> {
        val nonce = newToken().filter { it.isLetterOrDigit() }.take(16)
        val markerPrefix = "__TYBA$nonce"
        val placeholders = parsed.filterIsInstance<TemplatePart.Placeholder>()
        val masked = buildString {
            var index = 0
            for (part in parsed) {
                when (part) {
                    is TemplatePart.Literal -> append(part.text)
                    is TemplatePart.Placeholder -> append(markerPrefix).append('P').append(index++).append("__")
                }
            }
        }
        val resolvedMasked = try {
            URI(base).resolve(masked).toString()
        } catch (_: Exception) {
            throw IOException("bad DASH template URL")
        }
        val markerPattern = Regex(Regex.escape(markerPrefix) + "P(\\d+)__")
        val resolved = mutableListOf<TemplatePart>()
        var cursor = 0
        while (true) {
            val match = markerPattern.find(resolvedMasked, cursor) ?: break
            appendLiteral(resolved, resolvedMasked.substring(cursor, match.range.first))
            val index = match.groupValues[1].toIntOrNull() ?: throw IOException("bad DASH template")
            if (index !in placeholders.indices) throw IOException("bad DASH template")
            resolved += placeholders[index]
            cursor = match.range.last + 1
        }
        appendLiteral(resolved, resolvedMasked.substring(cursor))
        if (resolved.none { it is TemplatePart.Placeholder }) throw IOException("bad DASH template")
        val firstLiteral = buildString {
            for (part in resolved) {
                val literal = part as? TemplatePart.Literal ?: break
                append(literal.text)
            }
        }
        if (!DASH_AUTHORITY_SAFE.matches(firstLiteral)) throw IOException("DASH template touches authority")
        return resolved
    }

    private fun appendLiteral(parts: MutableList<TemplatePart>, text: String) {
        if (text.isEmpty()) return
        val last = parts.lastOrNull()
        if (last is TemplatePart.Literal) {
            parts[parts.lastIndex] = TemplatePart.Literal(last.text + text)
        } else {
            parts += TemplatePart.Literal(text)
        }
    }

    private fun parseTemplate(raw: String): List<TemplatePart> {
        val parts = mutableListOf<TemplatePart>()
        val literal = StringBuilder()
        var index = 0
        while (index < raw.length) {
            val ch = raw[index]
            if (ch != '$') {
                literal.append(ch)
                index++
                continue
            }
            if (index + 1 < raw.length && raw[index + 1] == '$') {
                literal.append('$')
                index += 2
                continue
            }
            val end = raw.indexOf('$', index + 1)
            if (end > index + 1) {
                val body = raw.substring(index + 1, end)
                if (DASH_PLACEHOLDER_BODY.matches(body)) {
                    if (literal.isNotEmpty()) {
                        parts += TemplatePart.Literal(literal.toString())
                        literal.clear()
                    }
                    parts += TemplatePart.Placeholder(raw.substring(index, end + 1))
                    index = end + 1
                    continue
                }
            }
            literal.append('$')
            index++
        }
        if (literal.isNotEmpty()) parts += TemplatePart.Literal(literal.toString())
        return parts
    }

    private fun localNameOf(element: Element): String = element.localName ?: element.tagName.substringAfter(':')

    private companion object {
        const val HLS_TYPE = "application/vnd.apple.mpegurl"
        val HLS_TYPES = setOf(
            HLS_TYPE,
            "application/x-mpegurl",
            "audio/mpegurl",
            "audio/x-mpegurl",
        )
        val DASH_TYPES = setOf("application/dash+xml")
        val DASH_CONTAINERS = setOf("MPD", "Period", "AdaptationSet", "Representation")
        val ABSOLUTE_WEB_URL = Regex("(?i)^https?://")
        const val XLINK_NS = "http://www.w3.org/1999/xlink"
        const val XINCLUDE_NS = "http://www.w3.org/2001/XInclude"
    }
}
