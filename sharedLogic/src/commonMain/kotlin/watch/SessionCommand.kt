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
}

/** The host's decision on a command. */
public sealed interface Outcome {
    /** The new authoritative snapshot. */
    public data class Applied(val state: SessionState) : Outcome

    /** The command left the snapshot unchanged. */
    public data class Rejected(val reason: RejectReason) : Outcome
}

/** Why the host rejected a command. */
@Serializable
public enum class RejectReason { HOST_ONLY, NOT_HOST, NO_ITEM, INVALID, NOT_PARTICIPANT }

/** Applies [command] from [sender] at [now] without reading a clock or modifying this snapshot. */
public fun SessionState.apply(sender: String, command: Command, now: Long): Outcome {
    if (participants.none { it.id == sender }) return Outcome.Rejected(RejectReason.NOT_PARTICIPANT)
    val updated = when (command) {
        is Command.Open -> {
            if (sender != hostId) return Outcome.Rejected(RejectReason.NOT_HOST)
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
            if (sender != hostId) return Outcome.Rejected(RejectReason.NOT_HOST)
            copy(hostOnly = command.on)
        }

        else -> {
            if (hostOnly && sender != hostId) return Outcome.Rejected(RejectReason.HOST_ONLY)
            if (item == null) return Outcome.Rejected(RejectReason.NO_ITEM)
            applyControl(command, now) ?: return Outcome.Rejected(RejectReason.INVALID)
        }
    }
    return Outcome.Applied(updated.held(now).copy(revision = revision + 1))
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

        is Command.Open, is Command.SetHostOnly -> null
    }
}

private fun WireItem.sameItemAs(other: WireItem?): Boolean = other != null && source == other.source && itemId == other.itemId

// why: a reader's page turn may cross into the next chapter, which is another item; any other item stays the host's Open
private fun WireItem.sameWorkAs(other: WireItem?): Boolean {
    val series = entry?.seriesId ?: return false
    return other != null && source == other.source && series == other.entry?.seriesId
}
