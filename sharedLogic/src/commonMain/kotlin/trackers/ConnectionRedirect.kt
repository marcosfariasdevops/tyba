package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Connection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Sockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.seconds

private val REQUEST_TIMEOUT = 5.seconds

/** [LoopbackRedirect] over [sockets], bound to [port]; [window] opens a page in the platform's sign-in window, tells when the user closed it, and hands back what closes it. */
internal class ConnectionRedirect(sockets: Sockets, port: Int, scope: CoroutineScope, private val window: (page: String, onClosed: () -> Unit) -> (() -> Unit)) : LoopbackRedirect {
    private val listener = sockets.listen(port)
    private val result = CompletableDeferred<String?>()
    private var closeWindow: (() -> Unit)? = null

    @Volatile override var isClosed: Boolean = false
        private set

    override val port: Int = listener.port

    private val accepting = scope.launch {
        // why: nobody can come back to a socket that was lost, so the sign-in ends instead of waiting for its time
        runCatching { supervisorScope { while (true) listener.accept().let { client -> launch { client.use { runCatching { serve(it) } } } } } }
        result.complete(null)
    }

    override fun show(page: String): Boolean {
        closeWindow = window(page) { result.complete(null) }
        return true
    }

    private suspend fun serve(client: Connection) {
        val head = withTimeoutOrNull(REQUEST_TIMEOUT) { client.input.readHead() } ?: return
        val reply = redirectReply(head.substringBefore("\r\n"), port) ?: return
        client.output.writeFully(reply.toBytes())
        client.output.flushAndClose()
        reply.url?.let { result.complete(it) }
    }

    override suspend fun await(timeoutMillis: Long): String? = try {
        withTimeoutOrNull(timeoutMillis) { result.await() }
    } finally {
        close()
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        listener.close()
        accepting.cancel()
        result.complete(null)
        closeWindow?.invoke()
    }
}
