package io.gitlab.marcosfariasdev.tyba.core.library

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The shortest password an encrypted backup takes (ADR 0086). */
public const val BACKUP_PASSWORD_MIN: Int = 8

/** Argon2id cost, stored in each file's header so a later change keeps old files readable. */
internal data class KdfParams(val iterations: Int, val memoryKiB: Int, val parallelism: Int)

// why: RFC 9106's second recommended setting, for devices that cannot spare 2 GiB
internal val DEFAULT_KDF = KdfParams(iterations = 3, memoryKiB = 64 * 1024, parallelism = 4)

// why: a crafted header must not make a restore allocate gigabytes or spin for minutes
private val MAX_KDF = KdfParams(iterations = 10, memoryKiB = 256 * 1024, parallelism = 16)

private val MAGIC = "TYBA-ENC".encodeToByteArray()
private const val CONTAINER_VERSION: Byte = 1
private const val KDF_ARGON2ID: Byte = 1
private const val SALT_BYTES = 16
private const val NONCE_BYTES = 12
private const val TAG_BITS = 128
private const val HEADER_BYTES = 8 + 1 + 1 + 4 + 4 + 1 + SALT_BYTES + NONCE_BYTES

private val random = SecureRandom()

/** True when [bytes] start like an encrypted backup, so a restore must ask for its password. */
public fun isEncryptedBackup(bytes: ByteArray): Boolean = bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

/**
 * `TYBA-ENC`, container version, KDF id, Argon2id iterations, memory (KiB) and lanes, salt, GCM nonce, then AES-256-GCM over [payload].
 * The header is the GCM associated data, so a changed cost or salt fails like a wrong password.
 */
internal fun encryptBackup(payload: ByteArray, password: String, kdf: KdfParams = DEFAULT_KDF): ByteArray {
    val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
    val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
    val header = ByteBuffer.allocate(HEADER_BYTES).put(MAGIC).put(CONTAINER_VERSION).put(KDF_ARGON2ID)
        .putInt(kdf.iterations).putInt(kdf.memoryKiB).put(kdf.parallelism.toByte()).put(salt).put(nonce).array()
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(deriveKey(password, salt, kdf), "AES"), GCMParameterSpec(TAG_BITS, nonce))
    cipher.updateAAD(header)
    return header + cipher.doFinal(payload)
}

/** The payload of an [encryptBackup] file; [BackupRejected] for a wrong password, a damaged file or a header out of bounds. */
internal fun decryptBackup(bytes: ByteArray, password: String): ByteArray {
    if (!isEncryptedBackup(bytes) || bytes.size < HEADER_BYTES + TAG_BITS / 8) throw BackupRejected("Not an encrypted backup file")
    val buf = ByteBuffer.wrap(bytes, MAGIC.size, HEADER_BYTES - MAGIC.size)
    val version = buf.get()
    if (version != CONTAINER_VERSION) throw BackupRejected("Unsupported encrypted backup version $version")
    if (buf.get() != KDF_ARGON2ID) throw BackupRejected("Unknown key derivation in this backup")
    val kdf = KdfParams(iterations = buf.int, memoryKiB = buf.int, parallelism = buf.get().toInt())
    if (kdf.iterations !in 1..MAX_KDF.iterations || kdf.memoryKiB !in 8 * kdf.parallelism..MAX_KDF.memoryKiB || kdf.parallelism !in 1..MAX_KDF.parallelism) {
        throw BackupRejected("Key derivation settings out of bounds")
    }
    val salt = ByteArray(SALT_BYTES).also(buf::get)
    val nonce = ByteArray(NONCE_BYTES).also(buf::get)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(deriveKey(password, salt, kdf), "AES"), GCMParameterSpec(TAG_BITS, nonce))
    cipher.updateAAD(bytes, 0, HEADER_BYTES)
    return try {
        cipher.doFinal(bytes, HEADER_BYTES, bytes.size - HEADER_BYTES)
    } catch (e: GeneralSecurityException) {
        throw BackupRejected("Wrong password, or the file is damaged")
    }
}

private fun deriveKey(password: String, salt: ByteArray, kdf: KdfParams): ByteArray {
    val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id).withVersion(Argon2Parameters.ARGON2_VERSION_13)
        .withIterations(kdf.iterations).withMemoryAsKB(kdf.memoryKiB).withParallelism(kdf.parallelism).withSalt(salt).build()
    val chars = password.toCharArray()
    return try {
        ByteArray(32).also { Argon2BytesGenerator().apply { init(params) }.generateBytes(chars, it) }
    } finally {
        chars.fill('\u0000')
    }
}
