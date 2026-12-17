package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.AesGcmVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.SecureRandom

/** The `OSStatus` values of Security.framework this vault tells apart. */
internal object KeychainStatus {
    const val SUCCESS = 0
    const val USER_CANCELED = -128
    const val DUPLICATE_ITEM = -25299
    const val ITEM_NOT_FOUND = -25300
    const val AUTH_FAILED = -25293
    const val INTERACTION_NOT_ALLOWED = -25308
}

/** What looking the vault key up in the Keychain found. */
internal sealed interface KeychainRead {
    class Found(val key: ByteArray) : KeychainRead
    data object NotFound : KeychainRead

    /** The lookup succeeded but returned no data. */
    data object NoData : KeychainRead

    class Failed(val status: Int) : KeychainRead
}

/** The one Keychain item that holds the vault key. */
internal interface Keychain {
    fun read(): KeychainRead

    /** Adds the item and returns its `OSStatus`. */
    fun add(key: ByteArray): Int
}

private const val KEY_BYTES = 32

private val USER_DECISIONS = setOf(KeychainStatus.USER_CANCELED, KeychainStatus.AUTH_FAILED, KeychainStatus.INTERACTION_NOT_ALLOWED)

/**
 * The macOS vault (#808): AES-256-GCM under a key the Keychain holds as a generic password item.
 * A denied or cancelled prompt, or any other failure, throws [SecretVaultException], which SecretSettings shows as `UNAVAILABLE` (secret writes refused);
 * a deleted item makes a new key on the next use, so what the old one sealed is "key lost".
 */
internal fun keychainVault(
    keychain: Keychain = SecurityKeychain,
    random: (Int) -> ByteArray = ::randomBytes,
    io: CoroutineDispatcher = Dispatchers.IO,
): SecretVault = AesGcmVault(SecretBackend.KEYCHAIN, KeychainKey(keychain, random, io)::key)

private fun randomBytes(size: Int): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }

/** The key, kept in memory once the Keychain gave it so one prompt serves the whole run; a denied prompt stays denied for the run, any other failure is asked again. */
internal class KeychainKey(
    private val keychain: Keychain,
    private val random: (Int) -> ByteArray,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()
    private var cached: ByteArray? = null
    private var denied: SecretVaultException? = null

    suspend fun key(): ByteArray = lock.withLock {
        cached?.let { return it.copyOf() }
        // why: a denied or cancelled prompt is the user's answer for this run, so it is asked once, not once per secret setting
        denied?.let { throw it }
        val key = withContext(io) { lookup() }
        cached = key
        key.copyOf()
    }

    private fun lookup(): ByteArray = when (val read = keychain.read()) {
        is KeychainRead.Found -> read.key
        is KeychainRead.Failed -> throw unavailable("read", read.status)
        KeychainRead.NoData -> throw SecretVaultException("Keychain returned no data")
        KeychainRead.NotFound -> create()
    }

    private fun create(): ByteArray {
        val key = random(KEY_BYTES)
        return when (val status = keychain.add(key)) {
            KeychainStatus.SUCCESS -> key

            // why: another process made the item between our read and add; its key wins, so both sides seal under one key
            KeychainStatus.DUPLICATE_ITEM -> when (val read = keychain.read()) {
                is KeychainRead.Found -> read.key
                is KeychainRead.Failed -> throw unavailable("read", read.status)
                KeychainRead.NotFound, KeychainRead.NoData -> throw unavailable("add", status)
            }

            else -> throw unavailable("add", status)
        }
    }

    private fun unavailable(step: String, status: Int): SecretVaultException {
        val e = SecretVaultException("Keychain $step failed (OSStatus $status)")
        if (status in USER_DECISIONS) denied = e
        return e
    }
}

private const val SERVICE = "io.gitlab.marcosfariasdev.tyba"
private const val ACCOUNT = "vault-key"
private const val UTF8 = 0x08000100

// why: JNA binds a method to the C function of the same name, so the names are the framework's, not camel case
@Suppress("FunctionName")
private interface CoreFoundation : Library {
    fun CFStringCreateWithCString(alloc: Pointer?, value: String, encoding: Int): Pointer?
    fun CFDataCreate(alloc: Pointer?, bytes: ByteArray, length: Long): Pointer?
    fun CFDataGetLength(data: Pointer): Long
    fun CFDataGetBytePtr(data: Pointer): Pointer?
    fun CFDictionaryCreate(alloc: Pointer?, keys: Array<Pointer>, values: Array<Pointer>, count: Long, keyCallbacks: Pointer?, valueCallbacks: Pointer?): Pointer?
    fun CFRelease(ref: Pointer)
}

