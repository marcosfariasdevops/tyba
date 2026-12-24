package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.isProxyAuthFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import okhttp3.Call
import okhttp3.Cookie
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.ByteString.Companion.encodeUtf8
import okio.GzipSource
import okio.buffer
import okio.sink
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_PARTIAL
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

// why: a long video on demand lists thousands of segments, each with a signed address of a kilobyte or two
private const val MAX_MANIFEST_BYTES = 32L * 1024 * 1024
private const val CHUNK_BYTES = 64L * 1024
private const val STALL_SECONDS = 30L
private const val HEAD_MILLIS = 30_000
private const val MAX_LEADING_BLANKS = 4096L
private const val MAX_COOKIES = 300

// why: ffmpeg asks once and skips a segment that fails, so what may pass is tried again here, well within ffmpeg's own stall timeout
private const val TRIES = 3
private const val RETRY_SECONDS = 20L
private const val RETRY_PAUSE_MILLIS = 300L

// why: ffmpeg counts one segment too many when a DASH template gives a duration, and a track may end a little before the others
private const val MAX_SEGMENTS_PAST_THE_END = 2

private val HOP_HEADERS = setOf("connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "proxy-connection", "te", "trailer", "transfer-encoding", "upgrade")

// why: OkHttp names the host itself, and asks for gzip and unpacks it itself when nothing here asks for an encoding
private val DROPPED_FROM_REQUEST = HOP_HEADERS + setOf("host", "accept-encoding")
private val DROPPED_FROM_RESPONSE = HOP_HEADERS + setOf("content-length", "location", "set-cookie", "set-cookie2")
private val OF_THE_BODY_AS_SENT = setOf("content-encoding", "content-range", "accept-ranges")

// why: only these say manifest. An encrypted segment starts with any byte, and one taken for a manifest would lose its place in the file
private val MANIFEST_STARTS = listOf("#EXTM3U", "<?xml", "<MPD").map { it.encodeUtf8() }
private val BLANKS = "\t\n\r \u00EF\u00BB\u00BF".map { it.code.toByte() }
private val RANGE_START = Regex("""^bytes=(\d+)-""")
private val WHOLE_RANGE = Regex("""bytes 0-(\d+)/(\d+)""")

// why: the start of an address in a playlist line, an HLS attribute (it may have no quotes) or an XML element or attribute. The match takes the
// rest of the address too, so that one in its query, which may be signed, stays as it is
private val WEB_ADDRESS = Regex("""(?m)(?<=^|[\s"'>\[]|[:,]URI=)((?i)https?:)?//([^/?#\s"'<>,]+)([^\s"<>]*)""")

private val PLAYLIST_ENTRY = Regex("""(?m)^[ \t]*([^#\s].*)$|[:,]URI="([^"]+)"""")
private val COUNTED_TEMPLATE = Regex("""<SegmentTemplate[^>]*\sduration=""")
private val LAST_NUMBER = Regex("""\d+(?=\D*$)""")

// why: a CR or LF in a header would let a source inject headers of its own
private fun clean(s: String) = s.replace("\r", "").replace("\n", "")

/**
 * The only address ffmpeg and ffprobe reach during one manifest download: an HTTP proxy on 127.0.0.1 that fetches with [client], so
 * through the app's proxy, DNS-over-HTTPS, tunnel or relay. They may open `http` and nothing else and have [address] as their proxy, so
 * they dial no address a manifest names, at any depth (#1668).
 *
 * An `https` address reaches them as `http` with the TLS port written out: [url] turns one, and the bridge does it to redirects and to the
 * text of HLS and DASH manifests, and opens those origins with TLS. An `https` address the text rule misses fails on ffmpeg's protocol
 * list, and one without a scheme (`//host/`) goes out through the bridge as plain `http`.
 *
 * [headersFor] gives the headers of the item for an address; they win over ffmpeg's own. Cookies the servers set stay here, for this
 * download, and go only to the addresses they are for, unless the item has a `Cookie` for the address itself.
 *
 * ffmpeg skips a segment it cannot get and ends well. [lost] tells what did not arrive after [startSaving].
 */
internal class DownloadBridge(client: OkHttpClient, private val headersFor: (String) -> Map<String, String>) : AutoCloseable {
    private val http = client.newBuilder().followRedirects(false).followSslRedirects(false).readTimeout(STALL_SECONDS, TimeUnit.SECONDS)
        // why: first, so the app's own interceptors see every try
        .apply { interceptors().add(0, Interceptor(::askAgain)) }.build()
    private val cookies = DownloadCookies()
    private val arrivals = Arrivals()

    // why: any local program can reach a loopback port, and this one fetches any address
    private val login = "tyba:" + Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(18).also(SecureRandom()::nextBytes))
    private val authorization = "Basic " + Base64.getEncoder().encodeToString(login.toByteArray())
    private val tlsOrigins = ConcurrentHashMap.newKeySet<String>()
    private val calls = ConcurrentHashMap.newKeySet<Call>()
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

    /** The proxy URL with its login, for ffmpeg's environment. */
    val address = "http://$login@127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true, name = "tyba-download-bridge") {
            while (!server.isClosed) runCatching { server.accept() }.onSuccess { thread(isDaemon = true, name = "tyba-download") { serve(it) } }
        }
    }

    /** What this download lost since [startSaving], which leaves a hole in the file; null while nothing is missing. */
    val lost: IOException? get() = arrivals.lost

    /** [url] as ffmpeg gets it. */
    fun url(url: String): String {
        // why: ffmpeg may open tcp, which http runs on, so an item at tcp://host/ would be dialled past the bridge
        if (url.toHttpUrlOrNull() == null) throw IOException("not a web address")
        return withoutTls(url, https = false)
    }

    /** To call between ffprobe, whose failures lose nothing, and ffmpeg. */
    fun startSaving() = arrivals.startSaving()

    override fun close() {
        server.close()
        calls.forEach(Call::cancel)
    }

    /** [text] with the `https` addresses in it as `http`; [https]: it came over TLS itself, so an address without a scheme is one too. */
    private fun withoutTls(text: String, https: Boolean): String = WEB_ADDRESS.replace(text) { found ->
        val (scheme, authority, rest) = found.destructured
        val tls = if (scheme.isEmpty()) https else scheme.equals("https:", ignoreCase = true)
        val target = if (tls) "https://$authority/".toHttpUrlOrNull() else null
        if (target == null) return@replace found.value
        tlsOrigins += target.origin()
        val userInfo = authority.substringBeforeLast('@', "").let { if (it.isEmpty()) "" else "$it@" }
        "http://$userInfo${target.origin()}$rest"
    }

    private fun HttpUrl.origin() = (if (':' in host) "[$host]" else host) + ":$port"

    private fun serve(socket: Socket): Unit = socket.use {
        // why: a body that fails halfway just ends, which ffmpeg takes for the end of the segment, so [arrivals] keeps it
        runCatching {
            socket.soTimeout = HEAD_MILLIS
            val out = socket.sink().buffer()
            val head = readHead(socket.getInputStream().buffered())?.split("\r\n") ?: return
            val headers = head.drop(1).map { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
            val target = head[0].takeIf { it.startsWith("GET ") }?.substringAfter(' ')?.substringBeforeLast(' ')?.toHttpUrlOrNull()
            when {
                headers.none { (name, value) -> name.equals("Proxy-Authorization", ignoreCase = true) && value == authorization } ->
                    out.refuse("407 Proxy Authentication Required", "Proxy-Authenticate: Basic realm=\"tyba\"\r\n${startOf(headers)}")

                target == null || target.isHttps -> out.refuse("403 Forbidden")

                else -> forward(target, headers, out)
            }
        }
    }

    private fun BufferedSink.refuse(status: String, header: String = "") {
        writeUtf8("HTTP/1.1 $status\r\n${header}Content-Length: 0\r\nConnection: close\r\n\r\n").flush()
    }

    // why: ffmpeg takes the start of its range from the answer, and when a 407 names none it gives the segment up instead of sending the password
    private fun startOf(headers: List<Pair<String, String>>): String {
        val range = headers.firstOrNull { (name, _) -> name.equals("Range", ignoreCase = true) }?.second.orEmpty()
        return RANGE_START.find(range)?.let { "Content-Range: bytes ${it.groupValues[1]}-${it.groupValues[1]}\r\n" }.orEmpty()
    }

    private fun forward(target: HttpUrl, headers: List<Pair<String, String>>, out: BufferedSink) {
        val upstream = if (target.origin() in tlsOrigins) target.newBuilder().scheme("https").port(target.port).build() else target
        val sent = Headers.Builder()
        cookies.forAddress(upstream)?.let { sent.addUnsafeNonAscii("Cookie", it) }
        val own = headers.filterNot { (name, _) -> name.lowercase(Locale.ROOT) in setOf("cookie", "cookie2") }
        (own + headersFor(upstream.toString()).toList()).map { clean(it.first) to clean(it.second) }
            .filter { (name, _) -> name.isNotEmpty() && name.lowercase(Locale.ROOT) !in DROPPED_FROM_REQUEST }
            .forEach { (name, value) -> sent.removeAll(name).addUnsafeNonAscii(name, value) }
        if (arrivals.isGivenUp(upstream)) return out.refuse("404 Not Found")
        // why: the file has a hole already, so the rest would only cost traffic
        if (arrivals.lost != null) return out.refuse("502 Bad Gateway")
        val call = http.newCall(Request.Builder().url(upstream).headers(sent.build()).build())
        calls += call
        try {
            // why: close() cancels the calls it finds, so one made after it cancels itself
            if (server.isClosed) call.cancel()
            val response = try {
                call.execute()
            } catch (e: IOException) {
                arrivals.failed(upstream, "could not be reached")
                // why: ffmpeg shows only the status line, so a proxy login that was refused says so there
                return out.refuse(if (e.isProxyAuthFailure()) "502 Proxy Authentication Failed" else "502 Bad Gateway")
            }
            response.use { answer(it, out) }
        } finally {
            calls -= call
        }
    }

    private fun askAgain(chain: Interceptor.Chain): Response {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(RETRY_SECONDS)
        fun mayAsk(tries: Int) = tries < TRIES && System.nanoTime() < end && !chain.call().isCanceled()
        var tries = 1
        while (true) {
            try {
                val response = chain.proceed(chain.request())
                if (response.code < HTTP_INTERNAL_ERROR || !mayAsk(tries)) return response
                response.close()
            } catch (e: IOException) {
                if (e.isProxyAuthFailure() || !mayAsk(tries)) throw e
            }
            Thread.sleep(RETRY_PAUSE_MILLIS * tries++)
        }
    }

    private fun answer(response: Response, out: BufferedSink) {
        val asked = response.request.url
        cookies.keep(asked, response.headers)
        val location = response.header("Location")
        val next = location?.let { asked.resolve(it) }
        if (response.code >= HTTP_BAD_REQUEST || (location != null && next == null)) arrivals.failed(asked, "answered ${response.code}", missing = true) else arrivals.came(asked, next)
        if (location != null && next == null) return out.refuse("502 Bad Gateway")
        val text = try {
            manifest(response)
        } catch (e: IOException) {
            arrivals.failed(asked, "broke off")
            throw e
        }
        text?.let { arrivals.read(asked, it) }
        val manifest = text?.let { Buffer().writeString(withoutTls(it, asked.isHttps), Charsets.ISO_8859_1) }
        val length = manifest?.size ?: response.body.contentLength().takeIf { it >= 0 }
        out.writeUtf8("HTTP/1.1 ${if (manifest != null) HTTP_OK else response.code} ${response.message}\r\n")
        response.headers.forEach { (name, value) ->
            val key = name.lowercase(Locale.ROOT)
            if (key !in DROPPED_FROM_RESPONSE && (manifest == null || key !in OF_THE_BODY_AS_SENT)) out.writeUtf8("$name: $value\r\n")
        }
        next?.let { out.writeUtf8("Location: ${url(it.toString())}\r\n") }
        out.writeUtf8(if (length != null) "Content-Length: $length\r\n" else "Transfer-Encoding: chunked\r\n")
        out.writeUtf8("Connection: close\r\n\r\n")
        copy(manifest ?: response.body.source(), out, chunked = length == null) { arrivals.failed(asked, "broke off") }
    }

    private fun copy(body: BufferedSource, out: BufferedSink, chunked: Boolean, brokeOff: () -> Unit) {
        val piece = Buffer()
        while (true) {
            // why: only a failed read is a loss; ffmpeg closes the connection on a stream it does not take
            val read = try {
                body.read(piece, CHUNK_BYTES)
            } catch (e: IOException) {
                brokeOff()
                throw e
            }
            if (read == -1L) break
            if (chunked) out.writeHexadecimalUnsignedLong(read).writeUtf8("\r\n")
            out.write(piece, read)
            if (chunked) out.writeUtf8("\r\n")
            out.flush()
        }
        if (chunked) out.writeUtf8("0\r\n\r\n")
        out.flush()
    }

    /** The text of the HLS or DASH manifest in [response], or null, with the body untouched, when it is anything else or a part of a file. */
    private fun manifest(response: Response): String? {
        // why: ffmpeg asks for a playlist from byte 0 on, and some servers answer 206 with all of it
        val range = WHOLE_RANGE.matchEntire(response.header("Content-Range").orEmpty())?.destructured
        val whole = response.code == HTTP_OK || (response.code == HTTP_PARTIAL && range?.let { (last, size) -> last.toLongOrNull()?.plus(1) == size.toLongOrNull() } == true)
        if (!whole) return null
        val body = response.body.source()
        fun text(source: BufferedSource) = if (response.header("Content-Encoding").equals("gzip", ignoreCase = true)) GzipSource(source).buffer() else source
        return if (isManifest(text(body.peek()))) readManifest(text(body)) else null
    }

    private fun isManifest(source: BufferedSource): Boolean = try {
        var blanks = 0L
        while (blanks < MAX_LEADING_BLANKS && source.request(blanks + 1) && source.buffer[blanks] in BLANKS) blanks++
        MANIFEST_STARTS.any { source.rangeEquals(blanks, it) }
    } catch (_: IOException) {
        // why: not gzip after all, or a body that broke off, which the copy finds again
        false
    }

    // why: Latin-1 keeps every byte, whatever the manifest's encoding
    private fun readManifest(source: BufferedSource): String {
        if (source.request(MAX_MANIFEST_BYTES + 1)) throw IOException("manifest too large")
        return source.readString(Charsets.ISO_8859_1)
    }
}

