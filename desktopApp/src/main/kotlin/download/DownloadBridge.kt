package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import okhttp3.Call
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.GzipSource
import okio.buffer
import okio.sink
import java.io.IOException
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
private const val MAX_LEADING_BLANKS = 4096
private const val BYTE_ORDER_MARK = "\u00EF\u00BB\u00BF"

private val HOP_HEADERS = setOf("connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "proxy-connection", "te", "trailer", "transfer-encoding", "upgrade")

// why: OkHttp names the host itself, and asks for gzip and unpacks it itself when nothing here asks for an encoding
private val DROPPED_FROM_REQUEST = HOP_HEADERS + setOf("host", "accept-encoding")
private val DROPPED_FROM_RESPONSE = HOP_HEADERS + setOf("content-length", "location")
private val OF_THE_BODY_AS_SENT = setOf("content-encoding", "content-range", "accept-ranges")

// why: the start of an address in a playlist line, an attribute (HLS allows a bare URI=) or an XML element; one inside another address's query stays
private val WEB_ADDRESS = Regex("""(?im)(?<=^|[\s"'>\[]|URI=)(https:)?//([^/?#\s"'<>,]+)""")

// why: a CR or LF in a header would let a source inject headers of its own
private fun clean(s: String) = s.replace("\r", "").replace("\n", "")

/**
 * The only address ffmpeg and ffprobe reach during one manifest download: an HTTP proxy on 127.0.0.1 that fetches with [client], so
 * through the app's proxy, DNS-over-HTTPS, tunnel or relay. They may open `http` and nothing else and have [address] as their proxy, so
 * they dial no address a manifest names, at any depth (#1668).
 *
 * An `https` address reaches them as `http` with the TLS port written out: [url] turns one, and the bridge does it to redirects and to the
 * text of HLS and DASH manifests, and opens those origins with TLS. An address the text rule misses fails on ffmpeg's protocol list.
 * [headersFor] gives the headers of the item for an address; they win over ffmpeg's own.
 */
internal class DownloadBridge(client: OkHttpClient, private val headersFor: (String) -> Map<String, String>) : AutoCloseable {
    private val http = client.newBuilder().followRedirects(false).followSslRedirects(false).readTimeout(STALL_SECONDS, TimeUnit.SECONDS).build()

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

    /** [url] as ffmpeg gets it. */
    fun url(url: String): String = withoutTls(url, https = false)

    override fun close() {
        server.close()
        calls.forEach(Call::cancel)
    }

    /** [text] with the `https` addresses in it as `http`; [https]: it came over TLS itself, so an address without a scheme is one too. */
    private fun withoutTls(text: String, https: Boolean): String = WEB_ADDRESS.replace(text) { found ->
        val (scheme, authority) = found.destructured
        val target = if (scheme.isEmpty() && !https) null else "https://$authority/".toHttpUrlOrNull()
        if (target == null) return@replace found.value
        tlsOrigins += target.origin()
        val userInfo = authority.substringBeforeLast('@', "").let { if (it.isEmpty()) "" else "$it@" }
        "http://$userInfo${target.origin()}"
    }

    private fun HttpUrl.origin() = (if (':' in host) "[$host]" else host) + ":$port"

    private fun serve(socket: Socket): Unit = socket.use {
        // why: a body that fails halfway just ends, short of its length or its last chunk, which ffmpeg reports
        runCatching {
            socket.soTimeout = HEAD_MILLIS
            val out = socket.sink().buffer()
            val head = readHead(socket.getInputStream().buffered())?.split("\r\n") ?: return
            val headers = head.drop(1).map { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
            val target = head[0].takeIf { it.startsWith("GET ") }?.substringAfter(' ')?.substringBeforeLast(' ')?.toHttpUrlOrNull()
            when {
                headers.none { (name, value) -> name.equals("Proxy-Authorization", ignoreCase = true) && value == authorization } ->
                    out.refuse("407 Proxy Authentication Required", "Proxy-Authenticate: Basic realm=\"tyba\"\r\n")

                target == null || target.isHttps -> out.refuse("403 Forbidden")

                else -> forward(target, headers, out)
            }
        }
    }

    private fun BufferedSink.refuse(status: String, header: String = "") {
        writeUtf8("HTTP/1.1 $status\r\n${header}Content-Length: 0\r\nConnection: close\r\n\r\n").flush()
    }

    private fun forward(target: HttpUrl, headers: List<Pair<String, String>>, out: BufferedSink) {
        val upstream = if (target.origin() in tlsOrigins) target.newBuilder().scheme("https").port(target.port).build() else target
        val sent = Headers.Builder()
        (headers + headersFor(upstream.toString()).toList()).map { clean(it.first) to clean(it.second) }
            .filter { (name, _) -> name.isNotEmpty() && name.lowercase(Locale.ROOT) !in DROPPED_FROM_REQUEST }
            .forEach { (name, value) -> sent.removeAll(name).addUnsafeNonAscii(name, value) }
        val call = http.newCall(Request.Builder().url(upstream).headers(sent.build()).build())
        calls += call
        try {
            // why: close() cancels the calls it finds, so one made after it cancels itself
            if (server.isClosed) call.cancel()
            val response = try {
                call.execute()
            } catch (_: IOException) {
                return out.refuse("502 Bad Gateway")
            }
            response.use { answer(it, out) }
        } finally {
            calls -= call
        }
    }

    private fun answer(response: Response, out: BufferedSink) {
        val asked = response.request.url
        val location = response.header("Location")
        val next = location?.let { asked.resolve(it) }
        if (location != null && next == null) return out.refuse("502 Bad Gateway")
        val zipped = response.header("Content-Encoding").equals("gzip", ignoreCase = true)
        val source = if (zipped) GzipSource(response.body.source()).buffer() else response.body.source()
        val manifest = if (isManifest(source)) Buffer().writeString(withoutTls(readManifest(source), asked.isHttps), Charsets.ISO_8859_1) else null
        val changed = manifest != null || zipped
        val length = manifest?.size ?: response.body.contentLength().takeIf { it >= 0 && !zipped }
        out.writeUtf8("HTTP/1.1 ${if (changed && response.code == 206) 200 else response.code} ${response.message}\r\n")
        response.headers.forEach { (name, value) ->
            val key = name.lowercase(Locale.ROOT)
            if (key in DROPPED_FROM_RESPONSE || (changed && key in OF_THE_BODY_AS_SENT)) return@forEach
            out.writeUtf8("$name: ${if (key == "set-cookie") insecure(value) else value}\r\n")
        }
        next?.let { out.writeUtf8("Location: ${url(it.toString())}\r\n") }
        out.writeUtf8(if (length != null) "Content-Length: $length\r\n" else "Transfer-Encoding: chunked\r\n")
        out.writeUtf8("Connection: close\r\n\r\n")
        copy(manifest ?: source, out, chunked = length == null)
    }

    private fun copy(body: BufferedSource, out: BufferedSink, chunked: Boolean) {
        val piece = Buffer()
        while (true) {
            val read = body.read(piece, CHUNK_BYTES)
            if (read == -1L) break
            if (chunked) out.writeHexadecimalUnsignedLong(read).writeUtf8("\r\n")
            out.write(piece, read)
            if (chunked) out.writeUtf8("\r\n")
            out.flush()
        }
        if (chunked) out.writeUtf8("0\r\n\r\n")
        out.flush()
    }

    // why: ffmpeg sends a Secure cookie to https addresses only, and it sees none
    private fun insecure(cookie: String) = cookie.split(';').filterNot { it.trim().equals("secure", ignoreCase = true) }.joinToString(";")

    /** Whether [source] starts like an HLS playlist or an XML document, read without taking it. */
    private fun isManifest(source: BufferedSource): Boolean {
        val start = source.peek()
        repeat(MAX_LEADING_BLANKS) {
            if (!start.request(1)) return false
            when (val c = Char(start.readByte().toInt() and 0xFF)) {
                '#' -> return start.request(6) && start.readUtf8(6) == "EXTM3U"
                '<' -> return true
                else -> if (!c.isWhitespace() && c !in BYTE_ORDER_MARK) return false
            }
        }
        return false
    }

    // why: Latin-1 keeps every byte, whatever the manifest's encoding
    private fun readManifest(source: BufferedSource): String {
        if (source.request(MAX_MANIFEST_BYTES + 1)) throw IOException("manifest too large")
        return source.readString(Charsets.ISO_8859_1)
    }
}
