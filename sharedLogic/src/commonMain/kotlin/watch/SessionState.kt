package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The session snapshot at [revision], with playback anchored at [atMillis] on the creating device's clock. */
@Serializable
public data class SessionState(
    val revision: Long,
    val hostId: String,
    val hostOnly: Boolean = false,
    val item: WireItem? = null,
    val playing: Boolean = false,
    /** Playing, but held at [positionMillis] until every participant in [waitingFor] is ready (docs/watch-together.md). */
    val stalled: Boolean = false,
    val positionMillis: Long = 0,
    val atMillis: Long = 0,
    val speed: Double = 1.0,
    val reader: ReaderPosition? = null,
    val participants: List<Participant> = emptyList(),
    val creatorId: String = hostId,
    val controlRequests: Set<String> = emptySet(),
)

/** A section and offset in the open comic or book. */
@Serializable
public data class ReaderPosition(val section: Int, val offset: Long)

/** A participant's readiness and optional guest permissions. Null follows the session preset. */
@Serializable
public data class Participant(
    val id: String,
    val name: String,
    val readiness: Readiness,
    val guestPermissions: GuestPermissions? = null,
)

/** Permissions that the host can grant independently to a guest. */
@Serializable
public data class GuestPermissions(
    val playback: Boolean = false,
    /** Reserved for the shared queue (#664); `apply` enforces it once queue commands exist. */
    val addToQueue: Boolean = false,
    val changeItem: Boolean = false,
)

/** A participant's permissions as a guest, including the current preset. */
public fun SessionState.guestPermissions(participantId: String): GuestPermissions {
    val participant = participants.firstOrNull { it.id == participantId } ?: return GuestPermissions()
    return participant.guestPermissions ?: GuestPermissions(playback = !hostOnly)
}

/** Whether this participant can open a different item for the session. */
public fun SessionState.canChangeItem(participantId: String): Boolean = participantId == hostId || guestPermissions(participantId).changeItem

/** Whether the host-only preset is active and no guest has an exception. */
public val SessionState.isHostOnlyPreset: Boolean
    get() = hostOnly && participants.none { participant ->
        participant.id != hostId && participant.guestPermissions?.let { it != GuestPermissions() } == true
    }

/** What a participant reports while opening or following the current item. */
@Serializable
public sealed interface Readiness {
    /** The participant is opening the item. */
    @Serializable
    @SerialName("loading")
    public data object Loading : Readiness

    /** The participant can follow the session. */
    @Serializable
    @SerialName("ready")
    public data object Ready : Readiness

    /** The participant is waiting for more media data. */
    @Serializable
    @SerialName("buffering")
    public data object Buffering : Readiness

    /** The participant could not load this item and waits out the item. */
    @Serializable
    @SerialName("failed")
    public data class Failed(val reason: LoadFailure) : Readiness
}

/** Why a participant could not load the current item. */
@Serializable
public enum class LoadFailure { EXTENSION_MISSING, NOT_FOUND, REGION_BLOCKED, OTHER }

/** Projects the playback anchor to [now] on the session clock, in milliseconds. */
public fun SessionState.positionAt(now: Long): Long {
    if (!playing || stalled) return positionMillis
    // why: subtract in Double so clocks on opposite ends of the Long range still project monotonically
    return (positionMillis + (now.toDouble() - atMillis) * speed).toLong().coerceAtLeast(0)
}

/** Participants who can still become ready for the current item. */
public val SessionState.waitingFor: List<Participant>
    get() = participants.filter { it.readiness == Readiness.Loading || it.readiness == Readiness.Buffering }

/** Admits or replaces [peer] at [now] while preserving the playback anchor guests already have. */
public fun SessionState.joined(peer: WatchPeer, now: Long): SessionState {
    val readiness = if (item == null) Readiness.Ready else Readiness.Loading
    val permissions = participants.firstOrNull { it.id == peer.id }?.guestPermissions
    val participant = Participant(peer.id, peer.name, readiness, permissions)
    return copy(revision = revision + 1, participants = participants.filterNot { it.id == peer.id } + participant).held(now)
}

/** Removes a departed guest and returns the host role to the creator if the guest held it. */
public fun SessionState.left(id: String, now: Long): SessionState {
    if (id == creatorId || participants.none { it.id == id }) return this
    return copy(
        revision = revision + 1,
        hostId = if (id == hostId) creatorId else hostId,
        participants = participants.filterNot { it.id == id },
        controlRequests = controlRequests - id,
    ).held(now)
}

/** Records [sender]'s readiness if they are still in the session. */
public fun SessionState.report(sender: String, readiness: Readiness, now: Long): SessionState {
    if (participants.none { it.id == sender && it.readiness != readiness }) return this
    return copy(
        revision = revision + 1,
        participants = participants.map { if (it.id == sender) it.copy(readiness = readiness) else it },
    ).held(now)
}

/**
 * Holds or releases playback after a change at [now]: while playing, anyone loading or buffering freezes the position for all, and
 * once nobody is, playback goes on from where it froze.
 */
internal fun SessionState.held(now: Long): SessionState {
    val hold = playing && waitingFor.isNotEmpty()
    return when {
        hold == stalled -> this
        hold -> copy(positionMillis = positionAt(now), atMillis = now, stalled = true)
        else -> copy(atMillis = now, stalled = false)
    }
}
