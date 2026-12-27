package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private fun String.unhex(): ByteArray = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }

private fun ByteArray.hex(): String = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

class PlatformCryptoTest {
    @Test fun sha256OfAbc() = assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Of("abc".encodeToByteArray()).hex())

    @Test fun sha1OfAbc() = assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", sha1Of("abc".encodeToByteArray()).hex())

    @Test fun incrementalDigestEqualsOneShot() {
        val digest = newDigest(DigestAlgorithm.SHA256)
        val data = "abc".encodeToByteArray()
        digest.update(data, 0, 1)
        digest.update(data, 1, 2)
        assertContentEquals(sha256Of(data), digest.finish())
    }

    @Test fun pbkdf2MatchesTheKnownVectors() {
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b", pbkdf2HmacSha256("password", "salt".encodeToByteArray(), 1, 256).hex())
        assertEquals("ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43", pbkdf2HmacSha256("password", "salt".encodeToByteArray(), 2, 256).hex())
    }

    @Test fun aesGcmOpensWhatItSealed() {
        val key = ByteArray(32) { it.toByte() }
        val nonce = ByteArray(12) { (it + 1).toByte() }
        val sealed = aesGcmSeal(key, nonce, 128, "aad".encodeToByteArray(), "payload".encodeToByteArray())
        assertEquals("payload".length + 16, sealed.size)
        assertEquals("payload", aesGcmOpen(key, nonce, 128, "aad".encodeToByteArray(), sealed).decodeToString())
    }

    @Test fun aesGcmRejectsAChangedMessageOrAssociatedData() {
        val key = ByteArray(32) { it.toByte() }
        val nonce = ByteArray(12)
        val sealed = aesGcmSeal(key, nonce, 128, "aad".encodeToByteArray(), "payload".encodeToByteArray())
        assertFailsWith<AuthenticationFailed> { aesGcmOpen(key, nonce, 128, "other".encodeToByteArray(), sealed) }
        assertFailsWith<AuthenticationFailed> { aesGcmOpen(key, nonce, 128, "aad".encodeToByteArray(), sealed.also { it[0] = (it[0] + 1).toByte() }) }
    }

    @Test fun aesGcmRejectsAMessageShorterThanItsTag() {
        val key = ByteArray(32)
        for (size in listOf(0, 1, 15)) assertFailsWith<AuthenticationFailed> { aesGcmOpen(key, ByteArray(12), 128, ByteArray(0), ByteArray(size)) }
    }

    @Test fun aesGcmSealsAnEmptyMessageToItsTag() {
        val key = ByteArray(32)
        val sealed = aesGcmSeal(key, ByteArray(12), 128, ByteArray(0), ByteArray(0))
        // why: test case 13 of the GCM specification
        assertEquals("530f8afbc74536b9a963b4f1c4cb738b", sealed.hex())
        assertEquals(0, aesGcmOpen(key, ByteArray(12), 128, ByteArray(0), sealed).size)
    }

    // why: a wrong key size is a mistake of the caller, not a wrong password, so it must not read as AuthenticationFailed
    @Test fun aesGcmRefusesAKeyOfAWrongSize() {
        val failure = assertFails { aesGcmOpen(ByteArray(31), ByteArray(12), 128, ByteArray(0), ByteArray(16)) }
        assertFalse(failure is AuthenticationFailed)
        assertFails { aesGcmSeal(ByteArray(31), ByteArray(12), 128, ByteArray(0), ByteArray(0)) }
    }

    @Test fun argon2idIsDeterministicAndDependsOnThePassword() {
        val salt = ByteArray(16) { it.toByte() }
        val a = argon2idKey("password", salt, 1, 64, 1, 32)
        assertEquals(32, a.size)
        assertContentEquals(a, argon2idKey("password", salt, 1, 64, 1, 32))
        assertFalse(a.contentEquals(argon2idKey("passwore", salt, 1, 64, 1, 32)))
    }

    @Test fun ed25519VerifiesRfc8032TestVector1() {
        val publicKey = "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a".unhex()
        val signature = ("e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b").unhex()
        assertEquals(ED25519_PUBLIC_KEY_SIZE, publicKey.size)
        assertEquals(ED25519_SIGNATURE_SIZE, signature.size)
        assertTrue(ed25519Verify(signature, publicKey, ByteArray(0)))
        assertFalse(ed25519Verify(signature, publicKey, byteArrayOf(1)))
    }

    @Test fun x25519PublicKeyMatchesRfc7748() = assertEquals(
        "8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a",
        x25519PublicKey("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a".unhex()).hex(),
    )

    @Test fun x25519RefusesAShortPrivateKey() {
        assertFails { x25519PublicKey(ByteArray(31)) }
    }

    @Test fun x25519PrivateKeyIsClamped() {
        val k = x25519PrivateKey(secureRandom())
        assertEquals(X25519_KEY_SIZE, k.size)
        assertEquals(0, k[0].toInt() and 7)
        assertEquals(0x40, k[31].toInt() and 0xC0)
    }

    @Test fun secureRandomStaysInBoundsAndVaries() {
        val random = secureRandom()
        assertTrue((1..200).all { random.nextInt(7) in 0 until 7 })
        assertNotEquals(random.nextBytes(16).hex(), random.nextBytes(16).hex())
    }

    @Test fun constantTimeEqualsComparesContent() {
        assertTrue(constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1, 2)))
        assertFalse(constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1, 3)))
        assertFalse(constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1)))
    }
}
