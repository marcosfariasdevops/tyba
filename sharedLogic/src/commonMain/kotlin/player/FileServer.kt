package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

/** A file of a known [size] whose bytes may still be arriving, such as one a torrent or a chat delivers in parts. */
public interface ArrivingFile {
    public val size: Long

    /** Opens the file for one reader, which goes through [range] in order from its first byte: fetch that first. */
    public suspend fun open(range: LongRange): ArrivingReader
}

/** One reader of an [ArrivingFile]; closing it ends the interest in its range. */
public interface ArrivingReader : AutoCloseable {
    /** Waits for the bytes at [position] and returns how many it put in [into], at least one; -1 when there is none. A failure is thrown. */
    public suspend fun read(position: Long, into: ByteArray): Int

    override fun close()
}

/** Gives the players, which take only an address, a file that is still arriving; the platform modules bind it (ADR 0002). */
public interface FileServer {
    /** Serves [file] on 127.0.0.1 until the result is closed. Files served at the same time have the same [ServedFile.origin]. */
    public fun serve(file: ArrivingFile): ServedFile
}

/** A file a [FileServer] serves. Closing it ends the connections reading it, and its address answers no more. */
public interface ServedFile : AutoCloseable {
    /** Its address, with a path nobody can guess, as any program on the device reaches a loopback port. */
    public val url: String

    /** The server's address, for [MediaSource.servedBy]. */
    public val origin: String

    override fun close()
}

/** What a [FileServer] answers to one request head: [head], then the bytes of [body] when there are any. */
internal class FileReply(val head: String, val body: LongRange = LongRange.EMPTY)

private val RANGE = Regex("""bytes=(\d*)-(\d*)""")

/** The token of the file that [head] asks a server at [origin] for; null when it is not one. */
// why: mpv has the server as its proxy, and asks a proxy for the whole address
internal fun fileToken(head: String, origin: String): String? = head.substringBefore("\r\n").split(" ").getOrNull(1)?.removePrefix(origin)?.takeIf { it.startsWith("/") }?.drop(1)

/** The reply to the request [head] for a file of [size] bytes, or for no file when it is null. */
internal fun fileReply(head: String, size: Long?): FileReply {
    val lines = head.split("\r\n")
    val method = lines[0].substringBefore(' ')
    fun header(name: String) = lines.drop(1).firstOrNull { it.substringBefore(':').equals(name, ignoreCase = true) }?.substringAfter(':')?.trim()
    if (method != "GET" && method != "HEAD") return FileReply(reply("405 Method Not Allowed", 0, "Allow: GET, HEAD"))
    if (size == null) return FileReply(reply("404 Not Found", 0))
    val whole = 0 until size
    // why: no reply here names a version, so a range that depends on one cannot match
    val asked = if (method == "GET" && header("If-Range") == null) header("Range")?.let { rangeOf(it, size) } else null
    return when {
        asked == null -> FileReply(reply("200 OK", size, "Accept-Ranges: bytes"), if (method == "GET") whole else LongRange.EMPTY)
        asked.isEmpty() -> FileReply(reply("416 Range Not Satisfiable", 0, "Content-Range: bytes */$size"))
        else -> FileReply(reply("206 Partial Content", asked.last - asked.first + 1, "Accept-Ranges: bytes", "Content-Range: bytes ${asked.first}-${asked.last}/$size"), asked)
    }
}

/** The bytes [header] asks for, empty when the file has none of them; null for a header that is not one plain range, which is ignored (RFC 9110). */
private fun rangeOf(header: String, size: Long): LongRange? {
    val (from, to) = RANGE.matchEntire(header)?.destructured ?: return null
    // why: a number too large for a Long is past the end of any file
    val first = if (from.isEmpty()) null else from.toLongOrNull() ?: Long.MAX_VALUE
    val last = if (to.isEmpty()) null else to.toLongOrNull() ?: Long.MAX_VALUE
    return when {
        first == null && last == null -> null
        first == null -> maxOf(0, size - checkNotNull(last)) until size
        last != null && last < first -> null
        else -> first..minOf(last ?: Long.MAX_VALUE, size - 1)
    }
}

internal val GONE: String = reply("502 Bad Gateway", 0)

private fun reply(status: String, length: Long, vararg headers: String): String = (listOf("HTTP/1.1 $status", "Content-Type: application/octet-stream", "Content-Length: $length", *headers, "Connection: close")).joinToString("\r\n", postfix = "\r\n\r\n")
