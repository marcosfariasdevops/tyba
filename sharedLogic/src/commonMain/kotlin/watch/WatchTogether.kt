package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The session currently owned by the library. */
public sealed interface ActiveWatch {
    /** This device created the session and listens for guests. */
    public data class Hosting(val host: WatchHost) : ActiveWatch

    /** This device is joining or following a host. */
    public data class Guesting(val guest: WatchGuest) : ActiveWatch
}

/** Owns one watch session at a time for the lifetime of the library. */
public class WatchTogether internal constructor(
    private val name: String,
    private val clock: () -> Long,
    /** The platform's TLS sockets, for each session's host or guest. */
    private val sockets: SyncSockets,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val probe: WatchProbe? = null,
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lifecycle = Mutex()
    private val stateLock = newLock()
    private var closed = false
    private val current = MutableStateFlow<ActiveWatch?>(null)
    private val control = MutableStateFlow<SessionControl?>(null)

    /** The open host or joining/admitted guest, if any. */
    public val active: StateFlow<ActiveWatch?> = current.asStateFlow()

    /** The session this device takes part in: set once hosting, or once a guest is admitted; null otherwise. */
    public val session: StateFlow<SessionControl?> = control.asStateFlow()

    /** Whether this platform can host or join a session at all ([SyncSockets.available]); without it [host] and [join] fail. */
    public val available: Boolean get() = sockets.available

    init {
        if (probe != null) {
            scope.launch {
                control.collectLatest { session ->
                    if (session == null) return@collectLatest
                    session.state.collect { state ->
                        val snapshot = state ?: return@collect
                        val pending = buildList {
                            snapshot.queue.forEach { entry -> if (!entry.availability.containsKey(session.selfId)) add(entry.id to entry.item) }
                            snapshot.suggestions.forEach { suggestion -> if (!suggestion.availability.containsKey(session.selfId)) add(suggestion.id to suggestion.item) }
                        }
                        for ((id, item) in pending) {
                            if (control.value !== session) return@collect
                            session.probe(id, probe.probe(item))
                        }
                    }
                }
            }
        }
    }

    /** Ends any previous session and opens a new host. */
    public suspend fun host(): WatchHost = withContext(NonCancellable + ioDispatcher) {
        ensureOpen()
        lifecycle.withLock {
            ensureOpen()
            endActive()
            val host = WatchHost(name, sockets, clock = clock, ioDispatcher = ioDispatcher)
            host.open()
            val session = ActiveWatch.Hosting(host)
            if (!own(session, host.closed)) {
                host.shutdown()
                check(false) { "WatchTogether is closed" }
            }
            stateLock.withLock {
                if (!closed) control.value = HostControl(SessionHost(host, name, clock, scope), host.selfId, clock)
            }
            host
        }
    }

    /** Ends any previous session and starts joining the invitation. */
    public suspend fun join(invite: WatchInvite, name: String): WatchGuest = withContext(NonCancellable + ioDispatcher) {
        ensureOpen()
        lifecycle.withLock {
            ensureOpen()
            endActive()
            val guest = WatchGuest(sockets, ioDispatcher = ioDispatcher)
            guest.join(invite, name)
            val session = ActiveWatch.Guesting(guest)
            if (!own(session, guest.closed)) {
                guest.shutdown()
                check(false) { "WatchTogether is closed" }
            }
            scope.launch {
                val joined = guest.state.first { it is JoinState.Joined || it is JoinState.Ended } as? JoinState.Joined ?: return@launch
                // why: the guest may have left, or another session started, while the join finished
                lifecycle.withLock {
                    stateLock.withLock {
                        if (!closed && current.value === session) control.value = GuestControl(SessionGuest(joined.link, clock, scope), joined.link.selfId)
                    }
                }
            }
            guest
        }
    }

    /** Ends the hosted session or leaves it as a guest. */
    public suspend fun end() {
        lifecycle.withLock { endActive() }
    }

    /** Ends the expected session if it is still active. */
    public suspend fun end(expected: ActiveWatch) {
        lifecycle.withLock {
            val active = stateLock.withLock { current.value === expected }
            if (active) endActive()
        }
    }

    /** Cancels this instance's scope permanently; [end] keeps it reusable for future sessions. */
    public override fun close() {
        val session = stateLock.withLock {
            closed = true
            val active = current.value
            current.value = null
            control.value = null
            active
        }
        when (session) {
            is ActiveWatch.Hosting -> session.host.shutdown()
            is ActiveWatch.Guesting -> session.guest.shutdown()
            null -> {}
        }
        scope.cancel()
    }

    private fun ensureOpen() {
        check(scope.isActive && !stateLock.withLock { closed }) { "WatchTogether is closed" }
    }

    private suspend fun endActive() {
        val session = stateLock.withLock { current.value }
        when (session) {
            is ActiveWatch.Hosting -> session.host.end()
            is ActiveWatch.Guesting -> session.guest.leave()
            null -> return
        }
        stateLock.withLock {
            if (current.value === session) {
                current.value = null
                control.value = null
            }
        }
    }

    private fun own(session: ActiveWatch, sessionClosed: CompletableDeferred<Unit>): Boolean {
        val installed = stateLock.withLock {
            if (closed) {
                false
            } else {
                current.value = session
                true
            }
        }
        if (!installed) return false
        scope.launch {
            sessionClosed.await()
            lifecycle.withLock {
                stateLock.withLock {
                    if (current.value === session) {
                        current.value = null
                        control.value = null
                    }
                }
            }
        }
        return true
    }
}
