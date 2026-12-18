package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.seconds

/** A proposed host-authoritative session change. */
@Serializable
public sealed interface Command {
    /** Starts playback from the current position. */
    @Serializable
    @SerialName("s-play")
    public data object Play : Command

    /** Pauses playback at the current position. */
    @Serializable
    @SerialName("s-pause")
    public data object Pause : Command

    /** Moves playback to [positionMillis] within the item. */
    @Serializable
    @SerialName("s-seek")
    public data class Seek(val positionMillis: Long) : Command

    /** Changes playback speed to [rate]. */
    @Serializable
    @SerialName("s-speed")
    public data class Speed(val rate: Double) : Command

    /** Moves the reader to [position]; with [item], to that chapter of the same work first (a turn past the end page). */
    @Serializable
    @SerialName("s-page")
    public data class Page(val position: ReaderPosition, val item: WireItem? = null) : Command

    /** Opens an item at the given playback or reader position; [autoplay] starts it after everyone is ready. */
    @Serializable
    @SerialName("s-open")
    public data class Open(val item: WireItem, val positionMillis: Long = 0, val reader: ReaderPosition? = null, val autoplay: Boolean = false) : Command

    /** Sets whether playback and reader controls are reserved for the host. */
    @Serializable
    @SerialName("s-set-host-only")
    public data class SetHostOnly(val on: Boolean) : Command

    /** Replaces one guest's permissions. */
    @Serializable
    @SerialName("s-guest-permissions")
    public data class SetGuestPermissions(val guestId: String, val permissions: GuestPermissions) : Command

    /** Transfers authority while the creating device continues to route the session. */
    @Serializable
    @SerialName("s-transfer-host")
    public data class TransferHost(val participantId: String) : Command

    /** Requests control on behalf of the sending guest. */
    @Serializable
    @SerialName("s-request-control")
    public data object RequestControl : Command

    /** Answers a pending request from a guest. */
    @Serializable
    @SerialName("s-resolve-control-request")
    public data class ResolveControlRequest(val participantId: String, val resolution: ControlRequestResolution) : Command

    /** Removes an admitted guest from the session. */
    @Serializable
    @SerialName("s-remove-guest")
    public data class RemoveGuest(val participantId: String) : Command

    /** Starts or resumes the countdown without waiting for participants who are not ready yet. */
    @Serializable
    @SerialName("s-start-now")
    public data object StartNow : Command

    /** Sets whether a guest's Pause marks only that guest not ready instead of pausing everyone. */
    @Serializable
    @SerialName("s-set-pause-not-ready")
    public data class SetPauseMakesGuestNotReady(val on: Boolean) : Command

    /** The host's engine resolved the current item as live, with its distance behind the edge and seekable window. */
    @Serializable
    @SerialName("s-set-live")
    public data class SetLive(val edgeDistanceMillis: Long, val windowMillis: Long? = null) : Command

    /** Seeks a live session to [distanceMillis] behind each device's live edge; 0 goes to the live edge on everyone. */
    @Serializable
    @SerialName("s-seek-live")
    public data class SeekLive(val distanceMillis: Long) : Command

    /** Adds a media reference to the shared queue directly (host or an add-to-queue guest). */
    @Serializable
    @SerialName("s-add-queue")
    public data class AddToQueue(val item: WireItem) : Command

    /** Proposes an item for the shared queue when the guest cannot add directly. */
    @Serializable
    @SerialName("s-suggest-queue")
    public data class SuggestToQueue(val item: WireItem) : Command

    /** Accepts or rejects a guest's queue suggestion (host only). */
    @Serializable
    @SerialName("s-resolve-suggestion")
    public data class ResolveSuggestion(val id: Long, val accept: Boolean) : Command

    /** Removes a queue entry other than the current one (host only). */
    @Serializable
    @SerialName("s-remove-queue")
    public data class RemoveQueueEntry(val entryId: Long) : Command

    /** Reorders the shared queue by the full order of entry ids, also used for shuffling (host only). */
    @Serializable
    @SerialName("s-queue-order")
    public data class SetQueueOrder(val order: List<Long>) : Command

    /** Sets what happens after the current item ends (host only). */
    @Serializable
    @SerialName("s-set-repeat")
    public data class SetRepeat(val repeat: SessionRepeat) : Command