/** The cookies the servers of one download set. */
private class DownloadCookies {
    private val kept = mutableListOf<Cookie>()

    @Synchronized fun keep(url: HttpUrl, headers: Headers) = Cookie.parseAll(url, headers).forEach { cookie ->
        val same = kept.filter { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
        // why: as in a browser, an answer that came without TLS neither sets nor replaces a Secure cookie
        if (!url.isHttps && (cookie.secure || same.any { it.secure })) return@forEach
        kept -= same.toSet()
        kept += cookie
        if (kept.size > MAX_COOKIES) kept.removeFirst()
    }

    @Synchronized fun forAddress(url: HttpUrl): String? = kept.filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() }
        .joinToString("; ") { "${it.name}=${it.value}" }.ifEmpty { null }
}

/** What arrived of one download, from the requests ffprobe and then ffmpeg made. */
private class Arrivals {
    private val variants = mutableSetOf<HttpUrl>()
    private val givenUp = mutableSetOf<HttpUrl>()
    private val pastTheEnd = mutableMapOf<String, MutableSet<HttpUrl>>()
    private var counted = false
    private var saving = false

    @get:Synchronized var lost: IOException? = null
        private set

    @Synchronized fun startSaving() {
        saving = true
    }

    /** ffmpeg leaves a variant out when its playlist is missing, so one that ffprobe did not get stays missing and the stream numbers stay the same. */
    @Synchronized fun isGivenUp(url: HttpUrl) = saving && url in givenUp