// why: JNA binds a method to the C function of the same name, so the names are the framework's, not camel case
@Suppress("FunctionName")
private interface Security : Library {
    fun SecItemAdd(attributes: Pointer, result: Pointer?): Int
    fun SecItemCopyMatching(query: Pointer, result: PointerByReference): Int
}

/**
 * The login Keychain through Security.framework over JNA.
 * shortcut: the portable Tyba.app is unsigned, so the data protection keychain (kSecUseDataProtectionKeychain, which needs a keychain access
 * group in a signed app) is not usable; once the app is signed, add that attribute to both dictionaries and the item moves with it.
 */
private object SecurityKeychain : Keychain {
    private val cf: CoreFoundation by lazy { Native.load("CoreFoundation", CoreFoundation::class.java) }
    private val sec: Security by lazy { Native.load("Security", Security::class.java) }
    private val cfLib: NativeLibrary by lazy { NativeLibrary.getInstance("CoreFoundation") }
    private val secLib: NativeLibrary by lazy { NativeLibrary.getInstance("Security") }

    override fun read(): KeychainRead = withRefs { refs ->
        val query = dictionary(refs, baseAttributes(refs) + (secConstant("kSecReturnData") to cfConstant("kCFBooleanTrue")) + (secConstant("kSecMatchLimit") to secConstant("kSecMatchLimitOne")))
        val out = PointerByReference()
        when (val status = sec.SecItemCopyMatching(query, out)) {
            KeychainStatus.SUCCESS -> {
                val data = out.value ?: return@withRefs KeychainRead.NoData
                refs += data
                // why: empty data has no byte pointer; that is an item without a key, not a crash
                val bytes = cf.CFDataGetBytePtr(data) ?: return@withRefs KeychainRead.NoData
                KeychainRead.Found(bytes.getByteArray(0, cf.CFDataGetLength(data).toInt()))
            }

            KeychainStatus.ITEM_NOT_FOUND -> KeychainRead.NotFound

            else -> KeychainRead.Failed(status)
        }
    }

    override fun add(key: ByteArray): Int = withRefs { refs ->
        val value = made(refs, cf.CFDataCreate(null, key, key.size.toLong()))
        val attributes = baseAttributes(refs) +
            (secConstant("kSecValueData") to value) +
            (secConstant("kSecAttrAccessible") to secConstant("kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly"))
        sec.SecItemAdd(dictionary(refs, attributes), null)
    }

    private fun baseAttributes(refs: MutableList<Pointer>): Map<Pointer, Pointer> = mapOf(
        secConstant("kSecClass") to secConstant("kSecClassGenericPassword"),
        secConstant("kSecAttrService") to string(refs, SERVICE),
        secConstant("kSecAttrAccount") to string(refs, ACCOUNT),
    )

    private fun string(refs: MutableList<Pointer>, value: String): Pointer = made(refs, cf.CFStringCreateWithCString(null, value, UTF8))

    private fun dictionary(refs: MutableList<Pointer>, entries: Map<Pointer, Pointer>): Pointer = made(
        refs,
        cf.CFDictionaryCreate(
            null,
            entries.keys.toTypedArray(),
            entries.values.toTypedArray(),
            entries.size.toLong(),
            cfLib.getGlobalVariableAddress("kCFTypeDictionaryKeyCallBacks"),
            cfLib.getGlobalVariableAddress("kCFTypeDictionaryValueCallBacks"),
        ),
    )

    // why: a NULL CoreFoundation object must not be added to refs, since CFRelease(NULL) aborts
    private fun made(refs: MutableList<Pointer>, ref: Pointer?): Pointer {
        val created = ref ?: throw SecretVaultException("CoreFoundation returned NULL")
        refs += created
        return created
    }

    private fun secConstant(name: String): Pointer = secLib.getGlobalVariableAddress(name).getPointer(0)

    private fun cfConstant(name: String): Pointer = cfLib.getGlobalVariableAddress(name).getPointer(0)

    // why: every CF object made here is released once the call is done, whatever it returned
    private fun <T> withRefs(block: (MutableList<Pointer>) -> T): T {
        val refs = mutableListOf<Pointer>()
        try {
            return block(refs)
        } catch (e: UnsatisfiedLinkError) {
            throw SecretVaultException("Security.framework is not available", e)
        } finally {
            refs.forEach { cf.CFRelease(it) }
        }
    }
}