    /** Sets whether the host advances to the next queued item when one ends (host only). */
    @Serializable
    @SerialName("s-set-autoplay")
    public data class SetAutoplay(val on: Boolean) : Command

    /** Moves the session to a queued media reference; [autoplay] starts it after everyone is ready. */
    @Serializable
    @SerialName("s-play-entry")
    public data class PlayEntry(val entryId: Long, val autoplay: Boolean = true) : Command
}

/** The host's response to a guest's request for control. */
@Serializable
public enum class ControlRequestResolution { DENY, GRANT_PLAYBACK, TRANSFER_HOST }

/** The host's decision on a command. */
public sealed interface Outcome {
    /** The new authoritative snapshot. */
    public data class Applied(val state: SessionState) : Outcome

    /** The command left the snapshot unchanged. */
    public data class Rejected(val reason: RejectReason) : Outcome
}

/** Why the host rejected a command. */
@Serializable
public enum class RejectReason { HOST_ONLY, NOT_HOST, NO_ITEM, INVALID, NOT_PARTICIPANT, PERMISSION_DENIED }

/** Applies [command] from [sender] at [now] without reading a clock or modifying this snapshot. */
public fun SessionState.apply(sender: String, command: Command, now: Long): Outcome {
    val participant = participants.firstOrNull { it.id == sender } ?: return Outcome.Rejected(RejectReason.NOT_PARTICIPANT)
    val roleRejection = rejectionFor(participant, command)
    if (roleRejection != null) return Outcome.Rejected(roleRejection)
    val updated = when (command) {
        is Command.Open -> {
            if (command.positionMillis < 0 || command.reader?.isValid() == false) return Outcome.Rejected(RejectReason.INVALID)
            val opened = openQueueItem(command.item, sender)
            opened.copy(
                item = command.item,
                positionMillis = command.positionMillis,
                atMillis = now,
                playing = command.autoplay,
                stalled = false,
                reader = command.reader,
                participants = participants.map { it.copy(readiness = Readiness.Loading, liveLimited = false) },
                countdownEndsAtMillis = null,
                bypassed = emptySet(),
                live = false,
                liveEdgeDistanceMillis = 0,
                liveWindowMillis = null,
            )
        }

        is Command.AddToQueue -> {
            if (!command.item.type.isSessionQueueable) return Outcome.Rejected(RejectReason.INVALID)
            if (queue.any { sameQueueItem(it.item, command.item) } || suggestions.any { sameQueueItem(it.item, command.item) }) {
                return Outcome.Rejected(RejectReason.INVALID)
            }
            copy(
                queue = queue + SessionQueueEntry(id = nextQueueId, item = command.item, addedBy = sender),
                nextQueueId = nextQueueId + 1,
            )
        }

        is Command.SuggestToQueue -> {
            if (!command.item.type.isSessionQueueable) return Outcome.Rejected(RejectReason.INVALID)
            if (queue.any { sameQueueItem(it.item, command.item) } || suggestions.any { sameQueueItem(it.item, command.item) }) {
                return Outcome.Rejected(RejectReason.INVALID)
            }
            copy(
                suggestions = suggestions + QueueSuggestion(id = nextQueueId, item = command.item, suggestedBy = sender),
                nextQueueId = nextQueueId + 1,
            )
        }

        is Command.ResolveSuggestion -> {
            val suggestion = suggestions.firstOrNull { it.id == command.id } ?: return Outcome.Rejected(RejectReason.INVALID)
            val remaining = suggestions.filterNot { it.id == command.id }
            if (!command.accept) {
                copy(suggestions = remaining)
            } else {
                if (queue.any { sameQueueItem(it.item, suggestion.item) }) return Outcome.Rejected(RejectReason.INVALID)
                copy(
                    suggestions = remaining,
                    queue = queue + SessionQueueEntry(suggestion.id, suggestion.item, suggestion.suggestedBy, suggestion.availability),
                )
            }
        }

        is Command.RemoveQueueEntry -> {
            if (command.entryId == currentQueueId || queue.none { it.id == command.entryId }) return Outcome.Rejected(RejectReason.INVALID)
            copy(queue = queue.filterNot { it.id == command.entryId })
        }

        is Command.SetQueueOrder -> {
            if (command.order.size != queue.size || command.order.toSet().size != queue.size || command.order.toSet() != queue.map { it.id }.toSet()) {
                return Outcome.Rejected(RejectReason.INVALID)
            }
            val byId = queue.associateBy { it.id }
            copy(queue = command.order.mapNotNull(byId::get))
        }

        is Command.SetRepeat -> copy(repeat = command.repeat)

        is Command.SetAutoplay -> copy(autoplay = command.on)

        is Command.PlayEntry -> {
            val entry = queue.firstOrNull { it.id == command.entryId } ?: return Outcome.Rejected(RejectReason.INVALID)
            copy(
                item = entry.item,
                currentQueueId = entry.id,
                positionMillis = 0,
                atMillis = now,
                playing = command.autoplay,
                stalled = false,
                reader = null,
                participants = participants.map { it.copy(readiness = Readiness.Loading, liveLimited = false) },
                countdownEndsAtMillis = null,
                bypassed = emptySet(),
                live = false,
                liveEdgeDistanceMillis = 0,
                liveWindowMillis = null,
            )
        }

        is Command.SetHostOnly -> {
            copy(hostOnly = command.on, participants = participants.map { it.copy(guestPermissions = null) })
        }

        is Command.SetPauseMakesGuestNotReady -> copy(pauseMakesGuestNotReady = command.on)

        Command.StartNow -> {
            if (item == null) return Outcome.Rejected(RejectReason.NO_ITEM)
            val bypass = waitingFor.mapTo(HashSet()) { it.id }
            if (playing && !stalled) {
                copy(bypassed = bypassed + bypass)
            } else {
                armPlayback(now, bypass)
            }
        }

        is Command.SetLive -> {
            if (item == null) return Outcome.Rejected(RejectReason.NO_ITEM)
            if (command.edgeDistanceMillis < 0 || command.windowMillis?.let { it < 0 } == true) return Outcome.Rejected(RejectReason.INVALID)
            val countdownEnd = countdownEndsAtMillis?.takeIf { playing && !stalled && now < it }
            val anchor = countdownEnd ?: now
            val distance = command.edgeDistanceMillis + (anchor - now).coerceAtLeast(0)
            copy(
                live = true,
                liveEdgeDistanceMillis = distance,
                liveWindowMillis = command.windowMillis,
                atMillis = anchor,
                positionMillis = positionAt(now),
                participants = if (live) participants else participants.map { it.copy(liveLimited = false) },
            )
        }

        is Command.SetGuestPermissions -> {
            if (command.guestId == hostId || participants.none { it.id == command.guestId }) {
                return Outcome.Rejected(RejectReason.INVALID)
            }
            withGuestPermissions(command.guestId, command.permissions)
        }

        is Command.TransferHost -> {
            if (command.participantId == hostId || participants.none { it.id == command.participantId }) {
                return Outcome.Rejected(RejectReason.INVALID)
            }
            transferHost(command.participantId)
        }

        Command.RequestControl -> {
            if (sender == hostId || sender in controlRequests) return Outcome.Rejected(RejectReason.INVALID)
            copy(controlRequests = controlRequests + sender)
        }

        is Command.ResolveControlRequest -> {
            if (command.participantId !in controlRequests) return Outcome.Rejected(RejectReason.INVALID)
            resolveControlRequest(command)
        }

        is Command.RemoveGuest -> {
            val target = command.participantId
            if (target == creatorId || target == hostId || participants.none { it.id == target }) {
                return Outcome.Rejected(RejectReason.INVALID)
            }
            return Outcome.Applied(left(target, now))
        }

        else -> {
            if (item == null) return Outcome.Rejected(RejectReason.NO_ITEM)
            applyControl(sender, command, now) ?: return Outcome.Rejected(RejectReason.INVALID)
        }
    }
    return Outcome.Applied(updated.held(now).copy(revision = revision + 1))
}

