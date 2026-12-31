package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.Arrivals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.withCountedRepeats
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
import okio.ForwardingSource
import okio.GzipSource
import okio.Source
import okio.buffer
import okio.sink
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CLIENT_TIMEOUT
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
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

// why: a server that names a time gets it, as long as the last try and its silence still end before ffmpeg's stall timeout
private const val ASKED_PAUSE_SECONDS = 45L

// why: a playlist may list a thousand segments of a server that is down, and ffprobe asks for each
private const val MAX_FAILED_IN_A_ROW = 3

private const val HTTP_TOO_MANY_REQUESTS = 429
private val MAY_PASS = setOf(HTTP_CLIENT_TIMEOUT, HTTP_TOO_MANY_REQUESTS)

// why: a server that sends the whole file for each part of it makes a download cost its size many times over, and ffmpeg waits for each part
private const val MAX_SKIPPED_BYTES = 256L * 1024 * 1024
private const val SKIP_SECONDS = 60L

private val HOP_HEADERS = setOf("connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "proxy-connection", "te", "trailer", "transfer-encoding", "upgrade")

// why: OkHttp names the host itself, and asks for gzip and unpacks it itself when nothing here asks for an encoding
private val DROPPED_FROM_REQUEST = HOP_HEADERS + setOf("host", "accept-encoding")
private val DROPPED_FROM_RESPONSE = HOP_HEADERS + setOf("content-length", "location", "set-cookie", "set-cookie2")
private val OF_THE_BODY_AS_SENT = setOf("content-encoding", "content-range", "accept-ranges")

// why: only these say manifest. An encrypted segment starts with any byte, and one taken for a manifest would lose its place in the file
private val MANIFEST_STARTS = listOf("#EXTM3U", "<?xml", "<MPD").map { it.encodeUtf8() }
private val BLANKS = "\t\n\r \u00EF\u00BB\u00BF".map { it.code.toByte() }
private val RANGE = Regex("""^bytes=(\d+)-(\d*)""")
private val SENT_RANGE_START = Regex("""^bytes (\d+)-""")
private val WHOLE_RANGE = Regex("""bytes 0-(\d+)/(\d+)""")

// why: the start of an address in a playlist line, an HLS attribute (it may have no quotes) or an XML element or attribute. The match takes the
// rest of the address too, so that one in its query, which may be signed, stays as it is
private val WEB_ADDRESS = Regex("""(?m)(?<=^|[\s"'>\[]|[:,]URI=)((?i)https?:)?//([^/?#\s"'<>,]+)([^\s"<>]*)""")

/** A source whose damaged gzip fails as any other damage does. */
private class SafeSource(source: Source) : ForwardingSource(source) {
    // why: okio throws a NullPointerException on a gzip header with a checksum over an empty extra field
    override fun read(sink: Buffer, byteCount: Long): Long = runCatchingExceptions { super.read(sink, byteCount) }.getOrElse { throw it as? IOException ?: IOException("damaged gzip", it) }
}

/** The next [left] bytes of [source], which fails when it has fewer. */
private class PartSource(source: Source, private var left: Long) : ForwardingSource(source) {
    override fun read(sink: Buffer, byteCount: Long): Long {
        if (left == 0L) return -1
        val read = super.read(sink, minOf(byteCount, left))
        if (read == -1L) throw IOException("the file ended early")
        left -= read
        return read
    }
}

/** A server that has no byte ranges, and a file too long to take a part out of each time. */
private class WholeFileException : IOException("no byte ranges")

/** What ffmpeg gets for an answer: [body], of [length] bytes when that is known, without the headers [without]. */
private class Reply(val status: String, val body: BufferedSource, val length: Long?, val range: String? = null, val without: Set<String> = emptySet())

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
 * ffmpeg skips a segment it cannot get and ends well. [lost] and [finish] tell what did not arrive after [startSaving].
 */
internal class DownloadBridge(client: OkHttpClient, private val headersFor: (String) -> Map<String, String>) : AutoCloseable {
    private val http = client.newBuilder().followRedirects(false).followSslRedirects(false).readTimeout(STALL_SECONDS, TimeUnit.SECONDS)
        // why: first, so the app's own interceptors see every try
        .apply { interceptors().add(0, Interceptor(::askAgain)) }.build()
    private val cookies = DownloadCookies()
    private val arrivals = Arrivals { base, reference -> base.toHttpUrlOrNull()?.resolve(reference)?.toString() }

    // why: any local program can reach a loopback port, and this one fetches any address
    private val login = "tyba:" + Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(18).also(SecureRandom()::nextBytes))
    private val authorization = "Basic " + Base64.getEncoder().encodeToString(login.toByteArray())
    private val tlsOrigins = ConcurrentHashMap.newKeySet<String>()
    private val calls = ConcurrentHashMap.newKeySet<Call>()

    /** How many answers in a row each origin did not give. */
    private val failures = ConcurrentHashMap<String, Int>()
    private val skipped = AtomicLong()
    private val closed = CountDownLatch(1)
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

    /** The proxy URL with its login, for ffmpeg's environment. */
    val address = "http://$login@127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true, name = "tyba-download-bridge") {
            while (!server.isClosed) runCatching { server.accept() }.onSuccess { thread(isDaemon = true, name = "tyba-download") { serve(it) } }
        }
    }

    /** What this download lost since [startSaving], which leaves a hole in the file; null while nothing is known to be missing. */
    val lost: IOException? get() = arrivals.lost

    /** [url] as ffmpeg gets it. */
    fun url(url: String): String {
        // why: ffmpeg may open tcp, which http runs on, so an item at tcp://host/ would be dialled past the bridge
        if (url.toHttpUrlOrNull() == null) throw IOException("not a web address")
        return withoutTls(url, https = false)
    }

    /** To call between ffprobe, whose failures lose nothing, and ffmpeg; [tracksEndApart] when ffmpeg has an input for each track of a DASH manifest. */
    fun startSaving(tracksEndApart: Boolean = false) = arrivals.startSaving(tracksEndApart)

    /** To call once ffmpeg writes, which it does when it has chosen its streams. */
    fun streamsChosen() = arrivals.streamsChosen()

    /** What the file lacks, to call when ffmpeg has ended well. */
    fun finish(): IOException? = arrivals.finish()

    override fun close() {
        closed.countDown()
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
        val _ = runCatching {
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

    private fun rangeOf(headers: List<Pair<String, String>>) = headers.firstOrNull { (name, _) -> name.equals("Range", ignoreCase = true) }?.second?.let(RANGE::find)?.destructured

    // why: ffmpeg takes the start of its range from the answer, and when a 407 names none it gives the segment up instead of sending the password
    private fun startOf(headers: List<Pair<String, String>>): String = rangeOf(headers)?.let { (first) -> "Content-Range: bytes $first-$first\r\n" }.orEmpty()

    private fun forward(target: HttpUrl, headers: List<Pair<String, String>>, out: BufferedSink) {
        val upstream = if (target.origin() in tlsOrigins) target.newBuilder().scheme("https").port(target.port).build() else target
        val sent = Headers.Builder()
        cookies.forAddress(upstream)?.let { sent.addUnsafeNonAscii("Cookie", it) }
        val own = headers.filterNot { (name, _) -> name.lowercase(Locale.ROOT) in setOf("cookie", "cookie2") }
        (own + headersFor(upstream.toString()).toList()).map { clean(it.first) to clean(it.second) }
            .filter { (name, _) -> name.isNotEmpty() && name.lowercase(Locale.ROOT) !in DROPPED_FROM_REQUEST }
            .forEach { (name, value) -> sent.removeAll(name).addUnsafeNonAscii(name, value) }
        if (arrivals.isGivenUp(upstream.toString())) return out.refuse("404 Not Found")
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
                arrivals.failed(upstream.toString(), "could not be reached")
                // why: ffmpeg shows only the status line, so a proxy login that was refused says so there
                return out.refuse(if (e.isProxyAuthFailure()) "502 Proxy Authentication Failed" else "502 Bad Gateway")
            }
            val range = rangeOf(headers)?.let { (first, last) -> first.toLongOrNull()?.let { it to last.toLongOrNull() } }
            response.use { answer(it, range?.first ?: 0, range?.second, out) }
        } finally {
            calls -= call
        }
    }

    private fun askAgain(chain: Interceptor.Chain): Response {
        val began = System.nanoTime()
        val origin = chain.request().url.origin()
        var tries = 1
        while (true) {
            val answer = runCatchingExceptions { chain.proceed(chain.request()) }
            val response = answer.getOrNull()
            if (response != null && response.code < HTTP_INTERNAL_ERROR && response.code !in MAY_PASS) {
                failures -= origin
                return response
            }
            val failure = answer.exceptionOrNull()
            if (chain.call().isCanceled() || (failure != null && (failure !is IOException || failure.isProxyAuthFailure()))) return answer.getOrThrow()
            val asked = response?.let(::askedPause)
            val pause = maxOf(RETRY_PAUSE_MILLIS * tries, asked ?: 0)
            val end = TimeUnit.SECONDS.toMillis(if (asked == null) RETRY_SECONDS else ASKED_PAUSE_SECONDS)
            val mayAsk = tries < TRIES && (failures[origin] ?: 0) < MAX_FAILED_IN_A_ROW
            if (!mayAsk || pause > end - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began)) {
                failures.merge(origin, 1, Int::plus)
                return answer.getOrThrow()
            }
            response?.close()
            if (closed.await(pause, TimeUnit.MILLISECONDS)) throw IOException("the download ended")
            tries++
        }
    }

    /** How long [response] asks to wait, in milliseconds; null when it does not say. */
    private fun askedPause(response: Response): Long? {
        val seconds = response.header("Retry-After")?.trim()?.toLongOrNull()
        if (seconds != null) return TimeUnit.SECONDS.toMillis(seconds)
        return response.headers.getDate("Retry-After")?.let { it.time - System.currentTimeMillis() }
    }

    /** Hands [response] over to ffmpeg, which asked for the bytes from [first] to [last], or to the end. */
    private fun answer(response: Response, first: Long, last: Long?, out: BufferedSink) {
        val asked = response.request.url
        cookies.keep(asked, response.headers)
        val location = response.header("Location")
        val next = location?.let { asked.resolve(it) }
        when {
            response.code >= HTTP_BAD_REQUEST -> arrivals.refused(asked.toString(), response.code)
            location != null && next == null -> arrivals.failed(asked.toString(), "redirects to no address")
            else -> arrivals.came(asked.toString(), next?.toString())
        }
        if (location != null && next == null) return out.refuse("502 Bad Gateway")
        val reply = try {
            replyTo(response, first, last)
        } catch (e: WholeFileException) {
            arrivals.failed(asked.toString(), "sent the whole file for a part of it")
            throw e
        } catch (e: IOException) {
            arrivals.failed(asked.toString(), "broke off")
            throw e
        }
        out.writeUtf8("HTTP/1.1 ${reply.status}\r\n")
        response.headers.forEach { (name, value) -> if (name.lowercase(Locale.ROOT) !in DROPPED_FROM_RESPONSE + reply.without) out.writeUtf8("$name: $value\r\n") }
        reply.range?.let { out.writeUtf8("Content-Range: $it\r\n") }
        next?.let { out.writeUtf8("Location: ${url(it.toString())}\r\n") }
        out.writeUtf8(if (reply.length != null) "Content-Length: ${reply.length}\r\n" else "Transfer-Encoding: chunked\r\n")
        out.writeUtf8("Connection: close\r\n\r\n")
        copy(reply.body, out, chunked = reply.length == null) { arrivals.failed(asked.toString(), "broke off") }
    }

    private fun replyTo(response: Response, first: Long, last: Long?): Reply {
        val asked = response.request.url
        val body = SafeSource(response.body.source()).buffer()
        val length = response.body.contentLength().takeIf { it >= 0 }
        if (first > 0 && response.code == HTTP_OK) {
            // why: a part of a compressed file is no part of what is in it
            if (response.header("Content-Encoding") != null) throw WholeFileException()
            return part(body, first, last, length)
        }
        // why: ffmpeg does not take a part that starts elsewhere
        val start = response.header("Content-Range")?.let(SENT_RANGE_START::find)?.groupValues?.get(1)?.toLongOrNull()
        if (response.code == HTTP_PARTIAL && start != null && start != first) arrivals.failed(asked.toString(), "sent another part")
        val manifest = manifest(response, body) ?: return Reply("${response.code} ${response.message}", body, length)
        arrivals.read(asked.toString(), manifest)
        val text = Buffer().writeString(withoutTls(withCountedRepeats(manifest), asked.isHttps), Charsets.ISO_8859_1)
        return Reply("$HTTP_OK ${response.message}", text, text.size, without = OF_THE_BODY_AS_SENT)
    }

    /** The bytes from [first] to [last] of [file], a whole file of [size] bytes that came though only that part was asked for: ffmpeg does not take it, and skips the segment. */
    private fun part(file: BufferedSource, first: Long, last: Long?, size: Long?): Reply {
        if ((size != null && first >= size) || skipped.addAndGet(first) > MAX_SKIPPED_BYTES) throw WholeFileException()
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(SKIP_SECONDS)
        var left = first
        while (left > 0) {
            if (System.nanoTime() > end) throw WholeFileException()
            val piece = minOf(left, CHUNK_BYTES)
            file.skip(piece)
            left -= piece
        }
        val stop = listOfNotNull(last, size?.minus(1)).minOrNull()
        val length = stop?.let { it + 1 - first }
        // why: ffmpeg reads a size of * as 0
        val range = "bytes $first-${stop ?: ""}${size?.let { "/$it" }.orEmpty()}"
        return Reply("$HTTP_PARTIAL Partial Content", if (length != null) PartSource(file, length).buffer() else file, length, range, OF_THE_BODY_AS_SENT)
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

    /** The text of the HLS or DASH manifest in [body], which [response] came with, or null, with the body untouched, when it is anything else or a part of a file. */
    private fun manifest(response: Response, body: BufferedSource): String? {
        // why: ffmpeg asks for a playlist from byte 0 on, and some servers answer 206 with all of it
        val range = WHOLE_RANGE.matchEntire(response.header("Content-Range").orEmpty())?.destructured
        val whole = response.code == HTTP_OK || (response.code == HTTP_PARTIAL && range?.let { (last, size) -> last.toLongOrNull()?.plus(1) == size.toLongOrNull() } == true)
        if (!whole) return null
        val isGzip = response.header("Content-Encoding").equals("gzip", ignoreCase = true)
        fun text(source: BufferedSource) = if (isGzip) SafeSource(GzipSource(source)).buffer() else source
        return if (isManifest(text(body.peek())) { if (isGzip) arrivals.failed(response.request.url.toString(), "sent broken or damaged gzip") }) readManifest(text(body)) else null
    }

    private fun isManifest(source: BufferedSource, damaged: () -> Unit): Boolean = try {
        var blanks = 0L
        while (blanks < MAX_LEADING_BLANKS && source.request(blanks + 1) && source.buffer[blanks] in BLANKS) blanks++
        MANIFEST_STARTS.any { source.rangeEquals(blanks, it) }
    } catch (_: IOException) {
        // why: a body that broke off, which the copy finds again, or gzip that ffmpeg cannot read either and takes for an empty segment
        damaged()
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
