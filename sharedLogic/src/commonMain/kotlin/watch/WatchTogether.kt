package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lifecycle = Mutex()
    private val current = MutableStateFlow<ActiveWatch?>(null)

    /** The open host or joining/admitted guest, if any. */
    public val active: StateFlow<ActiveWatch?> = current.asStateFlow()

    /** Ends any previous session and opens a new host. */
    public suspend fun host(): WatchHost = withContext(NonCancellable + ioDispatcher) {
        lifecycle.withLock {
            endActive()
            val host = WatchHost(name, clock = clock, ioDispatcher = ioDispatcher)
            host.open()
            own(ActiveWatch.Hosting(host), host.closed)
            host
        }
    }

    /** Ends any previous session and starts joining the invitation. */
    public suspend fun join(invite: WatchInvite, name: String): WatchGuest = withContext(NonCancellable + ioDispatcher) {
        lifecycle.withLock {
            endActive()
            val guest = WatchGuest(ioDispatcher = ioDispatcher)
            guest.join(invite, name)
            own(ActiveWatch.Guesting(guest), guest.closed)
            guest
        }
    }

    /** Ends the hosted session or leaves it as a guest. */
    public suspend fun end() {
        lifecycle.withLock { endActive() }
    }

    private suspend fun endActive() {
        when (val session = current.value) {
            is ActiveWatch.Hosting -> session.host.end()
            is ActiveWatch.Guesting -> session.guest.leave()
            null -> return
        }
        current.value = null
    }

    private fun own(session: ActiveWatch, closed: CompletableDeferred<Unit>) {
        current.value = session
        scope.launch {
            closed.await()
            current.compareAndSet(session, null)
        }
    }
}