private fun SessionState.rejectionFor(participant: Participant, command: Command): RejectReason? {
    if (participant.id == hostId) return null
    val permissions = guestPermissions(participant.id)
    val allowed = when (command) {
        is Command.SetHostOnly,
        is Command.SetGuestPermissions,
        is Command.TransferHost,
        is Command.ResolveControlRequest,
        is Command.RemoveGuest,
        Command.StartNow,
        is Command.SetPauseMakesGuestNotReady,
        is Command.SetLive,
        is Command.ResolveSuggestion,
        is Command.RemoveQueueEntry,
        is Command.SetQueueOrder,
        is Command.SetRepeat,
        is Command.SetAutoplay,
        -> return RejectReason.NOT_HOST

        Command.RequestControl -> return null

        is Command.AddToQueue -> {
            return when {
                permissions.addToQueue -> null
                hostOnly && participant.guestPermissions == null -> RejectReason.HOST_ONLY
                else -> RejectReason.PERMISSION_DENIED
            }
        }

        is Command.SuggestToQueue -> return null

        is Command.Open -> permissions.changeItem

        is Command.PlayEntry -> permissions.changeItem

        is Command.SeekLive -> permissions.playback

        is Command.Page -> {
            val target = command.item
            if (target == null || target.sameItemAs(item)) permissions.playback else permissions.changeItem
        }

        Command.Play -> permissions.playback || participant.readiness == Readiness.Paused

        else -> permissions.playback
    }
    return when {
        allowed -> null
        hostOnly && participant.guestPermissions == null -> RejectReason.HOST_ONLY
        else -> RejectReason.PERMISSION_DENIED
    }
}

