package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import okio.IOException

private const val REJECTION_BUFFER = 16

/** Follows the host's snapshots and estimates its clock until [link]'s connection ends. */
public class SessionGuest(
    private val link: GuestLink,
    private val clock: () -> Long,
    scope: CoroutineScope,
    pingBurst: Int = 5,
    burstGapMillis: Long = 200,
    pingEveryMillis: Long = 30_000,
) {
    private val mutableState = MutableStateFlow<SessionState?>(null)

    // why: a slow collector must not hold up the receive loop, so the oldest unread rejection is dropped instead
    private val mutableRejections = MutableSharedFlow<RejectReason>(extraBufferCapacity = REJECTION_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val estimator = ClockEstimator()
    private val offset = MutableStateFlow<Long?>(null)

    /** The newest snapshot from the host, or null before the first one. */
    public val state: StateFlow<SessionState?> = mutableState.asStateFlow()

    /** Reasons the host rejected this guest's commands. */
    public val rejections: SharedFlow<RejectReason> = mutableRejections.asSharedFlow()

    init {
        require(pingBurst >= 0)
        require(burstGapMillis >= 0)
        require(pingEveryMillis > 0)
    }

    // why: a ping can encounter a closed connection immediately and needs the job already assigned to cancel it
    private val runtime = scope.launch(start = CoroutineStart.LAZY) {
        val pings = launch { ping(pingBurst, burstGapMillis, pingEveryMillis) }
        try {
            link.frames.collect(::receive)
        } finally {
            pings.cancel()
        }
    }

    init {
        runtime.start()
    }

    /** This guest's estimate of host time, or null until a clock sample is available. */
    public fun sessionNow(): Long? = offset.value?.let { clock() + it }

    /** Proposes a command. The snapshot changes only when the host sends a newer one. */
    public suspend fun command(c: Command): Unit = send(SessionMessage.Propose(c))

    /** Reports this guest's readiness to the host. */
    public suspend fun ready(r: Readiness): Unit = send(SessionMessage.Ready(r))

    /** Reports whether this guest's stream can reach the session's live distance. */
    public suspend fun liveReachable(reachable: Boolean): Unit = send(SessionMessage.LiveStatus(reachable))

    /** Reports this guest's probe of a shared queue entry or suggestion. */
    public suspend fun probe(entryId: Long, failure: LoadFailure?): Unit = send(SessionMessage.ProbeResult(entryId, failure))

    private suspend fun send(message: SessionMessage) {
        if (!runtime.isActive) return
        try {
            link.send(message.toFrame())
        } catch (_: IOException) {
            runtime.cancel()
        }
    }

    private fun receive(frame: JsonObject) {
        val receivedAt = clock()
        when (val message = sessionMessageOf(frame)) {
            is SessionMessage.State -> {
                val previous = mutableState.value
                if (previous == null || message.state.revision > previous.revision) mutableState.value = message.state
            }

            is SessionMessage.Reject -> mutableRejections.tryEmit(message.reason)

            is SessionMessage.ClockPong -> {
                estimator.add(message.t0, message.t1, message.t2, receivedAt)
                offset.value = estimator.offsetMillis
            }

            else -> Unit
        }
    }

    private suspend fun ping(burst: Int, gapMillis: Long, intervalMillis: Long) {
        repeat(burst) { index ->
            if (index > 0) delay(gapMillis)
            send(SessionMessage.ClockPing(clock()))
        }
        while (true) {
            delay(intervalMillis)
            send(SessionMessage.ClockPing(clock()))
        }
    }
}
