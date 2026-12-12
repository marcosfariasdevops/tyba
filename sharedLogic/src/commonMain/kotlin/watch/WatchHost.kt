package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdentity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.UnadmittedSlots
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.localNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.newNonce
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncServerSocket
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncTls
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import java.net.BindException
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.io.encoding.Base64

/** A guest asking for admission, with the code both people compare. */
public data class JoinRequest(val id: String, val name: String, val code: String)

private const val QUEUED_SESSION_FRAMES = 64

/** Listener and admitted links for one watch session. Each instance has its own temporary identity. */
public class WatchHost internal constructor(
    hostName: String,
    private val preferredPort: Int = WATCH_PORT,
    private val maxGuests: Int? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeouts: WatchTimeouts = WatchTimeouts(),
    private val protocol: Int = WATCH_PROTOCOL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : HostLink {
    /** Creates a session host with an optional admission cap. */
    public constructor(hostName: String, maxGuests: Int? = null) : this(hostName, preferredPort = WATCH_PORT, maxGuests = maxGuests)

    private val identity = DeviceIdentity.generate()
    private val name = hostName.watchName()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = Any()
    private val slots = UnadmittedSlots()
    private val invites = mutableMapOf<String, Long>()
    private val connections = mutableMapOf<WatchConnection, Job>()
    private val admitted = mutableMapOf<String, WatchConnection>()
    private val admitting = mutableSetOf<String>()
    private val pending = mutableMapOf<String, Pending>()
    private val eventQueue = Channel<HostEvent>(Channel.UNLIMITED)
    private val frameSlots = Semaphore(QUEUED_SESSION_FRAMES)
    private var server: SSLServerSocket? = null
    private var idleJob: Job? = null
    private var ending = false
    internal val closed = CompletableDeferred<Unit>()

    private val boundPort = MutableStateFlow<Int?>(null)
    private val pendingRequests = MutableStateFlow<List<JoinRequest>>(emptyList())
    private val admittedPeers = MutableStateFlow<List<WatchPeer>>(emptyList())
    private val versionProblem = MutableStateFlow<WatchEnd?>(null)

    init {
        require(maxGuests == null || maxGuests >= 0)
    }

    override val selfId: String get() = identity.id

    override val events: Flow<HostEvent> = flow {
        for (event in eventQueue) {
            if (event is HostEvent.Frame) frameSlots.release()
            emit(event)
        }
    }

    /** Port currently accepting watch connections, or null when the listener is closed. */
    public val port: StateFlow<Int?> = boundPort.asStateFlow()

    /** Guests waiting for the host's answer to the displayed code. */
    public val requests: StateFlow<List<JoinRequest>> = pendingRequests.asStateFlow()

    /** Guests that have completed admission. */
    public val participants: StateFlow<List<WatchPeer>> = admittedPeers.asStateFlow()

    /** Which side needed to update in the latest join refused for its protocol version. */
    public val versionFailure: StateFlow<WatchEnd?> = versionProblem.asStateFlow()

    /** Opens the session listener, using a free port if the preferred one is busy. */
    public suspend fun open(): Unit = withContext(ioDispatcher) {
        synchronized(lock) {
            check(!ending) { "Watch session has ended" }
            if (server != null) return@withContext
            val tls = syncTls(identity)
            val listener = try {
                tls.syncServerSocket(preferredPort)
            } catch (_: BindException) {
                tls.syncServerSocket(0)
            }
            listener.needClientAuth = true
            server = listener
            boundPort.value = listener.localPort
            scheduleIdle()
            scope.launch { listen(listener) }
        }
    }

    /** Issues an independent invitation for the currently open session. */
    public suspend fun invite(): WatchInvite = withContext(ioDispatcher) {
        val addresses = localNetwork()
        synchronized(lock) {
            val listenerPort = checkNotNull(server) { "Watch session is closed" }.localPort
            val now = clock()
            invites.values.removeAll { it <= now }
            val token = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(newNonce())
            val expiry = now + INVITE_TTL_MILLIS
            invites[token] = expiry
            WatchInvite(
                watchFingerprint(identity.certificate),
                token,
                expiry,
                name,
                addresses.map { if (':' in it.address) "[${it.address}]:$listenerPort" else "${it.address}:$listenerPort" },
            )
        }
    }

    /** Accepts the corresponding comparison request. */
    public fun accept(id: String) {
        answer(id, true)
    }

    /** Declines the corresponding comparison request. */
    public fun decline(id: String) {
        answer(id, false)
    }

    /** Removes a guest and closes its link. */
    override fun remove(id: String) {
        val connection = synchronized(lock) { admitted[id] } ?: return
        scope.launch { connection.finish("removed") }
    }

    override suspend fun send(to: String, frame: JsonObject) {
        val connection = synchronized(lock) { admitted[to].takeUnless { ending } } ?: return
        sendFrame(connection, frame)
    }

    override suspend fun broadcast(frame: JsonObject): Unit = withContext(ioDispatcher) {
        val peers = synchronized(lock) { if (ending) emptyList() else admitted.values.toList() }
        peers.map { connection -> launch { sendFrame(connection, frame) } }.joinAll()
    }

    /** Closes the listener and every connection, then completes [events]. */
    public suspend fun end() {
        endSession()
    }

    private suspend fun sendFrame(connection: WatchConnection, frame: JsonObject): Unit = withContext(ioDispatcher) {
        try {
            connection.send(frame)
        } catch (_: IOException) {
            if (!connection.isFinishing) connection.close()
        }
    }

    private fun answer(id: String, accepted: Boolean) {
        synchronized(lock) {
            if (pending[id]?.answer?.complete(accepted) == true) publishRequests()
        }
    }

    private fun publishRequests() {
        pendingRequests.value = pending.values.filterNot { it.answer.isCompleted }.map { it.request }
    }

    private suspend fun listen(listener: SSLServerSocket) {
        try {
            while (!listener.isClosed) register(listener.accept() as SSLSocket)
        } catch (_: IOException) {
            if (!listener.isClosed) endSession()
        }
    }

    private fun register(socket: SSLSocket) {
        val connection = WatchConnection(socket)
        synchronized(lock) {
            if (ending) {
                connection.close()
                return
            }
            // why: closing an evicted TLS socket can block on its reader, which must not stall the accept loop
            val slot = slots.hold(socket.inetAddress.hostAddress.orEmpty()) { scope.launch { connection.close() } }
            val job = scope.launch(start = CoroutineStart.LAZY) { receive(connection, slot) }
            connections[connection] = job
            job.start()
        }
    }

    private suspend fun receive(connection: WatchConnection, slot: UnadmittedSlots.Slot) {
        try {
            val peer = connection.deadline(timeouts.handshakeMillis, notifyPeer = true) {
                val guest = greet(connection)
                // why: past the single-use token the guest no longer competes for the unadmitted slots, so a tokenless flood cannot evict it mid-comparison
                slots.release(slot)
                val code = connection.listenerCode(identity.certificate)
                val request = request(guest, code, connection)
                connection.compareCode(request.answer, WatchEnd.DECLINED, WatchEnd.MISMATCH)
                admit(guest, connection, slot)
                guest
            }
            connection.receiveSession(timeouts) { frame ->
                if (!frameSlots.tryAcquire()) throw IOException("Watch session receiver is too slow")
                if (eventQueue.trySend(HostEvent.Frame(peer.id, frame)).isFailure) frameSlots.release()
            }
        } catch (e: WatchFailure) {
            if (e.reason == WatchEnd.TOO_OLD_HERE || e.reason == WatchEnd.TOO_OLD_THERE) versionProblem.value = e.reason
        } catch (_: IOException) {
            // Peer left or the socket failed.
        } catch (_: IllegalArgumentException) {
            // Malformed handshake encoding or JSON.
        } finally {
            connection.close()
            slots.release(slot)
            synchronized(lock) { forget(connection) }
        }
    }

    private fun greet(connection: WatchConnection): WatchPeer {
        connection.handshake()
        val hello = connection.expect<WatchMessage.Hello>()
        val valid = synchronized(lock) { (invites.remove(hello.token) ?: Long.MIN_VALUE) > clock() }
        if (hello.protocol < MIN_WATCH_PROTOCOL) reject(connection, "version", WatchEnd.TOO_OLD_THERE)
        if (!valid) reject(connection, "invite")
        if (synchronized(lock) { isFull() }) reject(connection, "full")
        connection.write(WatchMessage.Hello(protocol, name))
        return WatchPeer(connection.id, hello.name.watchName())
    }

    private fun reject(connection: WatchConnection, reason: String, localReason: WatchEnd = reason.toWatchEnd()): Nothing {
        connection.write(WatchMessage.Bye(reason))
        throw WatchFailure(localReason)
    }

    private fun request(peer: WatchPeer, code: String, connection: WatchConnection): Pending = synchronized(lock) {
        if (ending || peer.id in pending) throw IOException("Watch comparison unavailable")
        Pending(JoinRequest(peer.id, peer.name, code), connection).also {
            pending[peer.id] = it
            publishRequests()
        }
    }

    private fun admit(peer: WatchPeer, connection: WatchConnection, slot: UnadmittedSlots.Slot) {
        val reserved = synchronized(lock) {
            if (ending) throw WatchFailure(WatchEnd.HOST_ENDED)
            !isFull() && admitting.add(peer.id)
        }
        if (!reserved) reject(connection, "full")

        try {
            // why: the session can send as soon as it sees Joined, so admission must be the first frame the guest sees
            connection.write(WatchMessage.Admitted(selfId, name))
            synchronized(lock) {
                if (ending || connection.isFinishing || connection.closed.isCompleted) throw WatchFailure(WatchEnd.HOST_ENDED)
                slots.release(slot)
                admitting.remove(peer.id)
                admitted[peer.id] = connection
                admittedPeers.value += peer
                idleJob?.cancel()
                idleJob = null
                eventQueue.trySend(HostEvent.Joined(peer))
            }
        } finally {
            synchronized(lock) { admitting.remove(peer.id) }
        }
    }

    private fun isFull(): Boolean = maxGuests != null && admitted.size + admitting.size >= maxGuests

    private fun forget(connection: WatchConnection) {
        connections.remove(connection)
        if (pending.values.removeAll { it.connection === connection }) publishRequests()
        val peer = admitted.entries.firstOrNull { it.value === connection } ?: return
        admitted.remove(peer.key)
        admittedPeers.value = admittedPeers.value.filterNot { it.id == peer.key }
        eventQueue.trySend(HostEvent.Left(peer.key))
        if (!ending && admitted.isEmpty()) scheduleIdle()
    }

    private fun scheduleIdle() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(timeouts.idleMillis)
            endSession(currentCoroutineContext().job)
        }
    }

    private suspend fun endSession(idleTimer: Job? = null): Unit = withContext(NonCancellable + ioDispatcher) {
        val closing = synchronized(lock) {
            if (idleTimer != null && (idleJob !== idleTimer || admitted.isNotEmpty())) return@withContext
            if (ending) {
                null
            } else {
                ending = true
                runCatching { server?.close() }
                server = null
                boundPort.value = null
                invites.clear()
                connections.toMap()
            }
        }
        if (closing == null) {
            closed.await()
        } else {
            closing.keys.map { connection -> launch { connection.finish("ended") } }.joinAll()
            closing.values.joinAll()
            eventQueue.close()
            closed.complete(Unit)
            scope.cancel()
        }
    }

    private class Pending(val request: JoinRequest, val connection: WatchConnection, val answer: CompletableDeferred<Boolean> = CompletableDeferred())
}