private fun SessionState.withGuestPermissions(participantId: String, permissions: GuestPermissions): SessionState = copy(participants = participants.map { if (it.id == participantId) it.copy(guestPermissions = permissions) else it })

private fun SessionState.transferHost(participantId: String): SessionState = copy(
    hostId = participantId,
    controlRequests = controlRequests - participantId,
    // why: a guest who made themselves not ready cannot become the host still marked not ready
    participants = participants.map { if (it.id == participantId && it.readiness == Readiness.Paused) it.copy(readiness = Readiness.Loading) else it },
)

private fun SessionState.resolveControlRequest(command: Command.ResolveControlRequest): SessionState {
    val id = command.participantId
    val answered = copy(controlRequests = controlRequests - id)
    return when (command.resolution) {
        ControlRequestResolution.DENY -> answered
        ControlRequestResolution.GRANT_PLAYBACK -> answered.withGuestPermissions(id, guestPermissions(id).copy(playback = true))
        ControlRequestResolution.TRANSFER_HOST -> answered.transferHost(id)
    }
}

private fun ReaderPosition.isValid(): Boolean = section >= 0 && offset >= 0

private fun SessionState.applyControl(sender: String, command: Command, now: Long): SessionState? {
    if (command is Command.Play) return applyPlay(sender, now)
    if (command is Command.SeekLive) return applySeekLive(command, now)
    val end = countdownEndsAtMillis
    val liveDistance = if (live) liveDistanceAt(now) else liveEdgeDistanceMillis
    val rebased = if (playing && !stalled && end != null && now < end) {
        this
    } else {
        copy(positionMillis = positionAt(now), atMillis = now, countdownEndsAtMillis = null, liveEdgeDistanceMillis = liveDistance)
    }
    return when (command) {
        Command.Play, is Command.SeekLive -> null

        Command.Pause -> {
            if (sender != hostId && pauseMakesGuestNotReady) {
                val participant = participants.firstOrNull { it.id == sender } ?: return null
                if (participant.readiness == Readiness.Paused && !playing) return this
                val marked = copy(
                    participants = participants.map { if (it.id == sender) it.copy(readiness = Readiness.Paused) else it },
                    bypassed = bypassed - sender,
                )
                if (playing) {
                    marked.held(now)
                } else {
                    marked.copy(
                        playing = false,
                        stalled = false,
                        countdownEndsAtMillis = null,
                        positionMillis = positionAt(now),
                        atMillis = now,
                        liveEdgeDistanceMillis = marked.liveDistanceAt(now),
                    )
                }
            } else {
                copy(
                    playing = false,
                    stalled = false,
                    positionMillis = positionAt(now),
                    atMillis = now,
                    countdownEndsAtMillis = null,
                    bypassed = emptySet(),
                    liveEdgeDistanceMillis = liveDistanceAt(now),
                )
            }
        }

        is Command.Seek -> {
            if (live || command.positionMillis < 0) return null
            val durationMillis = item?.durationSeconds?.seconds?.inWholeMilliseconds?.coerceAtLeast(0)
            rebased.copy(positionMillis = command.positionMillis.coerceAtMost(durationMillis ?: Long.MAX_VALUE))
        }

        is Command.Speed -> {
            if (live || command.rate !in 0.25..4.0) return null
            rebased.copy(speed = command.rate)
        }

        is Command.Page -> {
            if (!command.position.isValid()) return null
            val target = command.item
            when {
                target == null || target.sameItemAs(item) -> rebased.copy(reader = command.position)

                target.sameWorkAs(item) -> {
                    val turned = turnQueueItem(target, sender)
                    turned.copy(
                        item = target,
                        reader = command.position,
                        positionMillis = positionAt(now),
                        atMillis = now,
                        participants = participants.map { it.copy(readiness = Readiness.Loading, liveLimited = false) },
                        countdownEndsAtMillis = null,
                        bypassed = emptySet(),
                        live = false,
                        liveEdgeDistanceMillis = 0,
                        liveWindowMillis = null,
                    )
                }

                else -> null
            }
        }

        is Command.Open,
        is Command.SetHostOnly,
        is Command.SetGuestPermissions,
        is Command.TransferHost,
        Command.RequestControl,
        is Command.ResolveControlRequest,
        is Command.RemoveGuest,
        Command.StartNow,
        is Command.SetPauseMakesGuestNotReady,
        is Command.SetLive,
        is Command.AddToQueue,
        is Command.SuggestToQueue,
        is Command.ResolveSuggestion,
        is Command.RemoveQueueEntry,
        is Command.SetQueueOrder,
        is Command.SetRepeat,
        is Command.SetAutoplay,
        is Command.PlayEntry,
        -> null
    }
}

