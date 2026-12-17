package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.waitForExit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

private const val READY_TIMEOUT_MILLIS = 15_000L
private const val READY_POLL_MILLIS = 250L
private const val OUTPUT_LINES = 40

/**
 * A [Tunnel] that runs the `wireproxy` binary (ADR 0009). [binary] finds it, [workDir] holds the config while it starts, and [resolve]
 * looks up the server's endpoint name, because the binary has no resolver configuration on Android. [logFile] is where each run's
 * output goes ([WireproxyOutputLog]); null keeps none. [readyTimeoutMillis] is how long a start waits for the health check.
 */
public class WireproxyTunnel(
    private val binary: () -> File?,
    private val workDir: File,
    private val resolve: (String) -> List<InetAddress>,
    private val logFile: () -> File? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val readyTimeoutMillis: Long = READY_TIMEOUT_MILLIS,
) : Tunnel {
    private val lock = Mutex()

    @Volatile private var process: Process? = null

    @Volatile private var port: Int? = null

    override val available: Boolean get() = binary()?.canExecute() == true

    override val localPort: Int? get() = port?.takeIf { process?.isAlive == true }

    override suspend fun start(server: WireGuardConfig): TunnelRoute = withContext(ioDispatcher) {
        lock.withLock {
            destroy()
            launch(server)
        }
    }

    override suspend fun stop() {
        withContext(ioDispatcher) { lock.withLock { destroy() } }
    }

    private suspend fun launch(server: WireGuardConfig): TunnelRoute {
        val bin = binary()?.takeIf { it.canExecute() } ?: throw TunnelDownException("WireGuard is not available in this build")
        val endpoint = runCatching { resolve(server.peer.endpointHost) }.getOrNull().orEmpty()
            .let { all -> all.firstOrNull { it is Inet4Address } ?: all.firstOrNull() }
            ?: throw TunnelDownException("Cannot find ${server.peer.endpointHost}")
        val socksPort = freePort()
        val infoPort = freePort()
        val user = "tyba"
        val password = secureRandom().nextBytes(18).let { Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(it) }
        workDir.mkdirs()
        val conf = File(workDir, "wg-${Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(secureRandom().nextBytes(9))}.conf")
        var started: Process? = null
        try {
            // why: the file holds the private key, so only the owner may read it, and it is deleted once the tunnel is up (ADR 0009)
            conf.createNewFile()
            conf.setReadable(false, false)
            conf.setReadable(true, true)
            conf.setWritable(false, false)
            conf.setWritable(true, true)
            conf.writeText(server.wireproxyConfig(endpoint.hostAddress!!, socksPort, user, password))
            val proc = ProcessBuilder(command(bin, conf, "127.0.0.1:$infoPort")).redirectErrorStream(true).start()
            started = proc
            process = proc
            hook
            val tail = ArrayDeque<String>()
            thread(isDaemon = true, name = "wireproxy-output") {
                WireproxyOutputLog(logFile()).use { log ->
                    proc.inputStream.bufferedReader().forEachLine { line ->
                        synchronized(tail) {
                            if (tail.size == OUTPUT_LINES) tail.removeFirst()
                            tail.addLast(line)
                        }
                        log.line(line)
                    }
                }
            }
            val deadline = System.nanoTime() + readyTimeoutMillis * 1_000_000L
            while (!ready(infoPort)) {
                if (!proc.isAlive) throw TunnelDownException(synchronized(tail) { tail.lastOrNull() } ?: "wireproxy stopped")
                if (System.nanoTime() > deadline) throw TunnelNoAnswerException("No answer from ${server.name} on port ${server.peer.endpointPort}")
                delay(READY_POLL_MILLIS)
            }
            port = socksPort
            started = null
            return TunnelRoute(socksPort, user, password)
        } finally {
            conf.delete()
            // why: a start that failed or was cancelled must not leave a process behind
            started?.let {
                it.destroyForcibly()
                if (process === it) {
                    process = null
                    port = null
                }
            }
        }
    }

    private fun destroy() {
        val p = process ?: return
        process = null
        port = null
        p.destroy()
        if (!p.waitForExit(2.seconds)) p.destroyForcibly()
    }

    private val hook: Unit by lazy { Runtime.getRuntime().addShutdownHook(Thread { process?.destroy() }) }

    private fun ready(infoPort: Int): Boolean = runCatching {
        probe.newCall(Request.Builder().url("http://127.0.0.1:$infoPort/readyz").build()).execute().use { it.code == 200 }
    }.getOrDefault(false)

    private companion object {
        // why: never AppNetwork's client, the health check must not go through the tunnel it checks
        val probe: OkHttpClient = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).callTimeout(1.seconds.toJavaDuration()).build()

        fun freePort(): Int = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
    }
}

/** The wireproxy command line: the config file and the address of its health endpoint. */
internal fun command(bin: File, conf: File, info: String): List<String> = listOf(bin.path, "-c", conf.path, "-i", info)
