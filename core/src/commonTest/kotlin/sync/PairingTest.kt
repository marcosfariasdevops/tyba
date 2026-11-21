package io.gitlab.marcosfariasdev.tyba.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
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
        val back = DeviceIdentity.decode(a.encode())!!
        assertEquals(a.id, back.id)
        assertEquals(a.id, deviceIdOf(certificateOf(a.certificateText)))
    }
}
