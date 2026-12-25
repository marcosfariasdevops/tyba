package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.Arrivals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Connection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConnectionUpstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readOrThrow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.writeHead
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.IOException

private const val PLAIN_PORT = 80
private val REDIRECTS = 300..399
private const val BYTE = 0xff
private const val HEX = 16
private const val CHUNK_BYTES = 16 * 1024

/** How much of a body is looked at to tell a manifest from media. */
private const val START_BYTES = 4096

// why: a long video on demand lists thousands of segments, each with a signed address of a kilobyte or two
private const val MAX_MANIFEST_BYTES = 32L * 1024 * 1024

// why: Ktor on NSURLSession holds what the player has not read yet in memory. Requests are bounded, so only a server that ignores that
// can send a whole film at once, which would end the app
private const val MAX_WHOLE_BYTES = 256L * 1024 * 1024

private val HOP_HEADERS = setOf("connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "proxy-connection", "te", "trailer", "transfer-encoding", "upgrade")
private val DROPPED_FROM_REQUEST = HOP_HEADERS + setOf("host", "accept-encoding")
private val DROPPED_FROM_ANSWER = HOP_HEADERS + setOf("content-length", "location", "set-cookie")
private val OF_THE_BODY_AS_SENT = setOf("accept-ranges", "content-range")

// why: a date of a cookie holds a comma too, with no name and = after it
private val NEXT_COOKIE = Regex(""",(?=\s*[^;,=\s]+=)""")
private val WHOLE_RANGE = Regex("""bytes 0-(\d+)/(\d+)""")

private class PipedConnection(override val input: ByteChannel, override val output: ByteChannel, private val work: CoroutineScope) : Connection {
    override fun close() {
        work.coroutineContext.job.cancel()
        input.cancel(null)
        output.cancel(null)
    }
}

/**
 * The far end of mpv's loopback proxy: every request that comes in goes out through [http], the app's own client, and always over TLS.
 * mpv and FFmpeg may open nothing but `http` through that proxy, so they dial no address that a playlist names, whatever its scheme, and
 * check no certificate; the system does. Playlists and manifests come out with their addresses [withoutTls].
 *
 * [headersFor] gives headers of the item for an address, which win over the ones that came in. [arrivals] is told what came of a download, in
 * the form FFmpeg gets each address.
 */
internal class TlsBridge(private val http: HttpClient, private val headersFor: (String) -> Map<String, String> = { emptyMap() }, private val arrivals: Arrivals? = null) {
    private val clientJob = http.coroutineContext.job

    /** Takes one request for [host]:[port], in the origin form the proxy forwards it in. */
    fun dial(host: String, port: Int): Upstream {
        val asked = ByteChannel()
        val answered = ByteChannel()
        // why: one answer that fails must not end the others, nor the client
        val work = CoroutineScope(http.coroutineContext + SupervisorJob(clientJob))
        work.launch {
            try {
                // why: a body that fails halfway just ends, short of its length or its last chunk, which FFmpeg notices
                runCatchingExceptions { answer(host, port, asked, answered) }
            } finally {
                withContext(NonCancellable) { answered.flushAndClose() }
            }
        }.invokeOnCompletion { work.coroutineContext.job.cancel() }
        return ConnectionUpstream(PipedConnection(answered, asked, work))
    }

    private suspend fun answer(host: String, port: Int, from: ByteReadChannel, to: ByteWriteChannel) {
        val head = from.readHead()?.split("\r\n") ?: return
        val (method, path) = head[0].split(" ")
        val headers = head.drop(1).map { it.substringBefore(':').trim() to it.substringAfter(':').trim() }.filter { (name, _) -> name.isNotEmpty() && name.lowercase() !in DROPPED_FROM_REQUEST }
        val address = "https://${if (':' in host) "[$host]" else host}:$port$path"
        // why: withoutTls writes every port, so an address on this one was plain http in the playlist
        val plain = port == PLAIN_PORT
        val asked = withoutTls(address).let { if (plain) it.replaceFirst(":$PLAIN_PORT$path", path) else it }
        if (arrivals?.isGivenUp(asked) == true) return to.refuse(HttpStatusCode.NotFound)
        // why: nothing goes out unencrypted
        if (method != "GET" || plain) {
            arrivals?.failed(asked, "is not encrypted")
            return to.refuse(HttpStatusCode.Forbidden)
        }
        // why: the file has a hole already, so the rest would only cost traffic
        if (arrivals?.lost != null) return to.refuse(HttpStatusCode.BadGateway)
        val own = headersFor(address).filterKeys { it.lowercase() !in DROPPED_FROM_REQUEST }
        val sent = headers.filterNot { (name, _) -> own.keys.any { it.equals(name, ignoreCase = true) } } + own.toList()
        if (!fetch(address, sent, to)) fetch(address, sent.filterNot { (name, _) -> name.isRange() }, to)
    }

    /** Answers with what [address] sends; false, with nothing answered, when that was only a part of a manifest, whose addresses change its length. */
    private suspend fun fetch(address: String, headers: List<Pair<String, String>>, to: ByteWriteChannel): Boolean {
        var responded = false
        return runCatchingExceptions {
            http.prepareGet(address) {
                headers.forEach { (name, value) -> header(name, value) }
                // why: a compressed body has other ranges, and its text could not be read here
                header(HttpHeaders.AcceptEncoding, "identity")
            }.execute { response ->
                note(address, response)
                val body = response.bodyAsChannel()
                val start = body.upTo(START_BYTES)
                val isManifest = response.isFromTheStart() && isManifest(start.asText())
                when {
                    isManifest && !response.isWhole() && headers.any { (name, _) -> name.isRange() } -> return@execute false

                    isManifest -> {
                        val rest = body.readCapped(MAX_MANIFEST_BYTES) ?: throw IOException("The playlist is too large")
                        val sent = start.asText() + rest.asText()
                        arrivals?.read(withoutTls(address), sent)
                        val text = manifestWithoutTls(sent).asBytes()
                        responded = true
                        to.writeHead(headOf(response, HttpStatusCode.OK, text.size.toLong(), OF_THE_BODY_AS_SENT))
                        to.writeFully(text)
                    }

                    else -> {
                        val length = response.contentLength()
                        if (length != null && length > MAX_WHOLE_BYTES) throw IOException("The server sends only the whole file")
                        responded = true
                        to.writeHead(headOf(response, response.status, length))
                        to.copyOf(start, body, chunked = length == null)
                    }
                }
                true
            }
        }.getOrElse {
            // why: FFmpeg closes the connection on a stream it does not take, and nothing is lost by that
            currentCoroutineContext().ensureActive()
            arrivals?.failed(withoutTls(address), if (responded) "broke off" else "could not be reached")
            if (!responded) to.refuse(HttpStatusCode.BadGateway)
            true
        }
    }

    private fun note(address: String, response: HttpResponse) {
        val asked = withoutTls(address)
        val target = response.headers[HttpHeaders.Location]?.let { resolved(asked, it) }
        when {
            response.status.value >= HttpStatusCode.BadRequest.value -> arrivals?.failed(asked, "answered ${response.status.value}", missing = true)
            response.status.value in REDIRECTS && target == null -> arrivals?.failed(asked, "redirects to no address")
            else -> arrivals?.came(asked, target)
        }
    }
}

private fun String.isRange() = equals(HttpHeaders.Range, ignoreCase = true)

private fun HttpResponse.isFromTheStart() = status == HttpStatusCode.OK || (status == HttpStatusCode.PartialContent && headers[HttpHeaders.ContentRange]?.startsWith("bytes 0-") == true)

private fun HttpResponse.isWhole(): Boolean {
    if (status == HttpStatusCode.OK) return true
    val (last, size) = headers[HttpHeaders.ContentRange]?.let(WHOLE_RANGE::matchEntire)?.destructured ?: return false
    return last.toLongOrNull()?.plus(1) == size.toLongOrNull()
}

/** The head that answers with [response]'s headers but those in [without], a body of [length] bytes, in chunks when it is null. */
private fun headOf(response: HttpResponse, status: HttpStatusCode, length: Long?, without: Set<String> = emptySet()) = buildString {
    append("HTTP/1.1 ${status.value} ${status.description}\r\n")
    response.headers.forEach { name, values -> if (name.lowercase() !in DROPPED_FROM_ANSWER + without) values.forEach { append("$name: $it\r\n") } }
    response.headers[HttpHeaders.Location]?.let { append("Location: ${withoutTls(it)}\r\n") }
    // why: NSURLSession joins the cookies of an answer into one header, and FFmpeg reads one of each. It also keeps a Secure cookie from an http
    // address, which here is always reached over TLS
    response.headers.getAll(HttpHeaders.SetCookie).orEmpty().flatMap { it.split(NEXT_COOKIE) }.forEach { cookie ->
        append("Set-Cookie: ${cookie.split(';').filterNot { it.trim().equals("secure", ignoreCase = true) }.joinToString(";")}\r\n")
    }
    append(if (length == null) "Transfer-Encoding: chunked\r\n" else "Content-Length: $length\r\n")
    append("Connection: close\r\n\r\n")
}

private suspend fun ByteWriteChannel.refuse(status: HttpStatusCode) = writeHead("HTTP/1.1 ${status.value} ${status.description}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")

/** The next [max] bytes, or what comes before the end. */
private suspend fun ByteReadChannel.upTo(max: Int): ByteArray {
    val bytes = ByteArray(max)
    var size = 0
    while (size < max) {
        val read = readOrThrow(bytes, size, max - size)
        if (read < 0) break
        size += read
    }
    return bytes.copyOf(size)
}

/** Sends [start], then the rest of [body]. */
private suspend fun ByteWriteChannel.copyOf(start: ByteArray, body: ByteReadChannel, chunked: Boolean) {
    val piece = ByteArray(CHUNK_BYTES)
    start.copyInto(piece)
    var size = start.size
    while (size >= 0) {
        if (size > 0) {
            if (chunked) writeHead("${size.toString(HEX)}\r\n")
            writeFully(piece, 0, size)
            if (chunked) writeHead("\r\n")
            flush()
        }
        size = body.readOrThrow(piece)
    }
    if (chunked) writeHead("0\r\n\r\n")
}

// why: a character per byte keeps every byte, whatever the encoding of a manifest
private fun ByteArray.asText() = CharArray(size) { (this[it].toInt() and BYTE).toChar() }.concatToString()

private fun String.asBytes() = ByteArray(length) { this[it].code.toByte() }
