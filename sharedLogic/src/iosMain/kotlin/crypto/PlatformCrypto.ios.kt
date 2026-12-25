@file:OptIn(ExperimentalForeignApi::class, DelicateCryptographyApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import dev.whyoleg.cryptography.BinarySize.Companion.bits
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.EdDSA
import dev.whyoleg.cryptography.algorithms.XDH
import dev.whyoleg.cryptography.operations.IvAuthenticatedCipher
import dev.whyoleg.cryptography.providers.cryptokit.CryptoKit
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.CC_SHA1_CTX
import platform.CoreCrypto.CC_SHA1_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA1_Final
import platform.CoreCrypto.CC_SHA1_Init
import platform.CoreCrypto.CC_SHA1_Update
import platform.CoreCrypto.CC_SHA256_CTX
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA256_Final
import platform.CoreCrypto.CC_SHA256_Init
import platform.CoreCrypto.CC_SHA256_Update
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import kotlin.random.Random

/** Calls [block] with a pointer to this array's bytes; an empty array has no address, so it gets a pointer to a spare byte. */
private inline fun <R> ByteArray.pinned(block: (CPointer<ByteVar>) -> R): R = (if (isEmpty()) ByteArray(1) else this).usePinned { block(it.addressOf(0)) }

// why: CommonCrypto's context is a plain struct, so it lives in an array the garbage collector frees
private class Sha256Digest : Digest {
    private val context = ByteArray(sizeOf<CC_SHA256_CTX>().toInt()).also { c -> c.pinned { CC_SHA256_Init(it.reinterpret()) } }

    override fun update(bytes: ByteArray, offset: Int, length: Int) {
        checkRange(bytes, offset, length)
        if (length > 0) context.pinned { c -> bytes.usePinned { CC_SHA256_Update(c.reinterpret(), it.addressOf(offset), length.convert()) } }
    }

    override fun finish(): ByteArray = ByteArray(CC_SHA256_DIGEST_LENGTH).also { out ->
        context.pinned { c ->
            out.pinned { CC_SHA256_Final(it.reinterpret(), c.reinterpret()) }
            CC_SHA256_Init(c.reinterpret())
        }
    }
}

private class Sha1Digest : Digest {
    private val context = ByteArray(sizeOf<CC_SHA1_CTX>().toInt()).also { c -> c.pinned { CC_SHA1_Init(it.reinterpret()) } }

    override fun update(bytes: ByteArray, offset: Int, length: Int) {
        checkRange(bytes, offset, length)
        if (length > 0) context.pinned { c -> bytes.usePinned { CC_SHA1_Update(c.reinterpret(), it.addressOf(offset), length.convert()) } }
    }

    override fun finish(): ByteArray = ByteArray(CC_SHA1_DIGEST_LENGTH).also { out ->
        context.pinned { c ->
            out.pinned { CC_SHA1_Final(it.reinterpret(), c.reinterpret()) }
            CC_SHA1_Init(c.reinterpret())
        }
    }
}

// why: the C functions read past a wrong length instead of failing
private fun checkRange(bytes: ByteArray, offset: Int, length: Int) {
    if (offset < 0 || length < 0 || length > bytes.size - offset) throw IndexOutOfBoundsException("offset $offset, length $length, size ${bytes.size}")
}

internal actual fun newDigest(algorithm: DigestAlgorithm): Digest = when (algorithm) {
    DigestAlgorithm.SHA1 -> Sha1Digest()
    DigestAlgorithm.SHA256 -> Sha256Digest()
}

private object SecureKotlinRandom : Random() {
    override fun nextBits(bitCount: Int): Int = if (bitCount == 0) 0 else nextInt() ushr (Int.SIZE_BITS - bitCount)

    override fun nextInt(): Int = nextBytes(ByteArray(Int.SIZE_BYTES)).fold(0) { value, byte -> (value shl Byte.SIZE_BITS) or (byte.toInt() and 0xff) }

    override fun nextBytes(array: ByteArray): ByteArray {
        if (array.isEmpty()) return array
        val status = array.usePinned { SecRandomCopyBytes(kSecRandomDefault, array.size.convert(), it.addressOf(0)) }
        // why: on a failure the array holds no random bytes, and a key made of it would be a known one
        check(status == errSecSuccess) { "SecRandomCopyBytes failed: $status" }
        return array
    }

    override fun nextBytes(array: ByteArray, fromIndex: Int, toIndex: Int): ByteArray = array.also { nextBytes(ByteArray(toIndex - fromIndex)).copyInto(it, fromIndex) }
}

internal actual fun secureRandom(): Random = SecureKotlinRandom

internal actual fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != b.size) return false
    var different = 0
    for (i in a.indices) different = different or (a[i].toInt() xor b[i].toInt())
    return different == 0
}