private fun SessionState.applySeekLive(command: Command.SeekLive, now: Long): SessionState? {
    if (!live || command.distanceMillis < 0) return null
    val wanted = liveWindowMillis?.let { command.distanceMillis.coerceAtMost(it) } ?: command.distanceMillis
    val end = countdownEndsAtMillis
    val countdown = playing && !stalled && end != null && now < end
    val position = positionAt(now)
    return if (countdown) {
        copy(
            liveEdgeDistanceMillis = wanted + (end - now).coerceAtLeast(0),
            atMillis = end,
            positionMillis = position,
        )
    } else {
        copy(
            liveEdgeDistanceMillis = wanted,
            atMillis = now,
            positionMillis = position,
        )
    }
}

private fun SessionState.applyPlay(sender: String, now: Long): SessionState {
    val self = participants.firstOrNull { it.id == sender }
    val selfPaused = self?.readiness == Readiness.Paused
    if (!playing) {
        // why: a paused guest without playback permission may mark only themselves ready, not start the paused group
        if (selfPaused && sender != hostId && !guestPermissions(sender).playback) {
            return copy(
                participants = participants.map { if (it.id == sender) it.copy(readiness = Readiness.Ready) else it },
                bypassed = bypassed - sender,
            ).held(now)
        }
        val base = if (selfPaused) {
            copy(
                participants = participants.map { if (it.id == sender) it.copy(readiness = Readiness.Ready) else it },
                bypassed = bypassed - sender,
            )
        } else {
            this
        }
        val position = base.positionAt(now)
        val liveDistance = if (base.live) base.liveDistanceAt(now) else base.liveEdgeDistanceMillis
        return if (base.waitingFor.isNotEmpty()) {
            base.copy(
                playing = true,
                stalled = true,
                positionMillis = position,
                atMillis = now,
                countdownEndsAtMillis = null,
                bypassed = emptySet(),
                liveEdgeDistanceMillis = liveDistance,
            )
        } else {
            base.copy(bypassed = emptySet(), liveEdgeDistanceMillis = liveDistance, atMillis = now).armPlayback(now)
        }
    }
    if (selfPaused) {
        return copy(
            participants = participants.map { if (it.id == sender) it.copy(readiness = Readiness.Ready) else it },
            bypassed = bypassed - sender,
        ).held(now)
    }
    val end = countdownEndsAtMillis
    return if (end != null && now < end) {
        copy()
    } else {
        copy(
            positionMillis = positionAt(now),
            atMillis = now,
            countdownEndsAtMillis = null,
            liveEdgeDistanceMillis = if (live) liveDistanceAt(now) else liveEdgeDistanceMillis,
        )
    }
}

private fun WireItem.sameItemAs(other: WireItem?): Boolean = other != null && source == other.source && itemId == other.itemId

// why: a page turn can cross a chapter boundary within a work; opening an unrelated item always uses Open
private fun WireItem.sameWorkAs(other: WireItem?): Boolean {
    val series = entry?.seriesId ?: return false
    return other != null && source == other.source && series == other.entry?.seriesId
}
