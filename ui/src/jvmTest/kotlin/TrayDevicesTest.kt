package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.sync.PeerOverview
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerProblem
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerStatus
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncDevice
import kotlin.test.Test
import kotlin.test.assertEquals

class TrayDevicesTest {
    private fun peer(status: PeerStatus, lastSeen: Long? = null, toSend: Long? = null) =
        PeerOverview(SyncDevice("d", "Phone", "pk", 0), status, lastSeen, null, toSend)

    @Test fun pausedWinsOverEverything() =
        assertEquals(TrayPeerState.PAUSED, trayPeerState(peer(PeerStatus(true, toReceive = 5)), paused = true))

    @Test fun aConnectedPeerWithChangesInEitherDirectionIsSyncing() {
        assertEquals(TrayPeerState.SYNCING, trayPeerState(peer(PeerStatus(true, toReceive = 3)), false))
        assertEquals(TrayPeerState.SYNCING, trayPeerState(peer(PeerStatus(true), toSend = 2), false))
    }

    @Test fun aConnectedPeerWithNothingPendingIsConnected() =
        assertEquals(TrayPeerState.CONNECTED, trayPeerState(peer(PeerStatus(true, caughtUp = true), toSend = 0), false))

    @Test fun aPeerThatIsNotThereOrHasAProblemShowsTheDevicesListText() {
        assertEquals(TrayPeerState.PRESENCE, trayPeerState(peer(PeerStatus(false), lastSeen = 1), false))
        assertEquals(TrayPeerState.PRESENCE, trayPeerState(peer(PeerStatus(true, problem = PeerProblem.UPDATE_THIS, toReceive = 1)), false))
    }
}
