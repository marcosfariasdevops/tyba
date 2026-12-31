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
    /** When on, a guest's Pause marks only that guest not ready instead of pausing everyone. */
    val pauseMakesGuestNotReady: Boolean = false,
    /** When playback should start after the shared 3-second countdown; null when no countdown is armed. */
    val countdownEndsAtMillis: Long? = null,
    /** Unready participants the host chose to leave behind with Start now, until they become ready or the item changes. */
    val bypassed: Set<String> = emptySet(),
    /** The current item is a live stream, synced by distance behind each device's live edge instead of absolute position. */
    val live: Boolean = false,
    /** The host's distance behind its live edge at [atMillis]; see [liveDistanceAt]. */
    val liveEdgeDistanceMillis: Long = 0,
    /** How far behind the live edge the host can seek, when the host reported it. */
    val liveWindowMillis: Long? = null,
    /** The shared session queue, separate from every participant's personal queue. */
    val queue: List<SessionQueueEntry> = emptyList(),
    val currentQueueId: Long? = null,
    /** Guests' proposals waiting for the host to accept or reject. */
    val suggestions: List<QueueSuggestion> = emptyList(),
    val nextQueueId: Long = 1,
    /** What happens when the current item ends. */
    val repeat: SessionRepeat = SessionRepeat.OFF,
    /** Whether the host advances to the next queued item when one ends. */
    val autoplay: Boolean = true,
)

/** Length of the 3, 2, 1 countdown before playback starts or resumes after a group pause. */
public const val WATCH_COUNTDOWN_MILLIS: Long = 3_000L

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
    /** This device's stream cannot reach the host's live edge distance. */
    val liveLimited: Boolean = false,
)

/** Permissions that the host can grant independently to a guest. */
@Serializable
public data class GuestPermissions(
    val playback: Boolean = false,
    /** Whether the guest can add directly to the shared session queue instead of suggesting. */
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

/** Whether this participant can add to the shared queue directly instead of suggesting. */
public fun SessionState.canAddToQueue(participantId: String): Boolean = participantId == hostId || guestPermissions(participantId).addToQueue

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

    /** A guest paused locally under the "pause makes only me not ready" mode. */
    @Serializable
    @SerialName("paused")
    public data object Paused : Readiness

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
    val end = countdownEndsAtMillis
    if (end != null && now < end) return positionMillis
    // why: subtract in Double so clocks on opposite ends of the Long range still project monotonically
    return (positionMillis + (now.toDouble() - atMillis) * speed).toLong().coerceAtLeast(0)
}

/** Participants who can still become ready for the current item. */
public val SessionState.waitingFor: List<Participant>
    get() = participants.filter { it.readiness == Readiness.Loading || it.readiness == Readiness.Buffering || it.readiness == Readiness.Paused }

/** Unready participants still holding playback after the host's Start now bypass. */
public val SessionState.holdingFor: List<Participant>
    get() = waitingFor.filter { it.id !in bypassed }

/** The countdown number 3, 2 or 1 shown on the shared clock, or null when playback is not counting down. */
public fun SessionState.countdownNumber(now: Long): Int? {
    if (!playing || stalled) return null
    val end = countdownEndsAtMillis ?: return null
    val remaining = end - now
    if (remaining <= 0) return null
    return ((remaining + 999) / 1_000).toInt().coerceIn(1, (WATCH_COUNTDOWN_MILLIS / 1_000).toInt())
}

/** Whether playback is advancing at [now], after any hold and shared countdown have elapsed. */
public fun SessionState.isPlayingAt(now: Long): Boolean = playing && !stalled && (countdownEndsAtMillis?.let { now >= it } ?: true)

/**
 * The host's distance behind the live edge at [now]: constant while playback advances, growing with real time while paused,
 * stalled or counting down because the live edge moves on while the held position stays put.
 */
public fun SessionState.liveDistanceAt(now: Long): Long {
    if (!live) return 0L
    val elapsed = now - atMillis
    val distance = if (isPlayingAt(now)) liveEdgeDistanceMillis else liveEdgeDistanceMillis + elapsed
    return liveWindowMillis?.let { distance.coerceAtMost(it) } ?: distance
}

/** Records whether [id] can reach the session's live distance, changing the revision only when the flag flips. */
internal fun SessionState.withLiveReach(id: String, reachable: Boolean): SessionState {
    val participant = participants.firstOrNull { it.id == id } ?: return this
    if (participant.liveLimited == !reachable) return this
    return copy(
        revision = revision + 1,
        participants = participants.map { if (it.id == id) it.copy(liveLimited = !reachable) else it },
    )
}

