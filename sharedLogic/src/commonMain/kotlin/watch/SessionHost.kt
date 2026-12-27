package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owns the session snapshot and orders local and remote changes until [link]'s events complete. */
public class SessionHost(
    private val link: HostLink,
    hostName: String,
    private val clock: () -> Long,
    scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(
        SessionState(revision = 0, hostId = link.selfId, participants = listOf(Participant(link.selfId, hostName, Readiness.Ready))),
    )
    private val mutex = Mutex()

    /** The latest authoritative snapshot, including the host's own participant entry. */
    public val state: StateFlow<SessionState> = mutableState.asStateFlow()

    private val runtime = scope.launch {
        link.events.collect { event ->
            // why: a pong must account for the time the event spent waiting for a local change
            val receivedAt = clock()
            mutex.withLock { receive(event, receivedAt) }
        }
    }

    /** Applies the host's own command in the same order as guest changes. */
    public suspend fun command(c: Command): Outcome = mutex.withLock {
        runtime.ensureActive()
        applyCommand(link.selfId, c)
    }

    /** Updates the host's own readiness for the open item. */
    public suspend fun ready(r: Readiness): Unit = mutex.withLock {
        runtime.ensureActive()
        publish(state.value.report(link.selfId, r, clock()))
    }

    /** Records whether the host itself can reach its live distance. */
    public suspend fun liveReachable(reachable: Boolean): Unit = mutex.withLock {
        runtime.ensureActive()
        publish(state.value.withLiveReach(link.selfId, reachable))
    }

    /** Records the host's own probe of a queue entry or suggestion. */
    public suspend fun probe(entryId: Long, failure: LoadFailure?): Unit = mutex.withLock {
        runtime.ensureActive()
        publish(state.value.withAvailability(link.selfId, entryId, failure))
    }

    private suspend fun receive(event: HostEvent, receivedAt: Long) {
        when (event) {
            is HostEvent.Joined -> publish(state.value.joined(event.peer, receivedAt))
            is HostEvent.Left -> publish(state.value.left(event.id, receivedAt))
            is HostEvent.Frame -> receiveFrame(event, receivedAt)
        }
    }

    private suspend fun receiveFrame(event: HostEvent.Frame, receivedAt: Long) {
        when (val message = sessionMessageOf(event.frame)) {
            is SessionMessage.Propose -> {
                val result = applyCommand(event.from, message.command)
                if (result is Outcome.Rejected) {
                    link.send(event.from, SessionMessage.Reject(result.reason, state.value.revision).toFrame())
                }
            }

            is SessionMessage.Ready -> publish(state.value.report(event.from, message.readiness, receivedAt))

            is SessionMessage.ClockPing -> link.send(event.from, SessionMessage.ClockPong(message.t0, receivedAt, clock()).toFrame())

            is SessionMessage.LiveStatus -> publish(state.value.withLiveReach(event.from, message.reachable))

            is SessionMessage.ProbeResult -> publish(state.value.withAvailability(event.from, message.entryId, message.failure))

            else -> Unit
        }
    }

    private suspend fun applyCommand(sender: String, command: Command): Outcome {
        val result = state.value.apply(sender, command, clock())
        if (result is Outcome.Applied) {
            if (command is Command.RemoveGuest) link.remove(command.participantId)
            publish(result.state)
        }
        return result
    }

    private suspend fun publish(next: SessionState) {
        // why: a report that changed nothing returns the same snapshot, and guests ignore a revision they already hold
        if (next == state.value) return
        mutableState.value = next
        link.broadcast(SessionMessage.State(next).toFrame())
    }
}
