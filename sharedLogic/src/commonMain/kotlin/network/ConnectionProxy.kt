package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.undoOnFailure
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.plusAssign
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val HEAD_TIMEOUT = 30.seconds
private val HALF_OPEN_IDLE = 2.minutes
private val ACCEPT_RETRY = 100.milliseconds
private const val MAX_ACCEPT_FAILURES = 10
private const val MAX_LOGIN_HEADS = 3
private const val CLOSE_HEADER = "Connection: close\r\n"

/** Three descriptors a connection, since the client's end is in this process too, and four through the tunnel on iOS, against the 1024 it may hold. */
internal const val MAX_PROXY_CONNECTIONS: Int = 128

/**
 * The [LoopbackProxy] over [sockets]: what [dial] opens is joined to the client that asked, once its login passed and [allowHost] took its target.
 * At most [connections] are open at once, a client past them waits in the listener's queue. [scope] runs them; [close] ends them all.
 */
internal class ConnectionProxy(
    private val sockets: Sockets,
    private val scope: CoroutineScope,
    private val connections: Semaphore = Semaphore(MAX_PROXY_CONNECTIONS),
    private val allowHost: (String) -> Boolean = { true },
    private val dial: suspend (String, Int) -> Connection,
) : LoopbackProxy {
    private class Listening(val listener: Listener, val job: Job)

    private val login = ProxyLogin()
    private val listening = lazy {
        val listener = sockets.listen()
        val job = scope.launch { acceptAll(listener) }
        job.invokeOnCompletion {
            ended = true
            listener.close()
        }
        Listening(listener, job)
    }

    @Volatile private var ended = false

    override val user: String get() = login.user
    override val password: String get() = login.password
    override val port: Int get() = listening.value.listener.port

    /** False once it stopped taking clients: closed, or its socket was lost (iOS may take it from a suspended app). */
    val open: Boolean get() = !ended

    override fun authorization(): String = login.authorization

    override fun close() {
        ended = true
        if (listening.isInitialized()) {
            listening.value.job.cancel()
            listening.value.listener.close()
        }
    }

    private suspend fun acceptAll(listener: Listener) = supervisorScope {
        var failures = 0
        while (failures < MAX_ACCEPT_FAILURES) {
            connections.acquire()
            // why: the iOS engine's proxies share the permits, so one that closes while it waits for a client gives its own back
            val client = runCatchingUnlessCancelled { undoOnFailure({ connections.release() }) { listener.accept() } }.getOrNull()
            if (client == null) {
                failures++
                delay(ACCEPT_RETRY)
            } else {
                failures = 0
                // why: undispatched, so a client taken while the proxy closes still reaches the code that closes it
                launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        client.use { serve(it) }
                    } finally {
                        connections.release()
                    }
                }
            }
        }
        // why: the connections still open go on, but no new client can come
        ended = true
        listener.close()
    }

    private suspend fun serve(client: Connection) {
        // why: one side leaving mid-transfer is how connections end, and there is nobody to tell
        runCatchingUnlessCancelled {
            val step = withTimeoutOrNull(HEAD_TIMEOUT) { admit(client) } ?: return
            val upstream = runCatchingUnlessCancelled { dial(step.host, step.port) }.getOrElse { return client.output.writeHead(gatewayFailure(it)) }
            upstream.use { opened ->
                if (step.forward == null) client.output.writeHead(CONNECTION_ESTABLISHED) else opened.output.writeHead(step.forward)
                splice(client, opened)
            }
        }
    }

    /** Reads heads until one carries the login and names a target to dial; null once the client was refused, with its reply sent. */
    private suspend fun admit(client: Connection): ProxyStep.Dial? {
        repeat(MAX_LOGIN_HEADS) {
            val head = client.input.readHead() ?: return null
            when (val step = proxyStep(head, login.authorization, allowHost)) {
                ProxyStep.Drop -> return null

                is ProxyStep.Dial -> return step

                is ProxyStep.Refuse -> {
                    // why: a client may answer the 407 on the connection it came on; only a CONNECT has no body that would be read as the next head
                    val again = step.reply.startsWith("HTTP/1.1 407 ") && head.startsWith("CONNECT ")
                    client.output.writeHead(if (again) step.reply.replace(CLOSE_HEADER, "") else step.reply)
                    if (!again) return null
                }
            }
        }
        return null
    }
}

/**
 * Copies bytes both ways between [a] and [b]; an end on one side ends the output of the other. Returns when both directions ended, when
 * one failed, or when after the first end nothing moved for [halfOpenIdle].
 */
internal suspend fun splice(a: Connection, b: Connection, halfOpenIdle: Duration = HALF_OPEN_IDLE): Unit = coroutineScope {
    val moved = AtomicLong(0)
    val directions = listOf(launch { pipe(a.input, b.output, moved) }, launch { pipe(b.input, a.output, moved) })
    select { for (d in directions) d.onJoin {} }
    // why: a peer that vanished sends no end, and its descriptor would stay open for as long as the app runs
    do {
        val before = moved.load()
        val done = withTimeoutOrNull(halfOpenIdle) { directions.joinAll() } != null
    } while (!done && moved.load() != before)
    currentCoroutineContext().job.cancelChildren()
}

private const val CHUNK = 16 * 1024

private suspend fun pipe(from: ByteReadChannel, to: ByteWriteChannel, moved: AtomicLong) {
    val chunk = ByteArray(CHUNK)
    while (true) {
        val n = from.readAvailable(chunk)
        if (n < 0) break
        to.writeFully(chunk, 0, n)
        to.flush()
        moved += n.toLong()
    }
    to.flushAndClose()
}
