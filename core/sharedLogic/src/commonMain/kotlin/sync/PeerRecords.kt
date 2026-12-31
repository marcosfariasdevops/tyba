package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice

/**
 * How a peer stands, for the Devices list, a device's page and the tray: one classification, the UI only picks wording.
 * [PAUSED] is never a peer's own state, see [SyncOverview.stateOf]; [LAST_SEEN]: not connected, but it has been seen before.
 */
public enum class PeerState { PAUSED, PROBLEM, SYNCING, CONNECTED, LAST_SEEN, UNREACHABLE, NEVER_SEEN }

/**
 * One peer in [SyncOverview]. [lastSeenAtMillis]: the latest sign of the peer, whether a connection to it started or ended, it answered
 * or a batch from it was applied; [lastSyncAtMillis]: when a batch from it was last applied. [toSend]: changes of this device it has not
 * been sent yet; null before it connected in this run.
 */
public data class PeerOverview(
    val device: SyncDevice,
    val status: PeerStatus,
    val lastSeenAtMillis: Long?,
    val lastSyncAtMillis: Long?,
    val toSend: Long?,
    /** Tunnels this peer has open through this device now (ADR 0007). */
    val tunnels: Int = 0,
    /** The peer lets this device stream through it now. */
    val relays: Boolean = false,
    /** What its connections told about it; [PeerDetails.sent] and [PeerDetails.received] count the connection open now, if one is. */
    val details: PeerDetails = PeerDetails(),
) {
    /** Never [PeerState.PAUSED]: pausing is this device's, not the peer's. */
    val state: PeerState
        get() = when {
            status.problem != null -> PeerState.PROBLEM
            status.connected && (status.toReceive > 0 || (toSend ?: 0) > 0) -> PeerState.SYNCING
            status.connected -> PeerState.CONNECTED
            lastSeenAtMillis != null -> PeerState.LAST_SEEN
            status.unreachable -> PeerState.UNREACHABLE
            else -> PeerState.NEVER_SEEN
        }
}
