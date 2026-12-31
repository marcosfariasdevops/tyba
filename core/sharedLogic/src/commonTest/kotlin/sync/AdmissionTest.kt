package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION
import kotlin.test.Test
import kotlin.test.assertEquals

class AdmissionTest {
    private fun hello(pairing: Boolean) = Message.Hello("Peer", DB_VERSION, pairing = pairing)
    private fun ready(pairing: Boolean = false) = Greeting.Ready(hello(pairing))
    private fun mismatch(pairing: Boolean = false) = Greeting.Mismatch(hello(pairing), PeerProblem.UPDATE_PEER)
    private val tunnel = Greeting.Tunnel(Message.Tunnel("media.example", 443))

    @Test fun greetsOnlyAnotherAndTheExpectedDevice() {
        assertEquals(false, greets("me", "me", null))
        assertEquals(false, greets("x", "me", "y"))
        assertEquals(true, greets("x", "me", "x"))
        assertEquals(true, greets("x", "me", null))
    }

    @Test fun decisionTable() {
        assertEquals(Admission.Tunnel, admission(tunnel, dialed = false, pairingAsked = false, pairingOpen = false, member = false))
        assertEquals(Admission.Drop, admission(tunnel, dialed = true, pairingAsked = false, pairingOpen = false, member = false))
        assertEquals(Admission.Mismatch(PeerProblem.UPDATE_PEER, false), admission(mismatch(), dialed = true, pairingAsked = false, pairingOpen = false, member = true))
        assertEquals(Admission.Mismatch(PeerProblem.UPDATE_PEER, true), admission(mismatch(), dialed = true, pairingAsked = true, pairingOpen = false, member = false))
        assertEquals(Admission.Mismatch(PeerProblem.UPDATE_PEER, true), admission(mismatch(pairing = true), dialed = false, pairingAsked = false, pairingOpen = true, member = false))
        assertEquals(Admission.Mismatch(PeerProblem.UPDATE_PEER, false), admission(mismatch(), dialed = false, pairingAsked = false, pairingOpen = true, member = true))
        assertEquals(Admission.PairingClosedThere, admission(ready(pairing = false), dialed = true, pairingAsked = true, pairingOpen = false, member = false))
        assertEquals(Admission.Pair(claim = false), admission(ready(pairing = true), dialed = true, pairingAsked = true, pairingOpen = false, member = false))
        assertEquals(Admission.Reject(BYE_PAIRING_CLOSED), admission(ready(pairing = true), dialed = false, pairingAsked = false, pairingOpen = false, member = true))
        assertEquals(Admission.Pair(claim = true), admission(ready(pairing = true), dialed = false, pairingAsked = false, pairingOpen = true, member = false))
        assertEquals(Admission.Reject(BYE_NOT_PAIRED), admission(ready(), dialed = true, pairingAsked = false, pairingOpen = false, member = false))
        assertEquals(Admission.Reject(BYE_NOT_PAIRED), admission(ready(), dialed = false, pairingAsked = false, pairingOpen = true, member = false))
        assertEquals(Admission.Admit, admission(ready(), dialed = true, pairingAsked = false, pairingOpen = false, member = true))
        assertEquals(Admission.Admit, admission(ready(), dialed = false, pairingAsked = false, pairingOpen = false, member = true))
    }
}
