package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * One participant's handle on the open session, the same for the host and a guest: what the player, the readers and the session UI use
 * (docs/watch-together.md). A command goes to the host, which applies or rejects it; [state] changes only when the host publishes.
 */
public interface SessionControl {
    /** This participant's id in [SessionState.participants]. */
    public val selfId: String

    /** The host's latest snapshot; null on a guest until the first one arrives. */
    public val state: StateFlow<SessionState?>

    /** Why the host refused one of this participant's commands. */
    public val rejections: Flow<RejectReason>

    /** The session clock (the host's), or null on a guest before its first clock sample. */
    public fun sessionNow(): Long?

    public suspend fun command(c: Command)

    /** This participant's readiness for the current item. */
    public suspend fun ready(r: Readiness)

    /** Tells the host whether this device can reach the session's live edge distance; false shows the live warning. */
    public suspend fun liveReachable(reachable: Boolean) {}

    /** Reports this device's probe of a shared queue entry or suggestion; null failure means it can load it. */
    public suspend fun probe(entryId: Long, failure: LoadFailure?) {}
}

/** Whether this participant holds the host role now. */
public val SessionControl.isHost: Boolean get() = state.value?.hostId == selfId

private const val LOCAL_REJECTIONS = 16

internal class HostControl(private val host: SessionHost, override val selfId: String, private val clock: () -> Long) : SessionControl {
    // why: the host's own commands are refused locally, so the reasons come from here rather than from a frame
    private val rejected = MutableSharedFlow<RejectReason>(extraBufferCapacity = LOCAL_REJECTIONS, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override val state: StateFlow<SessionState?> = host.state
    override val rejections: Flow<RejectReason> = rejected.asSharedFlow()

    override fun sessionNow(): Long = clock()

    override suspend fun command(c: Command) {
        (host.command(c) as? Outcome.Rejected)?.let { rejected.tryEmit(it.reason) }
    }

    override suspend fun ready(r: Readiness): Unit = host.ready(r)

    override suspend fun liveReachable(reachable: Boolean): Unit = host.liveReachable(reachable)

    override suspend fun probe(entryId: Long, failure: LoadFailure?): Unit = host.probe(entryId, failure)
}

internal class GuestControl(private val guest: SessionGuest, override val selfId: String) : SessionControl {
    override val state: StateFlow<SessionState?> = guest.state
    override val rejections: Flow<RejectReason> = guest.rejections

    override fun sessionNow(): Long? = guest.sessionNow()

    override suspend fun command(c: Command): Unit = guest.command(c)

    override suspend fun ready(r: Readiness): Unit = guest.ready(r)

    override suspend fun liveReachable(reachable: Boolean): Unit = guest.liveReachable(reachable)

    override suspend fun probe(entryId: Long, failure: LoadFailure?): Unit = guest.probe(entryId, failure)
}