    @Synchronized fun read(url: HttpUrl, manifest: String) {
        counted = counted || COUNTED_TEMPLATE.containsMatchIn(manifest)
        if ("#EXT-X-STREAM-INF" !in manifest) return
        PLAYLIST_ENTRY.findAll(manifest).forEach { entry -> url.resolve((entry.groupValues[1] + entry.groupValues[2]).trim())?.let(variants::add) }
    }

    @Synchronized fun came(url: HttpUrl, redirect: HttpUrl?) {
        if (redirect != null && url in variants) variants += redirect
        if (saving && url.track() in pastTheEnd) lose(url, "left out a segment")
    }

    /** [missing]: the server answered, and has nothing at [url]. */
    @Synchronized fun failed(url: HttpUrl, why: String, missing: Boolean = false) {
        when {
            !saving -> if (url in variants) givenUp += url
            !missing || !counted || pastTheEnd.getOrPut(url.track(), ::mutableSetOf).apply { add(url) }.size > MAX_SEGMENTS_PAST_THE_END -> lose(url, why)
        }
    }

    private fun lose(url: HttpUrl, why: String) {
        // why: the item keeps the message, and a path or a query may hold a token
        lost = lost ?: IOException("a part of the media did not arrive: ${url.host} $why")
    }

    /** The address without the segment number, the last one in its file name. */
    private fun HttpUrl.track(): String = pathSegments.last().substringBeforeLast('.').let { name -> toString().replace(name, LAST_NUMBER.replace(name, "")) }
}
