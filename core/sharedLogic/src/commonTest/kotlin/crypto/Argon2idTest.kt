package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class Argon2idTest {
    private fun ByteArray.hex() = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun counting(size: Int) = ByteArray(size) { it.toByte() }

    private fun key(iterations: Int, memoryKiB: Int, lanes: Int, size: Int) = argon2id("correct horse battery".encodeToByteArray(), counting(16), Argon2Cost(iterations, memoryKiB, lanes), size).hex()

    // why: the digests come from Python's hashlib.blake2b
    @Test fun blake2bMatchesAnotherImplementation() {
        assertEquals(
            "ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d17d87c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923",
            blake2b("abc".encodeToByteArray(), 64).hex(),
        )
        // why: a message of exactly one block is its last block too
        assertEquals("e6992372ab022447b34f6d6032fbab707a11adef", blake2b(counting(128), 20).hex())
        assertEquals(
            "d9cf5983dc6b34c0fa1f0226926855ad3eccd2bcdcd8f8053b9a80664d33b5afcc32fd21c70ea14f4ef50ca97c3203c4d1803159f0e01bb6cb1d1c83db52b63c",
            blake2b(counting(300), 64).hex(),
        )
    }

    // why: the keys come from the reference implementation through Python (argon2-cffi hash_secret_raw, Argon2id, version 1.3)
    @Test fun keysMatchTheReferenceImplementation() {
        assertEquals("0dfe509cfb319e6f63967799aad3c4d9ce06d7e9abef9f74dcc45d30eda9d60c", key(1, 8, 1, 32))
        assertEquals("942ad77f76a84245162edfcedcafb82b1a322676e744fd411bc552e70a64835e", key(3, 64, 4, 32))
        // why: segments longer than the 128 picks made at a time
        assertEquals("138962ba7e5b772fc5377f33641e84830d8a30976b56d55e8cdf666e3b286b32", key(2, 1100, 1, 32))
    }

    @Test fun shortAndLongKeysMatchTheReferenceImplementation() {
        assertEquals("56aa6b1a", key(1, 16, 2, 4))
        // why: memory that is no multiple of the lanes' segments, and a key longer than one digest
        assertEquals("d705e0c37e92dae6f1e8a32df6e38bf0427dc84274bd20b8e7898224c872ab2c184eef7649500539eaebb27a5e57b41727beb953744fc9b21bfc082ad330f250bd", key(4, 100, 3, 65))
    }

    @Test fun aCostOrASizeWithNoMeaningIsRefused() {
        assertFailsWith<IllegalArgumentException> { Argon2Cost(0, 8, 1) }
        assertFailsWith<IllegalArgumentException> { Argon2Cost(1, 8, 0) }
        assertFailsWith<IllegalArgumentException> { Argon2Cost(1, 31, 4) }
        assertFailsWith<IllegalArgumentException> { key(1, 8, 1, 0) }
        assertFailsWith<IllegalArgumentException> { blake2b(ByteArray(0), 65) }
    }
}
