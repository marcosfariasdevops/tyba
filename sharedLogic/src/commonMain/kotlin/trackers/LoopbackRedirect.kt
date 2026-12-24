package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LOOPBACK_IPV4
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LOOPBACK_IPV6
import okio.Closeable
import okio.IOException

/**
 * The redirect target of a sign-in (ADR 0005): a one-shot HTTP server on the loopback addresses (IPv4, and IPv6 where the device has it)
 * that the browser reaches after the sign-in. Throws [IOException] from [LoopbackRedirects.open] when the port is taken on either.
 */
public interface LoopbackRedirect : Closeable {
    /** The port the sockets are bound to. */
    public val port: Int

    /** Opens [page] in the platform's own sign-in window, which closes with this receiver; false where there is none and the browser has to open it. */
    public fun show(page: String): Boolean = false

    /** The redirect URL the browser reached (a `/callback` URL on [port]), or null after [timeoutMillis] or when closed. Closes the sockets either way. */
    public suspend fun await(timeoutMillis: Long = 5 * 60_000): String?

    /** True once every socket is closed. */
    public val isClosed: Boolean
}

/** Starts the platform's [LoopbackRedirect]s; the platform module binds it (ADR 0002), a test binds a fake from :testing. */
public fun interface LoopbackRedirects {
    /** A [LoopbackRedirect] bound to [port], 0 for a free one; throws [IOException] when the port is taken. */
    public fun open(port: Int): LoopbackRedirect
}

/**
 * What [listen] opens on [port] of both loopback addresses, or of the IPv4 one on a device without the other; [portOf] tells the port one is on. Throws
 * [IOException] when another program holds the port on either: a browser tries both for `localhost`, and who answers there receives the sign-in.
 */
internal inline fun <T : AutoCloseable> onLoopback(port: Int, portOf: (T) -> Int, listen: (port: Int, address: String) -> T): List<T> {
    val first = listen(port, LOOPBACK_IPV4)
    val second = runCatchingExceptions { listen(portOf(first), LOOPBACK_IPV6) }.getOrElse { refused ->
        // why: nobody holds a port the system picks, so only a device without the address refuses that one too
        if (runCatchingExceptions { listen(0, LOOPBACK_IPV6).close() }.isFailure) return listOf(first)
        first.close()
        throw IOException("another program holds the port", refused)
    }
    return listOf(first, second)
}

/** What to answer a browser: the status and page, and the redirect URL when the request completes the sign-in. */
internal class RedirectReply(val status: Int, val html: String, val url: String? = null) {
    /** The whole HTTP response as bytes. */
    fun toBytes(): ByteArray {
        val body = html.encodeToByteArray()
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            else -> "Not Found"
        }
        val head = "HTTP/1.1 $status $reason\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        // why: the response head is ASCII, so UTF-8 bytes match ISO-8859-1
        return head.encodeToByteArray() + body
    }
}

/** The reply to a request whose first line is [requestLine], or null when the line has no target. */
internal fun redirectReply(requestLine: String, port: Int): RedirectReply? {
    val target = requestLine.split(' ').getOrNull(1) ?: return null
    val path = target.substringBefore('?')
    val query = target.substringAfter('?', "")
    return when {
        path == "/callback" && query.isNotEmpty() -> RedirectReply(200, DONE_PAGE, "http://localhost:$port/callback?$query")
        path == "/token" && query.isNotEmpty() -> RedirectReply(200, DONE_PAGE, "http://localhost:$port/callback#$query")
        path == "/callback" -> RedirectReply(200, FRAGMENT_PAGE)
        path == "/token" -> RedirectReply(400, "Nothing came back from the sign-in. Close this tab and try again.")
        else -> RedirectReply(404, "Not found")
    }
}

private const val DONE_PAGE = "<!doctype html><meta charset=utf-8><title>Tyba</title><p>You can close this tab and go back to Tyba.</p>"
private const val FRAGMENT_PAGE = "<!doctype html><meta charset=utf-8><title>Tyba</title><script>location.replace('/token?' + location.hash.slice(1))</script><noscript><p>Turn on JavaScript to finish signing in.</p></noscript>"
