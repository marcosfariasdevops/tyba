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

    /** Opens an item at the given playback or reader position. */
    @Serializable
    @SerialName("s-open")
    public data class Open(val item: WireItem, val positionMillis: Long = 0, val reader: ReaderPosition? = null) : Command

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
            copy(
                item = command.item,
                positionMillis = command.positionMillis,
                atMillis = now,
                playing = false,
                reader = command.reader,
                participants = participants.map { it.copy(readiness = Readiness.Loading) },
            )
        }

        is Command.SetHostOnly -> {
            copy(hostOnly = command.on, participants = participants.map { it.copy(guestPermissions = null) })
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
            applyControl(command, now) ?: return Outcome.Rejected(RejectReason.INVALID)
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
        -> return RejectReason.NOT_HOST

        Command.RequestControl -> return null

        is Command.Open -> permissions.changeItem

        is Command.Page -> {
            val target = command.item
            if (target == null || target.sameItemAs(item)) permissions.playback else permissions.changeItem
        }

        else -> permissions.playback
    }
    return when {
        allowed -> null
        hostOnly && participant.guestPermissions == null -> RejectReason.HOST_ONLY
        else -> RejectReason.PERMISSION_DENIED
    }
}

private fun SessionState.withGuestPermissions(participantId: String, permissions: GuestPermissions): SessionState = copy(participants = participants.map { if (it.id == participantId) it.copy(guestPermissions = permissions) else it })

private fun SessionState.transferHost(participantId: String): SessionState = copy(hostId = participantId, controlRequests = controlRequests - participantId)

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

private fun SessionState.applyControl(command: Command, now: Long): SessionState? {
    val rebased = copy(positionMillis = positionAt(now), atMillis = now)
    return when (command) {
        Command.Play -> rebased.copy(playing = true)

        Command.Pause -> rebased.copy(playing = false)

        is Command.Seek -> {
            if (command.positionMillis < 0) return null
            val durationMillis = item?.durationSeconds?.seconds?.inWholeMilliseconds?.coerceAtLeast(0)
            rebased.copy(positionMillis = command.positionMillis.coerceAtMost(durationMillis ?: Long.MAX_VALUE))
        }

        is Command.Speed -> {
            if (command.rate !in 0.25..4.0) return null
            rebased.copy(speed = command.rate)
        }

        is Command.Page -> {
            if (!command.position.isValid()) return null
            val target = command.item
            when {
                target == null || target.sameItemAs(item) -> rebased.copy(reader = command.position)
                target.sameWorkAs(item) -> rebased.copy(item = target, reader = command.position, participants = participants.map { it.copy(readiness = Readiness.Loading) })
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
        -> null
    }
}

private fun WireItem.sameItemAs(other: WireItem?): Boolean = other != null && source == other.source && itemId == other.itemId

// why: a page turn can cross a chapter boundary within a work; opening an unrelated item always uses Open
private fun WireItem.sameWorkAs(other: WireItem?): Boolean {
    val series = entry?.seriesId ?: return false
    return other != null && source == other.source && series == other.entry?.seriesId
}
