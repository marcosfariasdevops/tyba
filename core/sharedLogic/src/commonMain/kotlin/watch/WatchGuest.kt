package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdentity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okio.IOException
import kotlin.time.TimeSource

/** Why a watch join or an admitted session finished on the guest. */
public enum class WatchEnd {
    UNREACHABLE,
    WRONG_HOST,
    INVITE_REFUSED,
    DECLINED,
    MISMATCH,
    TIMEOUT,
    TOO_OLD_HERE,
    TOO_OLD_THERE,
    FULL,
    REMOVED,
    HOST_ENDED,
    CONNECTION_LOST,
    LEFT,
}

/** The current step of joining and participating in one watch session. */
public sealed interface JoinState {
    /** Trying one address from the invitation. */
    public data class Connecting(val address: String) : JoinState

    /** Compare this code with the one displayed on the host. */
    public data class Compare(val code: String, val hostName: String) : JoinState

    /** This guest confirmed the code and is waiting for admission. */
    public data object Waiting : JoinState

    /** Both sides agreed and the host admitted this guest. */
    public data class Joined(val link: GuestLink) : JoinState

    /** The attempt or session has ended. */
    public data class Ended(val reason: WatchEnd) : JoinState
}

/** A single attempt to join a watch session using a new temporary identity. */
public class WatchGuest internal constructor(
    /** The platform's TLS sockets. */
    private val sockets: SyncSockets,
    private val timeouts: WatchTimeouts = WatchTimeouts(),
    private val protocol: Int = WATCH_PROTOCOL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Creates a guest ready to make one join attempt. */
    public constructor(sockets: SyncSockets) : this(sockets, timeouts = WatchTimeouts())

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = newLock()
    private val status = MutableStateFlow<JoinState>(JoinState.Ended(WatchEnd.LEFT))
    private val answer = CompletableDeferred<Boolean>()
    private var connection: WatchConnection? = null
    private var worker: Job? = null
    private var leaving = false
    internal val closed = CompletableDeferred<Unit>()

    /** Progress, code comparison, admitted link or reason the session is over. */
    public val state: StateFlow<JoinState> = status.asStateFlow()

    /** Starts dialing the invite. Observe [state] to compare codes and obtain the link. */
    public suspend fun join(invite: WatchInvite, name: String): Unit = withContext(ioDispatcher) {
        lock.withLock {
            check(worker == null && !leaving) { "This watch guest has already been used" }
            status.value = JoinState.Connecting(invite.addresses.firstOrNull().orEmpty())
            worker = scope.launch { runSession(invite, name.watchName()) }
        }
    }

    /** Reports whether the code matches the one shown on the host. */
    public fun confirm(accepted: Boolean) {
        if (status.value is JoinState.Compare) answer.complete(accepted)
    }

    // why: close() is synchronous; drop the connection, cancel the join/session and settle the state as left
    internal fun shutdown() {
        var link: WatchConnection? = null
        var job: Job? = null
        val active = lock.withLock {
            if (!leaving && !closed.isCompleted) {
                leaving = true
                link = connection
                job = worker
                true
            } else {
                false
            }
        }
        if (active) {
            link?.close()
            job?.cancel()
            lock.withLock {
                connection = null
                if (!closed.isCompleted) {
                    status.value = JoinState.Ended(WatchEnd.LEFT)
                    closed.complete(Unit)
                }
            }
        }
        scope.cancel()
    }

    /** Leaves an admitted session or cancels the join attempt. */
    public suspend fun leave(): Unit = withContext(NonCancellable + ioDispatcher) {
        val leavingSession: Pair<Job?, WatchConnection?>? = lock.withLock {
            if (leaving || closed.isCompleted) {
                null
            } else {
                leaving = true
                worker to connection
            }
        }
        if (leavingSession == null) {
            closed.await()
        } else {
            val (job, link) = leavingSession
            link?.finish("left")
            job?.cancelAndJoin()
            if (!closed.isCompleted) finish(WatchEnd.LEFT)
        }
    }

    private suspend fun runSession(invite: WatchInvite, name: String) {
        var reason = WatchEnd.CONNECTION_LOST
        var link: ConnectedGuest? = null
        try {
            val started = TimeSource.Monotonic.markNow()
            val timeLeft = { timeouts.handshakeMillis - started.elapsedNow().inWholeMilliseconds }
            val identity = DeviceIdentity.generate()
            val host = connect(invite, identity, timeLeft)
            val remaining = timeLeft()
            if (remaining <= 0) throw WatchFailure(WatchEnd.TIMEOUT)
            link = host.deadline(remaining) { greet(host, invite, identity, name) }
            status.value = JoinState.Joined(link)
            reason = host.receiveSession(timeouts, link::receive)
        } catch (e: WatchFailure) {
            reason = e.reason
        } catch (_: IOException) {
            // The socket closed or sent a frame outside the protocol.
        } catch (_: IllegalArgumentException) {
            // Malformed handshake encoding or JSON.
        } finally {
            link?.close()
            finish(reason)
        }
    }

    private suspend fun connect(invite: WatchInvite, identity: DeviceIdentity, timeLeft: () -> Long): WatchConnection {
        val tls = sockets.tls(identity)
        var wrongHost = false
        for (address in invite.addresses) {
            val target = watchAddress(address) ?: continue
            val remaining = timeLeft()
            if (remaining <= 0) throw WatchFailure(WatchEnd.TIMEOUT)
            status.value = JoinState.Connecting(address)
            val socket = tls.syncSocket()
            val candidate = WatchConnection(socket)
            lock.withLock {
                if (leaving) {
                    candidate.close()
                    throw WatchFailure(WatchEnd.LEFT)
                }
                connection = candidate
            }
            try {
                candidate.deadline(minOf(remaining, timeouts.connectMillis.toLong())) {
                    socket.connect(target, timeouts.connectMillis)
                    candidate.handshake()
                }
                if (watchFingerprint(candidate.certificate) == invite.fingerprint) return candidate
                wrongHost = true
            } catch (_: IOException) {
                // Try the next address when this one cannot establish TLS.
            }
            candidate.close()
        }
        throw WatchFailure(
            when {
                wrongHost -> WatchEnd.WRONG_HOST
                timeLeft() <= 0 -> WatchEnd.TIMEOUT
                else -> WatchEnd.UNREACHABLE
            },
        )
    }

    private suspend fun greet(host: WatchConnection, invite: WatchInvite, identity: DeviceIdentity, name: String): ConnectedGuest {
        host.write(WatchMessage.Hello(protocol, name, invite.token))
        val hello = host.expect<WatchMessage.Hello>()
        if (hello.protocol < MIN_WATCH_PROTOCOL) {
            host.write(WatchMessage.Bye("version"))
            throw WatchFailure(WatchEnd.TOO_OLD_THERE)
        }
        val code = host.dialerCode(identity.certificate)
        status.value = JoinState.Compare(code, hello.name.watchName())
        host.compareCode(answer, WatchEnd.MISMATCH, WatchEnd.DECLINED) { status.value = JoinState.Waiting }
        val admitted = host.expect<WatchMessage.Admitted>()
        if (admitted.hostId != host.id) throw WatchFailure(WatchEnd.WRONG_HOST)
        return ConnectedGuest(identity.id, admitted.hostId, host, ioDispatcher)
    }

    private suspend fun finish(reason: WatchEnd) {
        withContext(NonCancellable) {
            lock.withLock {
                connection?.close()
                connection = null
                status.value = JoinState.Ended(if (leaving) WatchEnd.LEFT else reason)
                closed.complete(Unit)
            }
        }
        scope.cancel()
    }
}

private class ConnectedGuest(
    override val selfId: String,
    override val hostId: String,
    private val connection: WatchConnection,
    private val ioDispatcher: CoroutineDispatcher,
) : GuestLink {
    private val queue = Channel<JsonObject>(64)

    override val frames: Flow<JsonObject> = queue.receiveAsFlow()

    override suspend fun send(frame: JsonObject): Unit = withContext(ioDispatcher) { connection.send(frame) }

    fun receive(frame: JsonObject) {
        if (queue.trySend(frame).isFailure) throw IOException("Watch session receiver is too slow")
    }

    fun close() {
        queue.close()
    }
}
