package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.AuthenticationFailed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.aesGcmOpen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.aesGcmSeal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.argon2idKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import java.nio.ByteBuffer

/** The shortest password an encrypted backup takes (ADR 0008). */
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

private val random = secureRandom()

/** True when [bytes] start like an encrypted backup, so a restore must ask for its password. */
public fun isEncryptedBackup(bytes: ByteArray): Boolean = bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

/**
 * `TYBA-ENC`, container version, KDF id, Argon2id iterations, memory (KiB) and lanes, salt, GCM nonce, then AES-256-GCM over [payload].
 * The header is the GCM associated data, so a changed cost or salt fails like a wrong password.
 */
internal fun encryptBackup(payload: ByteArray, password: String, kdf: KdfParams = DEFAULT_KDF): ByteArray {
    val salt = random.nextBytes(SALT_BYTES)
    val nonce = random.nextBytes(NONCE_BYTES)
    val header = ByteBuffer.allocate(HEADER_BYTES).put(MAGIC).put(CONTAINER_VERSION).put(KDF_ARGON2ID)
        .putInt(kdf.iterations).putInt(kdf.memoryKiB).put(kdf.parallelism.toByte()).put(salt).put(nonce).array()
    return header + aesGcmSeal(deriveKey(password, salt, kdf), nonce, TAG_BITS, header, payload)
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
    return try {
        aesGcmOpen(deriveKey(password, salt, kdf), nonce, TAG_BITS, bytes.copyOfRange(0, HEADER_BYTES), bytes.copyOfRange(HEADER_BYTES, bytes.size))
    } catch (e: AuthenticationFailed) {
        throw WrongBackupPassword(e)
    }
}

private fun deriveKey(password: String, salt: ByteArray, kdf: KdfParams): ByteArray = argon2idKey(password, salt, kdf.iterations, kdf.memoryKiB, kdf.parallelism, 32)