internal actual fun pbkdf2HmacSha256(secret: String, salt: ByteArray, iterations: Int, keyBits: Int): ByteArray {
    require(iterations > 0 && keyBits > 0) { "iterations $iterations, key bits $keyBits" }
    val key = ByteArray(keyBits / Byte.SIZE_BITS)
    val status = key.pinned { k ->
        salt.pinned { s ->
            CCKeyDerivationPBKDF(kCCPBKDF2, secret, secret.encodeToByteArray().size.convert(), s.reinterpret(), salt.size.convert(), kCCPRFHmacAlgSHA256, iterations.convert(), k.reinterpret(), key.size.convert())
        }
    }
    check(status == kCCSuccess) { "CCKeyDerivationPBKDF failed: $status" }
    return key
}

private val cryptoKit = CryptographyProvider.CryptoKit

private const val GCM_NONCE_SIZE = 12
private const val GCM_TAG_BITS = 128
private val aesKeySizes = setOf(16, 24, 32)

// why: these are mistakes of the caller, so they fail as such on every platform and never read as a message that is not authentic
private fun gcm(key: ByteArray, nonce: ByteArray, tagBits: Int): IvAuthenticatedCipher {
    require(key.size in aesKeySizes) { "an AES key has 16, 24 or 32 bytes, not ${key.size}" }
    require(nonce.size == GCM_NONCE_SIZE) { "a GCM nonce has $GCM_NONCE_SIZE bytes, not ${nonce.size}" }
    require(tagBits == GCM_TAG_BITS) { "a GCM tag has $GCM_TAG_BITS bits, not $tagBits" }
    return cryptoKit.get(AES.GCM).keyDecoder().decodeFromByteArrayBlocking(AES.Key.Format.RAW, key).cipher(tagBits.bits)
}

internal actual fun aesGcmSeal(key: ByteArray, nonce: ByteArray, tagBits: Int, aad: ByteArray, plain: ByteArray): ByteArray = gcm(key, nonce, tagBits).encryptWithIvBlocking(nonce, plain, aad)

internal actual fun aesGcmOpen(key: ByteArray, nonce: ByteArray, tagBits: Int, aad: ByteArray, sealed: ByteArray): ByteArray {
    val cipher = gcm(key, nonce, tagBits)
    if (sealed.size < GCM_TAG_BITS / Byte.SIZE_BITS) throw AuthenticationFailed(IllegalArgumentException("shorter than its tag"))
    return try {
        cipher.decryptWithIvBlocking(nonce, sealed, aad)
    } catch (e: IllegalStateException) {
        // why: the library turns every CryptoKit error into this type, and the sizes above leave only a tag that does not match
        throw AuthenticationFailed(e)
    }
}

// why: no Apple framework has Argon2id, and libsodium's takes one lane where a backup is made with four
internal actual fun argon2idKey(password: String, salt: ByteArray, iterations: Int, memoryKiB: Int, parallelism: Int, keyBytes: Int): ByteArray {
    val secret = password.encodeToByteArray()
    return try {
        argon2id(secret, salt, Argon2Cost(iterations, memoryKiB, parallelism), keyBytes)
    } finally {
        secret.fill(0)
    }
}

internal actual fun ed25519Verify(signature: ByteArray, publicKey: ByteArray, message: ByteArray): Boolean {
    // why: CryptoKit accepts encodings Bouncy Castle refuses, and a signature must be valid on every platform or on none
    if (!strictEd25519(signature, publicKey)) return false
    val key = try {
        cryptoKit.get(EdDSA).publicKeyDecoder(EdDSA.Curve.Ed25519).decodeFromByteArrayBlocking(EdDSA.PublicKey.Format.RAW, publicKey)
    } catch (_: IllegalStateException) {
        // why: bytes that are no point of the curve are a key nothing verifies under, as on the other platforms
        return false
    }
    return key.signatureVerifier().tryVerifySignatureBlocking(message, signature)
}

internal actual fun x25519PublicKey(privateKey: ByteArray): ByteArray {
    require(privateKey.size == X25519_KEY_SIZE) { "an X25519 key has $X25519_KEY_SIZE bytes, not ${privateKey.size}" }
    val key = cryptoKit.get(XDH).privateKeyDecoder(XDH.Curve.X25519).decodeFromByteArrayBlocking(XDH.PrivateKey.Format.RAW, privateKey)
    return key.getPublicKeyBlocking().encodeToByteArrayBlocking(XDH.PublicKey.Format.RAW)
}