/** Admits or replaces [peer] at [now] while preserving the playback anchor guests already have. */
public fun SessionState.joined(peer: WatchPeer, now: Long): SessionState {
    val readiness = if (item == null) Readiness.Ready else Readiness.Loading
    val permissions = participants.firstOrNull { it.id == peer.id }?.guestPermissions
    val participant = Participant(peer.id, peer.name, readiness, permissions)
    val bypass = bypassed - peer.id
    return copy(revision = revision + 1, participants = participants.filterNot { it.id == peer.id } + participant, bypassed = bypass).held(now)
}

/** Removes a departed guest and returns the host role to the creator if the guest held it. */
public fun SessionState.left(id: String, now: Long): SessionState {
    if (id == creatorId || participants.none { it.id == id }) return this
    val leavesAsHost = id == hostId
    return copy(
        revision = revision + 1,
        hostId = if (leavesAsHost) creatorId else hostId,
        participants = participants.filterNot { it.id == id }.map {
            // why: a creator who paused as a guest cannot return as host still marked not ready
            if (leavesAsHost && it.id == creatorId && it.readiness == Readiness.Paused) it.copy(readiness = Readiness.Loading) else it
        },
        controlRequests = controlRequests - id,
        bypassed = bypassed - id,
    ).held(now)
}

/** Records [sender]'s readiness if they are still in the session. */
public fun SessionState.report(sender: String, readiness: Readiness, now: Long): SessionState {
    if (participants.none { it.id == sender && it.readiness != readiness }) return this
    val ready = readiness !is Readiness.Loading && readiness !is Readiness.Buffering && readiness !is Readiness.Paused
    return copy(
        revision = revision + 1,
        participants = participants.map { if (it.id == sender) it.copy(readiness = readiness) else it },
        bypassed = if (ready) bypassed - sender else bypassed,
    ).held(now)
}

/**
 * Holds or releases playback after a change at [now]: while playing, anyone loading, buffering or paused freezes the position
 * for all. Releasing a hold or an unready participant starts a shared-clock 3-second countdown before playback starts or resumes.
 */
internal fun SessionState.held(now: Long): SessionState {
    if (!playing) {
        val clean = stalled || countdownEndsAtMillis != null || bypassed.isNotEmpty()
        return if (clean) {
            copy(
                stalled = false,
                countdownEndsAtMillis = null,
                bypassed = emptySet(),
                atMillis = now,
                positionMillis = positionAt(now),
                liveEdgeDistanceMillis = if (live) liveDistanceAt(now) else liveEdgeDistanceMillis,
            )
        } else {
            this
        }
    }
    val hold = holdingFor.isNotEmpty()
    return when {
        hold -> {
            val cleanCountdown = countdownEndsAtMillis == null
            if (stalled) {
                if (cleanCountdown) this else copy(countdownEndsAtMillis = null)
            } else {
                copy(
                    positionMillis = positionAt(now),
                    atMillis = now,
                    stalled = true,
                    countdownEndsAtMillis = null,
                    liveEdgeDistanceMillis = if (live) liveDistanceAt(now) else liveEdgeDistanceMillis,
                )
            }
        }

        stalled -> {
            val end = now + WATCH_COUNTDOWN_MILLIS
            copy(
                stalled = false,
                atMillis = end,
                countdownEndsAtMillis = end,
                liveEdgeDistanceMillis = if (live) liveDistanceAt(now) + WATCH_COUNTDOWN_MILLIS else liveEdgeDistanceMillis,
            )
        }

        else -> this
    }
}

/** Starts or resumes playback at its held position after the shared countdown, optionally leaving unready participants behind. */
internal fun SessionState.armPlayback(now: Long, bypass: Set<String> = this.bypassed): SessionState {
    val heldPosition = positionAt(now)
    val end = now + WATCH_COUNTDOWN_MILLIS
    val liveDistance = if (live) liveDistanceAt(now) + WATCH_COUNTDOWN_MILLIS else liveEdgeDistanceMillis
    return copy(
        playing = true,
        stalled = false,
        positionMillis = heldPosition,
        atMillis = end,
        countdownEndsAtMillis = end,
        bypassed = bypass,
        liveEdgeDistanceMillis = liveDistance,
    ).held(now)
}
