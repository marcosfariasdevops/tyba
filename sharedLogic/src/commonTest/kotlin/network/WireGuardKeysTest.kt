package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class WireGuardKeysTest {
    private fun b64(hex: String) = Base64.getEncoder().encodeToString(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray())

    @Test fun rfc7748Vector() {
        val priv = b64("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        assertEquals(b64("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"), wireGuardPublicKey(priv))
    }

    @Test fun generatedPairsDifferAndMatch() {
        val a = generateWireGuardKeyPair()
        val b = generateWireGuardKeyPair()
        assertNotEquals(a.privateKey, b.privateKey)
        assertEquals(a.publicKey, wireGuardPublicKey(a.privateKey))
        assertEquals(b.publicKey, wireGuardPublicKey(b.privateKey))
    }

    @Test fun toStringHidesPrivateKey() = assertFalse(generateWireGuardKeyPair().let { it.privateKey in it.toString() })
}
