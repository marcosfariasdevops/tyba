@file:JvmName("WireproxyTunnelPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.waitForExit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.windowsAccountName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.FileAttribute
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.util.EnumSet
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

private const val READY_TIMEOUT_MILLIS = 15_000L
private const val READY_POLL_MILLIS = 250L
private const val OUTPUT_LINES = 40
private const val OUTPUT_DRAIN_MILLIS = 5_000L
private const val CHILD_EXIT_WAIT_MILLIS = 2_000L

/**
 * A [Tunnel] that runs the `wireproxy` binary (ADR 0009). [binary] finds it, [workDir] holds the config file on Windows while it starts, and [resolve]
 * looks up the server's endpoint name, because the binary has no resolver configuration on Android. [logFile] is where the output
 * goes ([WireproxyOutputLog]), of the last run and the runs with no answer just before it; null keeps none. [readyTimeoutMillis] is how
 * long a start waits for the health check.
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

    // why: a server with no answer is tried again on its other ports, each a run of its own, and the log has to tell what each port did
    private var unanswered = false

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
        // why: a crash before the delete can leave a config behind, so every start removes what an earlier run left
        sweepLeftoverConfigs(workDir)
        val config = server.wireproxyConfig(endpoint.hostAddress!!, socksPort, user, password)
        val onStdin = configOnStdin()
        val conf = File(workDir, "wg-${Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(secureRandom().nextBytes(9))}.conf")
        var started: Process? = null
        try {
            // why: the config holds the private key, so it goes over stdin and never touches the disk; Windows has no /dev/stdin, so
            // there it is a file created owner-only from the start and deleted in the finally below (ADR 0009)
            val proc = if (onStdin) {
                ProcessBuilder(stdinCommand(bin, "127.0.0.1:$infoPort")).redirectErrorStream(true).start().also { p ->
                    started = p
                    // why: a child that exits before reading its stdin breaks the pipe; its output says why, so the wait below reports that
                    try {
                        p.outputStream.use { it.write(config.toByteArray()) }
                    } catch (_: IOException) {
                        // the readiness loop sees the exit and surfaces the child's output
                    }
                }
            } else {
                createOwnerOnlyFile(conf)
                conf.writeText(config)
                ProcessBuilder(command(bin, conf, "127.0.0.1:$infoPort")).redirectErrorStream(true).start().also { started = it }
            }
            process = proc
            hook
            val continued = unanswered
            unanswered = false
            val tail = ArrayDeque<String>()
            val reader = thread(isDaemon = true, name = "wireproxy-output") {
                WireproxyOutputLog(logFile(), continued = continued).use { log ->
                    log.line("Server port ${server.peer.endpointPort}")
                    try {
                        proc.inputStream.bufferedReader().forEachLine { line ->
                            synchronized(tail) {
                                if (tail.size == OUTPUT_LINES) tail.removeFirst()
                                tail.addLast(line)
                            }
                            log.line(line)
                        }
                    } catch (_: IOException) {
                        // why: stopping the child closes its output under this read, and an error nobody catches ends the app on Android
                    }
                }
            }
            val deadline = System.nanoTime() + readyTimeoutMillis * 1_000_000L
            while (!ready(infoPort)) {
                if (!proc.isAlive) {
                    // why: the child may be gone before its last line, the reason, is read; the limit is for a program that keeps its output open
                    runInterruptible { reader.join(OUTPUT_DRAIN_MILLIS) }
                    throw TunnelDownException(synchronized(tail) { tail.lastOrNull() } ?: "wireproxy stopped")
                }
                if (System.nanoTime() > deadline) {
                    unanswered = true
                    throw TunnelNoAnswerException("No answer from ${server.name} on port ${server.peer.endpointPort}")
                }
                delay(READY_POLL_MILLIS)
            }
            port = socksPort
            started = null
            return TunnelRoute(socksPort, user, password)
        } finally {
            // why: a start that failed or was cancelled must not leave a process behind
            started?.let {
                it.destroyForcibly()
                // why: Windows cannot delete a file a live process holds open, so the config goes only once the child is gone
                it.waitFor(CHILD_EXIT_WAIT_MILLIS, TimeUnit.MILLISECONDS)
                if (process === it) {
                    process = null
                    port = null
                }
            }
            // why: a delete that still fails leaves the file to the next start's sweep
            if (!onStdin) conf.delete()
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

        fun freePort(): Int = ServerSocket(0, 1, loopbackAddress()).use { it.localPort }
    }
}

/** The wireproxy command line: the config file and the address of its health endpoint. */
internal fun command(bin: File, conf: File, info: String): List<String> = listOf(bin.path, "-c", conf.path, "-i", info)

/** The wireproxy command line when the config arrives on stdin: wireproxy only takes a path, and `/dev/stdin` names the pipe. */
internal fun stdinCommand(bin: File, info: String): List<String> = listOf(bin.path, "-c", "/dev/stdin", "-i", info)

/** Whether the config can go over stdin: every platform with `/dev/stdin` (Linux, Android, macOS), so not Windows. */
internal fun configOnStdin(osName: String = System.getProperty("os.name").orEmpty()): Boolean = !osName.startsWith("Windows", ignoreCase = true)

/** Deletes the `wg-*.conf` files an earlier run left in [dir]. */
internal fun sweepLeftoverConfigs(dir: File) {
    // why: starts in this process run one at a time (WireproxyTunnel.lock) and delete their own file; another app instance's start could
    // still be reading one, which then fails and is retried, a cost accepted so that no key file outlives a crash
    dir.listFiles { f -> f.name.startsWith("wg-") && f.name.endsWith(".conf") }?.forEach { it.delete() }
}

/**
 * Creates the empty [file] readable and writable by the current user only, failing when it exists. On Windows the ACL is replaced
 * after creation and checked, and the file is removed with an [java.io.IOException] if any other entry (an inherited one) remains.
 */
internal fun createOwnerOnlyFile(file: File) {
    val path = file.toPath()
    if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
        Files.createFile(path, PosixFilePermissions.asFileAttribute(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)))
        return
    }
    // why: the current user, not the directory's owner: an unelevated wireproxy must read it even when the directory belongs to Administrators
    val account = windowsAccountName() ?: throw IOException("Cannot tell the current user to restrict ${file.name} to")
    val me = FileSystems.getDefault().userPrincipalLookupService.lookupPrincipalByName(account)
    val acl = AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(me).setPermissions(EnumSet.allOf(AclEntryPermission::class.java)).build()
    Files.createFile(
        path,
        object : FileAttribute<List<AclEntry>> {
            override fun name() = "acl:acl"
            override fun value() = listOf(acl)
        },
    )
    var restricted = false
    try {
        // why: Windows merges the parent's inheritable entries into a new file, so the whole ACL is replaced and read back; the check is
        // that no one but the current user is granted access, not that the list equals ours, because Windows may normalise the entries
        val view = Files.getFileAttributeView(path, AclFileAttributeView::class.java)
        view.acl = listOf(acl)
        val others = view.acl.filter { it.type() == AclEntryType.ALLOW && it.principal() != me && it.principal().name != me.name }
        if (others.isNotEmpty()) throw IOException("Cannot restrict ${file.name} to the current user")
        restricted = true
    } finally {
        if (!restricted) Files.deleteIfExists(path)
    }
}
