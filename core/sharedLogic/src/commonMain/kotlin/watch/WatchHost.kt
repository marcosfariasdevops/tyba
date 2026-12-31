package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdentity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.TlsListener
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.TlsSocket
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.UnadmittedSlots
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.localNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.newNonce
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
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
import okio.IOException
import kotlin.io.encoding.Base64
import kotlin.time.Clock

/** A guest asking for admission, with the code both people compare. */
public data class JoinRequest(val id: String, val name: String, val code: String)

private const val QUEUED_SESSION_FRAMES = 64

/** Listener and admitted links for one watch session. Each instance has its own temporary identity. */
public class WatchHost internal constructor(
    hostName: String,
    /** The platform's TLS sockets. */
    private val sockets: SyncSockets,
    private val preferredPort: Int = WATCH_PORT,
    private val maxGuests: Int? = null,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeouts: WatchTimeouts = WatchTimeouts(),
    private val protocol: Int = WATCH_PROTOCOL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : HostLink {
    /** Creates a session host with an optional admission cap. */
    public constructor(hostName: String, sockets: SyncSockets, maxGuests: Int? = null) : this(hostName, sockets, preferredPort = WATCH_PORT, maxGuests = maxGuests)

    private val identity = DeviceIdentity.generate()
    private val name = hostName.watchName()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = newLock()
    private val slots = UnadmittedSlots()
    private val invites = mutableMapOf<String, Long>()
    private val connections = mutableMapOf<WatchConnection, Job>()
    private val admitted = mutableMapOf<String, WatchConnection>()
    private val admitting = mutableSetOf<String>()
    private val pending = mutableMapOf<String, Pending>()
    private val eventQueue = Channel<HostEvent>(Channel.UNLIMITED)
    private val frameSlots = Semaphore(QUEUED_SESSION_FRAMES)
    private var server: TlsListener? = null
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
        lock.withLock {
            check(!ending) { "Watch session has ended" }
            if (server == null) {
                val tls = sockets.tls(identity)
                val listener = tls.watchListener(preferredPort)
                server = listener
                boundPort.value = listener.localPort
                scheduleIdle()
                scope.launch { listen(listener) }
            }
        }
    }

    /** Issues an independent invitation for the currently open session. */
    public suspend fun invite(): WatchInvite = withContext(ioDispatcher) {
        val addresses = localNetwork()
        lock.withLock {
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
        val connection = lock.withLock { admitted[id] } ?: return
        scope.launch { connection.finish("removed") }
    }

    override suspend fun send(to: String, frame: JsonObject) {
        val connection = lock.withLock { admitted[to].takeUnless { ending } } ?: return
        sendFrame(connection, frame)
    }

    override suspend fun broadcast(frame: JsonObject): Unit = withContext(ioDispatcher) {
        val peers = lock.withLock { if (ending) emptyList() else admitted.values.toList() }
        peers.map { connection -> launch { sendFrame(connection, frame) } }.joinAll()
    }

    /** Closes the listener and every connection, then completes [events]. */
    public suspend fun end() {
        endSession()
    }

    // why: close() is synchronous; cancel the listener, connections and scope without waiting for goodbyes
    internal fun shutdown() {
        val closing = lock.withLock {
            if (!ending) {
                ending = true
                val _ = runCatching { server?.close() }
                server = null
                boundPort.value = null
                invites.clear()
            }
            connections.toMap()
        }
        closing.keys.forEach { val _ = runCatching { it.close() } }
        eventQueue.close()
        closed.complete(Unit)
        scope.cancel()
    }

    private suspend fun sendFrame(connection: WatchConnection, frame: JsonObject): Unit = withContext(ioDispatcher) {
        try {
            connection.send(frame)
        } catch (_: IOException) {
            if (!connection.isFinishing) connection.close()
        }
    }

    private fun answer(id: String, accepted: Boolean) {
        lock.withLock {
            if (pending[id]?.answer?.complete(accepted) == true) publishRequests()
        }
    }

    private fun publishRequests() {
        pendingRequests.value = pending.values.filterNot { it.answer.isCompleted }.map { it.request }
    }

    private suspend fun listen(listener: TlsListener) {
        try {
            while (!listener.isClosed) register(listener.accept())
        } catch (_: IOException) {
            if (!listener.isClosed) endSession()
        }
    }

    private fun register(socket: TlsSocket) {
        val connection = WatchConnection(socket)
        lock.withLock {
            if (ending) {
                connection.close()
                return@withLock
            }
            // why: closing an evicted TLS socket can block on its reader, which must not stall the accept loop
            val slot = slots.hold(socket.remoteHost.orEmpty()) { scope.launch { connection.close() } }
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
            // why: an end says goodbye on every link and closes it; one closed here before that would tell the guest that the connection was lost
            if (lock.withLock { ending }) withContext(NonCancellable) { connection.closed.await() }
            connection.close()
            slots.release(slot)
            lock.withLock { forget(connection) }
        }
    }

    private fun greet(connection: WatchConnection): WatchPeer {
        connection.handshake()
        val hello = connection.expect<WatchMessage.Hello>()
        val valid = lock.withLock { (invites.remove(hello.token) ?: Long.MIN_VALUE) > clock() }
        if (hello.protocol < MIN_WATCH_PROTOCOL) reject(connection, "version", WatchEnd.TOO_OLD_THERE)
        if (!valid) reject(connection, "invite")
        if (lock.withLock { isFull() }) reject(connection, "full")
        connection.write(WatchMessage.Hello(protocol, name))
        return WatchPeer(connection.id, hello.name.watchName())
    }

    private fun reject(connection: WatchConnection, reason: String, localReason: WatchEnd = reason.toWatchEnd()): Nothing {
        connection.write(WatchMessage.Bye(reason))
        throw WatchFailure(localReason)
    }

    private fun request(peer: WatchPeer, code: String, connection: WatchConnection): Pending = lock.withLock {
        if (ending || peer.id in pending) throw IOException("Watch comparison unavailable")
        Pending(JoinRequest(peer.id, peer.name, code), connection).also {
            pending[peer.id] = it
            publishRequests()
        }
    }

    private fun admit(peer: WatchPeer, connection: WatchConnection, slot: UnadmittedSlots.Slot) {
        val reserved = lock.withLock {
            if (ending) throw WatchFailure(WatchEnd.HOST_ENDED)
            !isFull() && admitting.add(peer.id)
        }
        if (!reserved) reject(connection, "full")

        try {
            // why: the session can send as soon as it sees Joined, so admission must be the first frame the guest sees
            connection.write(WatchMessage.Admitted(selfId, name))
            lock.withLock {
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
            lock.withLock { admitting.remove(peer.id) }
        }
    }

    private fun isFull(): Boolean = maxGuests != null && admitted.size + admitting.size >= maxGuests

    private fun forget(connection: WatchConnection) {
        connections.remove(connection)
        if (pending.values.removeAll { it.connection === connection }) publishRequests()
        // why: the id, not the entry, which Kotlin/Native refuses to read once the map has changed
        val peer = admitted.entries.firstOrNull { it.value === connection }?.key ?: return
        admitted.remove(peer)
        admittedPeers.value = admittedPeers.value.filterNot { it.id == peer }
        eventQueue.trySend(HostEvent.Left(peer))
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
        var staleIdle = false
        val closing: Map<WatchConnection, Job>? = lock.withLock {
            when {
                idleTimer != null && (idleJob !== idleTimer || admitted.isNotEmpty()) -> {
                    staleIdle = true
                    null
                }

                ending -> null

                else -> {
                    ending = true
                    val _ = runCatching { server?.close() }
                    server = null
                    boundPort.value = null
                    invites.clear()
                    connections.toMap()
                }
            }
        }
        if (staleIdle) return@withContext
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
