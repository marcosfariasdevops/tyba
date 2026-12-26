package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.AuthenticationFailed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.aesGcmOpen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.aesGcmSeal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom

/** The platform store a [SecretVault] seals secret settings through (ADR 0023). */
public enum class SecretBackend {
    ANDROID_KEYSTORE,
    SYSTEM_KEYRING,
    KEYCHAIN,
    WINDOWS_DATA_PROTECTION,
}

/**
 * The platform's secret store, the one seam secret settings are sealed through (ADR 0023).
 * A platform adapter lives in its app and is handed to the settings store; without one, secret settings stay plain text.
 */
public interface SecretVault {
    /** The store this vault seals through, for a screen to name it. */
    public val store: SecretBackend

    /** [plain] sealed and bound to [aad]; throws [SecretVaultException] when the store cannot be reached. */
    public suspend fun seal(plain: ByteArray, aad: ByteArray): ByteArray

    /** What [seal] sealed under the same [aad]; throws [SecretVaultException] when it does not open (a lost key, other [aad], changed bytes) or the store cannot be reached. */
    public suspend fun open(sealed: ByteArray, aad: ByteArray): ByteArray
}

/** Why a [SecretVault] could not seal or open a value. */
public enum class SecretFailure {
    /** The store answered, and nothing it has opens the value: its key is lost, or the value was changed or sealed for something else. */
    DOES_NOT_OPEN,

    /** The device keeps the store closed until its owner unlocks it once after a restart. */
    LOCKED,

    /** The system refuses this app the store because of how the app was signed. */
    NOT_ENTITLED,

    /** The store did not answer, for any other reason. */
    STORE_FAILED,
}

/** The secret store could not seal or open a value. Only [SecretFailure.DOES_NOT_OPEN] says that the value is lost; after any other [reason] it may open later. */
public class SecretVaultException(message: String, cause: Throwable? = null, public val reason: SecretFailure = SecretFailure.STORE_FAILED) : Exception(message, cause)

/** Runs [write], which stores a secret on behalf of the user: null once it did, or why the secret store refused, for the screen to say. */
public inline fun secretRefusal(write: () -> Unit): SecretFailure? = try {
    write()
    null
} catch (e: SecretVaultException) {
    e.reason
}

private const val KEY_BYTES = 32
private const val NONCE_BYTES = 12
private const val TAG_BITS = 128

/**
 * AES-256-GCM under a key a platform store keeps as bytes (Secret Service, Keychain, a DPAPI-protected file); [key] returns it, made on
 * first use, or throws [SecretVaultException]. Sealed is a random 96-bit nonce, the cipher text and a 128-bit tag.
 */
public class AesGcmVault(override val store: SecretBackend, private val key: suspend () -> ByteArray) : SecretVault {
    override suspend fun seal(plain: ByteArray, aad: ByteArray): ByteArray {
        val k = aesKey()
        val nonce = secureRandom().nextBytes(NONCE_BYTES)
        return nonce + aesGcmSeal(k, nonce, TAG_BITS, aad, plain)
    }

    override suspend fun open(sealed: ByteArray, aad: ByteArray): ByteArray {
        if (sealed.size < NONCE_BYTES + TAG_BITS / Byte.SIZE_BITS) throw SecretVaultException("too short to be sealed", reason = SecretFailure.DOES_NOT_OPEN)
        val k = aesKey()
        return try {
            aesGcmOpen(k, sealed.copyOf(NONCE_BYTES), TAG_BITS, aad, sealed.copyOfRange(NONCE_BYTES, sealed.size))
        } catch (e: AuthenticationFailed) {
            throw SecretVaultException("does not open", e, SecretFailure.DOES_NOT_OPEN)
        }
    }

    private suspend fun aesKey(): ByteArray = key().also { if (it.size != KEY_BYTES) throw SecretVaultException("not an AES-256 key") }
}
