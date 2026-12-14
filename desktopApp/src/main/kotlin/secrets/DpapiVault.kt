package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import com.sun.jna.LastErrorException
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.AesGcmVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom

/** The file next to the database that holds the DPAPI-protected vault key. */
internal const val DPAPI_KEY_FILE = "vault.key"

/** App-specific entropy: another program running as the same user cannot unprotect the blob without knowing it. */
internal val DPAPI_ENTROPY: ByteArray = "io.gitlab.marcosfariasdev.tyba.vault.v1".encodeToByteArray()

/** Windows DPAPI, current-user scope. */
internal interface Dpapi {
    /** [plain] protected under [entropy]; throws [SecretVaultException] when DPAPI cannot be called. */
    fun protect(plain: ByteArray, entropy: ByteArray): ByteArray

    /** What [protect] protected, or null when [blob] does not open (another user or profile, a reset profile, damaged bytes). */
    fun unprotect(blob: ByteArray, entropy: ByteArray): ByteArray?
}

private const val KEY_BYTES = 32
private const val KEPT_ASIDE = 3
private const val ASIDE_INFIX = ".lost-"

/**
 * The Windows vault (#809): AES-256-GCM under a key that DPAPI protects, the blob kept in [dataDir] next to the database.
 * A blob that does not open (a profile reset, a copy to another user, a roaming profile not loaded yet) is "key lost": it is moved aside as
 * `vault.key.lost-<millis>` (the last 3 kept), never deleted, and a new key is made on the next use. Every open tries the set-aside
 * blobs first, so a store that comes back opens what its key sealed (ADR 0023). A blob that cannot be read or written, or DPAPI failing to run, throws [SecretVaultException], "no store".
 * The Credential Manager (`CredWrite`) was the alternative; DPAPI has no size limit and no roaming.
 */
internal fun dpapiVault(dataDir: File, dpapi: Dpapi = WindowsDpapi, random: (Int) -> ByteArray = ::randomBytes, now: () -> Long = System::currentTimeMillis): SecretVault = AesGcmVault(DpapiKey(File(dataDir, DPAPI_KEY_FILE), dpapi, random, now)::key)

private fun randomBytes(size: Int): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }

internal class DpapiKey(private val file: File, private val dpapi: Dpapi, private val random: (Int) -> ByteArray, private val now: () -> Long) {
    private val lock = Mutex()
    private var cached: ByteArray? = null
    private var failure: SecretVaultException? = null

    suspend fun key(): ByteArray = lock.withLock {
        cached?.let { return it.copyOf() }
        // why: a store that failed stays failed for the run, so every secret setting does not retry it
        failure?.let { throw it }
        try {
            val key = existing() ?: create()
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
}

// why: JNA binds a method to the C function of the same name, so the names are the Windows API's, not camel case
@Suppress("FunctionName")
private interface Crypt32 : Library {
    // why: declaring LastErrorException makes JNA capture GetLastError for the call, which Native.getLastError() reads as 0 otherwise
    @Throws(LastErrorException::class)
    fun CryptProtectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean

    @Throws(LastErrorException::class)
    fun CryptUnprotectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean
}

// why: JNA binds a method to the C function of the same name, so the names are the Windows API's, not camel case
@Suppress("FunctionName")
private interface Kernel32 : Library {
    fun LocalFree(memory: Pointer?): Pointer?
}

private const val CRYPTPROTECT_UI_FORBIDDEN = 0x1

/** CryptProtectData and CryptUnprotectData over JNA. Flags 0 is current-user scope; UI is forbidden, so a failure never opens a prompt. */
private object WindowsDpapi : Dpapi {
    private val crypt32: Crypt32 by lazy { Native.load("Crypt32", Crypt32::class.java) }
    private val kernel32: Kernel32 by lazy { Native.load("Kernel32", Kernel32::class.java) }

    override fun protect(plain: ByteArray, entropy: ByteArray): ByteArray {
        val out = DataBlob()
        val ok = try {
            crypt32.CryptProtectData(DataBlob(plain), null, DataBlob(entropy), null, null, CRYPTPROTECT_UI_FORBIDDEN, out)
        } catch (e: UnsatisfiedLinkError) {
            throw SecretVaultException("DPAPI is not available", e)
        } catch (e: LastErrorException) {
            throw SecretVaultException("CryptProtectData failed (error ${e.errorCode})", e)
        }
        if (!ok) throw SecretVaultException("CryptProtectData failed")
        return take(out)
    }

    override fun unprotect(blob: ByteArray, entropy: ByteArray): ByteArray? {
        val out = DataBlob()
        val ok = try {
            crypt32.CryptUnprotectData(DataBlob(blob), null, DataBlob(entropy), null, null, CRYPTPROTECT_UI_FORBIDDEN, out)
        } catch (e: UnsatisfiedLinkError) {
            throw SecretVaultException("DPAPI is not available", e)
        } catch (e: LastErrorException) {
            // why: a blob that does not open (other user or profile, damaged) fails with an error code; that is "key lost", not "no store"
            return null
        }
        return if (ok) take(out) else null
    }

    // why: DPAPI allocates the output with LocalAlloc, so it is copied out and freed here
    private fun take(out: DataBlob): ByteArray = out.bytes().also { kernel32.LocalFree(out.pbData) }
}
