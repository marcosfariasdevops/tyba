package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import java.math.BigInteger
import java.security.KeyPair
import java.security.cert.X509Certificate
import java.util.Date
import kotlin.random.Random

internal enum class DigestAlgorithm { SHA1, SHA256 }

/** An incremental message digest; make one with [newDigest]. */
internal interface Digest {
    fun update(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size)

    /** The hash of everything fed so far; the digest is reset after it. */
    fun finish(): ByteArray
}

internal expect fun newDigest(algorithm: DigestAlgorithm): Digest

internal fun sha256Of(bytes: ByteArray): ByteArray = newDigest(DigestAlgorithm.SHA256).apply { update(bytes) }.finish()

internal fun sha1Of(bytes: ByteArray): ByteArray = newDigest(DigestAlgorithm.SHA1).apply { update(bytes) }.finish()

/** A cryptographically secure source of random numbers (the platform's SecureRandom). */
internal expect fun secureRandom(): Random

/** Compares in time that does not depend on where the arrays differ. */
internal expect fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean

/** PBKDF2-HMAC-SHA256 of [secret]; the platform clears its copy of the characters afterwards. */
internal expect fun pbkdf2HmacSha256(secret: String, salt: ByteArray, iterations: Int, keyBits: Int): ByteArray

/** A failed AES-GCM open: a wrong key, or data or associated data that were changed. */
internal class AuthenticationFailed(cause: Throwable) : Exception(cause)

/** AES-GCM with a [tagBits] tag over [plain]; [aad] is authenticated but not encrypted. The result is the cipher text followed by the tag. */
internal expect fun aesGcmSeal(key: ByteArray, nonce: ByteArray, tagBits: Int, aad: ByteArray, plain: ByteArray): ByteArray

/** The inverse of [aesGcmSeal]; throws [AuthenticationFailed] when the tag does not match. */
internal expect fun aesGcmOpen(key: ByteArray, nonce: ByteArray, tagBits: Int, aad: ByteArray, sealed: ByteArray): ByteArray

/** Argon2id (version 1.3) of [password] to [keyBytes] bytes; the platform clears its copy of the characters afterwards. */
internal expect fun argon2idKey(password: String, salt: ByteArray, iterations: Int, memoryKiB: Int, parallelism: Int, keyBytes: Int): ByteArray

internal const val ED25519_PUBLIC_KEY_SIZE = 32
internal const val ED25519_SIGNATURE_SIZE = 64

/** True when [signature] is Ed25519's signature of [message] under [publicKey] (32 bytes). */
internal expect fun ed25519Verify(signature: ByteArray, publicKey: ByteArray, message: ByteArray): Boolean

internal const val X25519_KEY_SIZE = 32

/** A self-signed X.509 certificate for [pair]'s public key: subject and issuer CN=tyba, SHA256withECDSA, valid from [notBefore] to [notAfter]. */
internal expect fun selfSignedCertificate(pair: KeyPair, serial: BigInteger, notBefore: Date, notAfter: Date): X509Certificate

/** The X25519 public key of the 32-byte [privateKey]. */
internal expect fun x25519PublicKey(privateKey: ByteArray): ByteArray

/** A fresh X25519 private key from [random], clamped as RFC 7748 asks. */
internal fun x25519PrivateKey(random: Random): ByteArray = random.nextBytes(X25519_KEY_SIZE).also {
    it[0] = (it[0].toInt() and 0xF8).toByte()
    it[X25519_KEY_SIZE - 1] = ((it[X25519_KEY_SIZE - 1].toInt() and 0x7F) or 0x40).toByte()
}
