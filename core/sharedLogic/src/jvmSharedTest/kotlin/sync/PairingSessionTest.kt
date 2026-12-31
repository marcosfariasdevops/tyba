package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PairingSessionTest {
    private val la = testGraph()
    private val lb = testGraph()
    private val a = DeviceIdentity.generate()
    private val b = DeviceIdentity.generate()
    private val peerB = PairingPeer(b.id, "B", b.certificate)
    private val peerA = PairingPeer(a.id, "A", a.certificate)
    private val pipe = Pipe()

    private fun sessionB(answerTimeoutMillis: Long = 120_000L) = PairingSession(lb.db, lb.prefs, lb.clock, { "B" }, answerTimeoutMillis)
    private val sa = PairingSession(la.db, la.prefs, la.clock, { "A" })

    private fun CoroutineScope.dial(): Job = async {
        check(sa.claim())
        try {
            sa.exchange(pipe.a, a, peerB, dialed = true, address = "10.0.0.2:4100")
        } finally {
            sa.release()
        }
    }

    private fun CoroutineScope.listen(sb: PairingSession): Job = async {
        sb.open()
        sb.answerRequest(pipe.b, b, peerA)
    }

    private suspend fun PairingSession.await(match: (PairingState?) -> Boolean): PairingState? = withTimeout(5_000) { state.first(match) }

    @Test fun bothAcceptingPairsAndStoresEachOther() = runBlocking<Unit> {
        val sb = sessionB()
        val jobs = listOf(dial(), listen(sb))
        val ca = assertIs<PairingState.Compare>(sa.await { it is PairingState.Compare })
        val cb = assertIs<PairingState.Compare>(sb.await { it is PairingState.Compare })
        assertEquals(ca.code, cb.code)
        assertEquals(b.id, ca.peerId)
        assertEquals(a.id, cb.peerId)
        sa.answer(b.id, true)
        sb.answer(a.id, true)
        jobs.forEach { it.join() }
        assertEquals(PairingState.Paired("B"), sa.state.value)
        assertEquals(PairingState.Paired("A"), sb.state.value)
        assertEquals(Base64.encode(b.certificate.der), checkNotNull(la.db.sync().device(b.id)).certificate)
        assertNotNull(la.db.sync().device(a.id))
        assertNotNull(lb.db.sync().device(a.id))
        assertNotNull(lb.db.sync().device(b.id))
        assertEquals("10.0.0.2:4100", checkNotNull(la.db.sync().peer(b.id)).lastAddress)
        assertNull(checkNotNull(lb.db.sync().peer(a.id)).lastAddress)
        assertEquals(true, la.prefs.prefValue(SyncOnPref))
        assertEquals(true, lb.prefs.prefValue(SyncOnPref))
    }

    @Test fun theDialedPeersRowAppearsWithTheAddressToDialItAt() = runBlocking<Unit> {
        val sb = sessionB()
        // why: the dial loop wakes on the member row and reads the address next, so both must be there at once (#542)
        val firstSeen = async { la.db.sync().observeDevices().filter { l -> l.any { it.id == b.id } }.first().let { la.db.sync().peer(b.id)?.lastAddress } }
        val jobs = listOf(dial(), listen(sb))
        sa.await { it is PairingState.Compare }
        sb.await { it is PairingState.Compare }
        sa.answer(b.id, true)
        sb.answer(a.id, true)
        jobs.forEach { it.join() }
        assertEquals("10.0.0.2:4100", withTimeout(5_000) { firstSeen.await() })
    }

    @Test fun aConnectionFromThePeerWaitsUntilItsPairingIsStored() = runBlocking<Unit> {
        val sb = sessionB()
        val jobs = listOf(dial(), listen(sb))
        sa.await { it is PairingState.Compare }
        sb.await { it is PairingState.Compare }
        sb.answer(a.id, true)
        sb.await { it is PairingState.Waiting }
        withTimeout(5_000) { sb.awaitStored("someone-else") }
        val waiting = async { sb.awaitStored(a.id) }
        // why: a negative check; the wait ends only with the exchange, which needs A's answer, so any short pause shows it still waiting
        delay(200)
        assertFalse(waiting.isCompleted)
        sa.answer(b.id, true)
        withTimeout(5_000) { waiting.await() }
        assertNotNull(lb.db.sync().device(a.id))
        jobs.forEach { it.join() }
    }

    @Test fun aDeclinedPairingEndsTheWait() = runBlocking<Unit> {
        val sb = sessionB()
        val jobs = listOf(dial(), listen(sb))
        sa.await { it is PairingState.Compare }
        sb.await { it is PairingState.Compare }
        sb.answer(a.id, true)
        sb.await { it is PairingState.Waiting }
        sa.answer(b.id, false)
        withTimeout(5_000) { sb.awaitStored(a.id) }
        assertNull(lb.db.sync().device(a.id))
        jobs.forEach { it.join() }
    }

    @Test fun saidYesShowsWaitingUntilThePeerAnswers() = runBlocking<Unit> {
        val sb = sessionB()
        val jobs = listOf(dial(), listen(sb))
        sa.await { it is PairingState.Compare }
        sb.await { it is PairingState.Compare }
        sa.answer(b.id, true)
        assertEquals(PairingState.Waiting("B"), sa.await { it is PairingState.Waiting })
        sb.answer(a.id, true)
        jobs.forEach { it.join() }
        assertEquals(PairingState.Paired("B"), sa.state.value)
    }

    @Test fun noAnswerInTimeIsATimeout() = runBlocking<Unit> {
        val sb = sessionB(answerTimeoutMillis = 200)
        val jobs = listOf(dial(), listen(sb))
        sa.await { it is PairingState.Compare }
        sa.answer(b.id, true)
        jobs.forEach { it.join() }
        assertEquals(PairingState.Failed(PairingFailure.TIMEOUT), sb.state.value)
        assertEquals(PairingState.Failed(PairingFailure.DECLINED), sa.state.value)
        assertNull(la.db.sync().device(b.id))
        assertNull(lb.db.sync().device(a.id))
        assertNull(la.db.sync().device(a.id))
        assertNull(lb.db.sync().device(b.id))
    }

    @Test fun aBrokenCommitmentIsAMismatch() = runBlocking<Unit> {
        pipe.relayFromA = { m -> if (m is Message.Reveal) listOf(Message.Reveal(Base64.encode(newNonce()))) else listOf(m) }
        val sb = sessionB()
        val dialer = dial()
        val listener = listen(sb)
        listener.join()
        assertEquals(PairingState.Failed(PairingFailure.MISMATCH), sb.state.value)
        // why: the dialer cannot know the listener gave up; it would wait for its user's answer
        dialer.cancel()
    }

    @Test fun aSecondRequestWhileBusyIsRefused() = runBlocking<Unit> {
        val sb = sessionB()
        sb.open()
        assertTrue(sb.claim())
        assertFalse(sb.acceptsRequest)
        sb.answerRequest(pipe.b, b, peerA)
        assertEquals(listOf<Message>(Message.Bye(BYE_PAIRING_CLOSED)), pipe.fromB.toList())
        assertEquals(PairingState.Open, sb.state.value)
        sb.release()
        assertTrue(sb.acceptsRequest)
    }

    @Test fun onlyOpenAcceptsRequests() {
        val s = sessionB()
        assertFalse(s.acceptsRequest)
        s.open()
        assertTrue(s.acceptsRequest)
        s.close()
        assertFalse(s.acceptsRequest)
        assertNull(s.state.value)
    }

    @Test fun anAnswerForAnotherPeerIsIgnored() = runBlocking<Unit> {
        val sb = sessionB()
        val jobs = listOf(dial(), listen(sb))
        sa.await { it is PairingState.Compare }
        sb.await { it is PairingState.Compare }
        sb.answer("someone-else", true)
        assertIs<PairingState.Compare>(sb.state.value)
        sa.answer(b.id, true)
        sb.answer(a.id, true)
        jobs.forEach { it.join() }
        assertEquals(PairingState.Paired("A"), sb.state.value)
    }

    @Test fun closingDuringTheCompareDeclines() = runBlocking<Unit> {
        val sb = sessionB()
        val jobs = listOf(dial(), listen(sb))
        sa.await { it is PairingState.Compare }
        sb.await { it is PairingState.Compare }
        sb.close()
        sa.answer(b.id, true)
        jobs.forEach { it.join() }
        assertEquals(PairingState.Failed(PairingFailure.DECLINED), sb.state.value)
        assertEquals(PairingState.Failed(PairingFailure.DECLINED), sa.state.value)
    }

    @Test fun theClosedThereFailureShows() {
        sa.fail(PairingFailure.CLOSED)
        assertEquals(PairingState.Failed(PairingFailure.CLOSED), sa.state.value)
    }
}
