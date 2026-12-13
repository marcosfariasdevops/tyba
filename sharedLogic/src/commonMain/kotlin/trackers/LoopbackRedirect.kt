package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okio.Closeable

/**
 * The desktop's redirect target (ADR 0005): a one-shot HTTP server on the loopback addresses (IPv4, and IPv6 when it binds)
 * that the browser reaches after the sign-in. Throws [okio.IOException] from [LoopbackRedirect] when the port is taken.
 */
public interface LoopbackRedirect : Closeable {
    /** The port the sockets are bound to. */
    public val port: Int

    /** The redirect URL the browser reached (a `/callback` URL on [port]), or null after [timeoutMillis] or when closed. Closes the sockets either way. */
    public suspend fun await(timeoutMillis: Long = 5 * 60_000): String?

    /** True once every socket is closed. */
    public val isClosed: Boolean
}

/** Starts a [LoopbackRedirect]; [port] 0 picks a free one. */
public fun LoopbackRedirect(port: Int = TrackerRedirects.LOOPBACK_PORT, ioDispatcher: CoroutineDispatcher = Dispatchers.IO): LoopbackRedirect = openLoopbackRedirect(port, ioDispatcher)

internal expect fun openLoopbackRedirect(port: Int, ioDispatcher: CoroutineDispatcher): LoopbackRedirect

/** What to answer a browser: the status and page, and the redirect URL when the request completes the sign-in. */
internal class RedirectReply(val status: Int, val html: String, val url: String? = null) {
    /** The whole HTTP response as bytes. */
    fun toBytes(): ByteArray {
        val body = html.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            else -> "Not Found"
        }
        val head = "HTTP/1.1 $status $reason\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        return head.toByteArray(Charsets.ISO_8859_1) + body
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

private const val DONE_PAGE = "<!doctype html><meta charset=utf-8><title>Tyba</title><p>You are signed in. You can close this tab and go back to Tyba.</p>"
private const val FRAGMENT_PAGE = "<!doctype html><meta charset=utf-8><title>Tyba</title><script>location.replace('/token?' + location.hash.slice(1))</script><noscript><p>Turn on JavaScript to finish signing in.</p></noscript>"
