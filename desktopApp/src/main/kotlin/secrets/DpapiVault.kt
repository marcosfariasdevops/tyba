package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.AesGcmVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom

/** The file next to the database that holds the DPAPI-protected vault key. */
internal const val DPAPI_KEY_FILE = "vault.key"

/** Ties the blob to this use, so one protected for something else does not open as the vault key. It is public, so it keeps out no other program of the same user. */
internal val DPAPI_ENTROPY: ByteArray = "io.gitlab.marcosfariasdev.tyba.vault.v1".encodeToByteArray()

/** Windows DPAPI, current-user scope. */
internal interface Dpapi {
    /** [plain] protected under [entropy]; throws [SecretVaultException] when DPAPI fails. */
    fun protect(plain: ByteArray, entropy: ByteArray): ByteArray

    /**
     * What [protect] protected, or null when DPAPI says that [blob] does not open (another user or profile, a reset profile, damaged bytes).
     * Throws [SecretVaultException] on any other failure, after which it may open later.
     */
    fun unprotect(blob: ByteArray, entropy: ByteArray): ByteArray?
}

private const val KEY_BYTES = 32
private const val KEPT_ASIDE = 3
private const val ASIDE_INFIX = ".lost-"

/**
 * The Windows vault (#809): AES-256-GCM under a key that DPAPI protects, the blob kept in [dataDir] next to the database.
 * An open tries `vault.key` first, then the set-aside `vault.key.lost-<millis>` blobs newest first. A blob that does not open
 * (the data copied to another user or profile) is "key lost": the old `vault.key` is moved aside as `vault.key.lost-<millis>`,
 * the newest 3 are kept and older ones deleted, and a new key is made on the next use. So a key moved aside opens again if the data
 * goes back to its user (ADR 0023). A blob that cannot be read or written, or any other DPAPI failure, throws [SecretVaultException]:
 * the vault is unavailable and secret writes are refused. The Credential Manager (`CredWrite`) was the alternative; DPAPI has no size limit and no roaming.
 */
internal fun dpapiVault(
    dataDir: File,
    dpapi: Dpapi = WindowsDpapi(),
    random: (Int) -> ByteArray = ::randomBytes,
    now: () -> Long = System::currentTimeMillis,
    io: CoroutineDispatcher = Dispatchers.IO,
): SecretVault = AesGcmVault(SecretBackend.WINDOWS_DATA_PROTECTION, DpapiKey(File(dataDir, DPAPI_KEY_FILE), dpapi, random, now, io)::key)

private fun randomBytes(size: Int): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }

internal class DpapiKey(
    private val file: File,
    private val dpapi: Dpapi,
    private val random: (Int) -> ByteArray,
    private val now: () -> Long,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()
    private var cached: ByteArray? = null
    private var failure: SecretVaultException? = null

    suspend fun key(): ByteArray = lock.withLock {
        cached?.let { return it.copyOf() }
        // why: a store that failed stays failed for the run, so every secret setting does not retry it
        failure?.let { throw it }
        try {
            val key = withContext(io) { existing() ?: create() }
            cached = key
            key.copyOf()
        } catch (e: SecretVaultException) {
            failure = e
            throw e
        }
    }

    private fun aside(): List<File> = file.parentFile.listFiles { f -> f.name.startsWith(DPAPI_KEY_FILE + ASIDE_INFIX) }.orEmpty()
        .sortedByDescending { it.name.removePrefix(DPAPI_KEY_FILE + ASIDE_INFIX).toLongOrNull() ?: -1L }

    private fun existing(): ByteArray? = (listOf(file).filter { it.exists() } + aside()).firstNotNullOfOrNull(::open)

    private fun open(blobFile: File): ByteArray? {
        val blob = try {
            blobFile.readBytes()
        } catch (e: IOException) {
            throw SecretVaultException("cannot read the vault key", e)
        }
        return dpapi.unprotect(blob, DPAPI_ENTROPY)?.takeIf { it.size == KEY_BYTES }
    }

    private fun setAside() {
        if (!file.exists()) return
        try {
            Files.move(file.toPath(), File(file.parentFile, DPAPI_KEY_FILE + ASIDE_INFIX + now()).toPath(), StandardCopyOption.ATOMIC_MOVE)
            aside().drop(KEPT_ASIDE).forEach { it.delete() }
        } catch (e: IOException) {
            throw SecretVaultException("cannot set the old vault key aside", e)
        }
    }

    private fun create(): ByteArray {
        val key = random(KEY_BYTES)
        val blob = dpapi.protect(key, DPAPI_ENTROPY)
        val tmp = File(file.parentFile, "$DPAPI_KEY_FILE.tmp")
        try {
            file.parentFile.mkdirs()
            setAside()
            tmp.writeBytes(blob)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: IOException) {
            tmp.delete()
            throw SecretVaultException("cannot write the vault key", e)
        }
        return key
    }
}

