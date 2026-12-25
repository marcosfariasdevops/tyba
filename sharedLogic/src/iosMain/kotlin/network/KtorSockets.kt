@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.ServerSocket
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.join
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import platform.posix.RLIMIT_NOFILE
import platform.posix.SIGPIPE
import platform.posix.SIG_IGN
import platform.posix.SOCK_STREAM
import platform.posix.addrinfo
import platform.posix.freeaddrinfo
import platform.posix.getaddrinfo
import platform.posix.getrlimit
import platform.posix.rlimit
import platform.posix.setrlimit
import platform.posix.signal
import kotlin.time.Duration.Companion.seconds

private val CONNECT_TIMEOUT = 10.seconds

/** How long a closed connection still sends what it took. */
private val LINGER = 10.seconds

/** [Sockets] on the POSIX sockets of `ktor-network`. One per process, since its selector holds a thread. */
internal object KtorSockets : Sockets {
    private val lock = newLock()
    private var selector: SelectorManager? = null

    // why: a coroutine that fails with no handler ends an iOS app. The selector is the one that can: it is replaced at the next use, and what
    // waited on it is cancelled, so the proxies over it end and are replaced too
    private val lost = CoroutineExceptionHandler { _, _ ->
        lock.withLock { selector.also { selector = null } }?.close()
        scope.coroutineContext.job.cancelChildren()
    }

    /** What runs on the sockets: it ends with the selector they wait on. */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + lost)

    init {
        // why: writing to a connection the peer closed raises SIGPIPE, which ends the process, instead of failing the write
        signal(SIGPIPE, SIG_IGN)
        allowDescriptors()
    }

    private fun selector(): SelectorManager = lock.withLock { selector ?: SelectorManager(SupervisorJob() + Dispatchers.IO + lost).also { selector = it } }

    override suspend fun connect(address: IpAddress, port: Int): Connection = holding { keep ->
        try {
            // why: an address in numbers, so the resolver call inside only parses it, or maps an IPv4 address to the network's NAT64 prefix
            withTimeout(CONNECT_TIMEOUT) { asIoFailure { keep(SocketConnection(aSocket(selector()).tcp().connect(InetSocketAddress(address.hostAddress, port)))) } }
        } catch (e: TimeoutCancellationException) {
            throw IOException("${address.hostAddress} did not answer in time", e)
        }
    }

    // why: getaddrinfo blocks with no way to stop it, so it runs apart and a caller that is cancelled does not wait for it
    override suspend fun resolve(host: String): List<IpAddress> = scope.async { systemLookup(host) }.await()

    override fun listen(port: Int, address: String): Listener = SocketListener(
        // why: a fixed port asked for right after it closed must bind again
        runBlocking { asIoFailure { aSocket(selector()).tcp().bind(address, port) { reuseAddress = true } } },
    )
}

/** What `select`, which the selector waits with, can watch: descriptors below this number. */
private const val MAX_DESCRIPTORS = 1024uL

// why: an iOS app starts with 256, and a proxied connection takes three, or four through the tunnel. Raised no further than the selector can watch, so opening one past it fails alone
private fun allowDescriptors() = memScoped {
    val limit = alloc<rlimit>()
    if (getrlimit(RLIMIT_NOFILE, limit.ptr) == 0 && limit.rlim_cur != MAX_DESCRIPTORS) {
        limit.rlim_cur = minOf(MAX_DESCRIPTORS, limit.rlim_max)
        setrlimit(RLIMIT_NOFILE, limit.ptr)
    }
}

private class SocketListener(private val socket: ServerSocket) : Listener {
    override val port: Int = (socket.localAddress as InetSocketAddress).port

    override suspend fun accept(): Connection = asIoFailure { SocketConnection(socket.accept()) }

    override fun close(): Unit = socket.close()
}

private class SocketConnection(private val socket: Socket) : Connection {
    override val input = ByteChannel()
    override val output = ByteChannel()

    init {
        socket.attachForReading(input)
    }

    private val sending = socket.attachForWriting(output)

    override fun close() {
        input.cancel(null)
        // why: it ends the output and stops the reading, and the descriptor closes once both are done
        socket.close()
        // why: a peer that stopped reading would hold the descriptor for as long as the app runs
        KtorSockets.scope.launch {
            withTimeoutOrNull(LINGER) { sending.join() }
            sending.cancel()
        }
    }
}

private fun systemLookup(host: String): List<IpAddress> = memScoped {
    val hints = alloc<addrinfo>().apply { ai_socktype = SOCK_STREAM }
    val first = alloc<CPointerVar<addrinfo>>()
    if (getaddrinfo(host, null, hints.ptr, first.ptr) != 0) throw IOException("cannot resolve $host")
    try {
        generateSequence<CPointer<addrinfo>>(first.value) { it.pointed.ai_next }.mapNotNull { it.pointed.ai_addr?.addressBytes()?.let(::IpAddress) }.distinct().toList()
    } finally {
        freeaddrinfo(first.value)
    }
}
