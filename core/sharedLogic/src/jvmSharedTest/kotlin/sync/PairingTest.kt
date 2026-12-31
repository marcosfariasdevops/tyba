package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PairingTest {
    private val a = DeviceIdentity.generate()
    private val b = DeviceIdentity.generate()
    private val m = DeviceIdentity.generate()
    private val na = newNonce()
    private val nb = newNonce()

    @Test fun bothSidesComputeTheSameSixDigits() {
        val code = pairingCode(a.certificate, b.certificate, na, nb)
        assertEquals(code, pairingCode(a.certificate, b.certificate, na, nb))
        assertTrue(code.length == 6 && code.all { it.isDigit() })
    }

    @Test fun aDeviceInTheMiddleSeesAnotherCode() {
        assertNotEquals(pairingCode(a.certificate, b.certificate, na, nb), pairingCode(a.certificate, m.certificate, na, nb))
    }

    @Test fun anIdentityRoundTrips() {
        val back = checkNotNull(DeviceIdentity.decode(a.encode()))
        assertEquals(a.id, back.id)
        assertEquals(a.id, deviceIdOf(certificateOf(a.certificateText)))
    }

    /** Runs both sides of the exchange over a [Pipe]; each side's code goes to its list, and each answers with what its lambda says. */
    private fun exchange(dialerSays: Boolean?, listenerSays: Boolean?): Pair<PairingFailure?, PairingFailure?> = runBlocking {
        val pipe = Pipe()
        val codes = mutableListOf<String>()
        val listener = async {
            exchangePairing(pipe.b, dialed = false, mine = b.certificate, theirs = a.certificate, ask = {
                codes += it
                listenerSays
            })
        }
        val dialer = exchangePairing(pipe.a, dialed = true, mine = a.certificate, theirs = b.certificate, ask = {
            codes += it
            dialerSays
        })
        val other = listener.await()
        assertEquals(2, codes.size)
        assertEquals(codes[0], codes[1])
        dialer to other
    }

    @Test fun bothAcceptingPairs() {
        assertEquals(null to null, exchange(dialerSays = true, listenerSays = true))
    }

    @Test fun oneNoDeclinesForBoth() {
        assertEquals(PairingFailure.DECLINED to PairingFailure.DECLINED, exchange(dialerSays = true, listenerSays = false))
    }

    @Test fun noAnswerTimesOutAndTheOtherSideIsDeclined() {
        assertEquals(PairingFailure.DECLINED to PairingFailure.TIMEOUT, exchange(dialerSays = true, listenerSays = null))
    }

    @Test fun waitingIsShownOnlyAfterSayingYes() = runBlocking<Unit> {
        val pipe = Pipe()
        val waited = CompletableDeferred<Unit>()
        val listener = async { exchangePairing(pipe.b, dialed = false, mine = b.certificate, theirs = a.certificate, ask = { true }, onAccepted = { waited.complete(Unit) }) }
        exchangePairing(pipe.a, dialed = true, mine = a.certificate, theirs = b.certificate, ask = { false }, onAccepted = { error("said no") })
        assertEquals(PairingFailure.DECLINED, listener.await())
        assertTrue(waited.isCompleted)
    }

    @Test fun aRevealThatBreaksItsCommitmentIsAMismatch() = runBlocking<Unit> {
        val pipe = Pipe()
        val listener = async { exchangePairing(pipe.b, dialed = false, mine = b.certificate, theirs = a.certificate, ask = { error("no code to show") }) }
        pipe.a.send(Message.Commit(commitment(na)))
        pipe.a.receive()
        pipe.a.send(Message.Reveal(Base64.encode(nb)))
        assertEquals(PairingFailure.MISMATCH, listener.await())
    }

    @Test fun anUnexpectedFrameIsAProtocolFailure() = runBlocking<Unit> {
        val pipe = Pipe()
        val listener = async { exchangePairing(pipe.b, dialed = false, mine = b.certificate, theirs = a.certificate, ask = { true }) }
        pipe.a.send(Message.Ping)
        assertEquals(PairingFailure.PROTOCOL, listener.await())
        pipe.cut()
        assertNull(pipe.a.receive())
    }
}