@Structure.FieldOrder("cbData", "pbData")
internal class DataBlob() : Structure() {
    @JvmField var cbData: Int = 0

    @JvmField var pbData: Pointer? = null

    constructor(bytes: ByteArray) : this() {
        cbData = bytes.size
        pbData = Memory(maxOf(bytes.size, 1).toLong()).also { it.write(0, bytes, 0, bytes.size) }
    }

    fun bytes(): ByteArray = pbData?.getByteArray(0, cbData) ?: ByteArray(0)

    /** Zeroes the native memory made from the constructor's bytes. */
    fun wipe() {
        (pbData as? Memory)?.clear()
    }
}

// why: JNA binds a method to the C function of the same name, so the names are the Windows API's, not camel case
@Suppress("FunctionName")
internal interface Crypt32 : Library {
    fun CryptProtectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean

    fun CryptUnprotectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean
}

// why: JNA binds a method to the C function of the same name, so the names are the Windows API's, not camel case
@Suppress("FunctionName")
internal interface Kernel32 : Library {
    fun LocalFree(memory: Pointer?): Pointer?
}

private const val CRYPTPROTECT_UI_FORBIDDEN = 0x1

private const val ERROR_INVALID_DATA = 13
private const val ERROR_INVALID_PARAMETER = 87
private const val NTE_BAD_KEY_STATE = 0x8009000B.toInt()

// why: "key lost" replaces the key, so only the answers about the blob itself count: damaged bytes or other entropy, bytes that are no blob, and
// the master key of another user or profile. Anything else, such as a user profile that is not loaded (ERROR_FILE_NOT_FOUND), may pass
private val DOES_NOT_OPEN = setOf(ERROR_INVALID_DATA, ERROR_INVALID_PARAMETER, NTE_BAD_KEY_STATE)

/** CryptProtectData and CryptUnprotectData over JNA. Flags 0 is current-user scope; UI is forbidden, so a failure never opens a prompt. */
internal class WindowsDpapi(
    loadCrypt32: () -> Crypt32 = { Native.load("Crypt32", Crypt32::class.java) },
    loadKernel32: () -> Kernel32 = { Native.load("Kernel32", Kernel32::class.java) },
    private val lastError: () -> Int = { Native.getLastError() },
) : Dpapi {
    private val crypt32: Crypt32 by lazy(loadCrypt32)
    private val kernel32: Kernel32 by lazy(loadKernel32)

    override fun protect(plain: ByteArray, entropy: ByteArray): ByteArray {
        val input = DataBlob(plain)
        val out = DataBlob()
        var error = 0
        return try {
            val ok = try {
                crypt32.CryptProtectData(input, null, DataBlob(entropy), null, null, CRYPTPROTECT_UI_FORBIDDEN, out).also {
                    if (!it) error = lastError()
                }
            } catch (e: UnsatisfiedLinkError) {
                throw SecretVaultException("DPAPI is not available", e)
            }
            if (!ok) throw SecretVaultException("CryptProtectData failed (error $error)")
            take(out)
        } finally {
            input.wipe()
            free(out)
        }
    }

    override fun unprotect(blob: ByteArray, entropy: ByteArray): ByteArray? {
        val out = DataBlob()
        var error = 0
        return try {
            val ok = try {
                crypt32.CryptUnprotectData(DataBlob(blob), null, DataBlob(entropy), null, null, CRYPTPROTECT_UI_FORBIDDEN, out).also {
                    if (!it) error = lastError()
                }
            } catch (e: UnsatisfiedLinkError) {
                throw SecretVaultException("DPAPI is not available", e)
            }
            when {
                ok -> take(out, wipe = true)
                error in DOES_NOT_OPEN -> null
                else -> throw SecretVaultException("CryptUnprotectData failed (error $error)")
            }
        } finally {
            free(out)
        }
    }

    // why: DPAPI allocates the output with LocalAlloc, so it is copied out, zeroed when it is plaintext, and freed here
    private fun take(out: DataBlob, wipe: Boolean = false): ByteArray = try {
        out.bytes().also {
            if (wipe) out.pbData?.setMemory(0, out.cbData.toLong(), 0.toByte())
        }
    } finally {
        free(out)
    }

    private fun free(out: DataBlob) {
        out.pbData?.let { kernel32.LocalFree(it) }
        out.pbData = null
        out.cbData = 0
    }
}
