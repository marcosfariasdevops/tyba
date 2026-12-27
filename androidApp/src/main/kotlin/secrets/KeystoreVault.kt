package io.gitlab.marcosfariasdev.tyba.secrets

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val NONCE_BYTES = 12
private const val TAG_BITS = 128

/** The slot the vault's key lives in: the Android Keystore in the app ([AndroidKeystoreKeys]), a software key in the tests. */
internal interface VaultKeys {
    /** The key, or null when there is none: never made, or the data was restored to a device that never had it. */
    fun existing(): SecretKey?

    /** A new key, in place of any old one. */
    fun create(): SecretKey
}

/**
 * Android's [SecretVault] (ADR 0023): AES-256-GCM under a non-exportable Android Keystore key, so the cipher runs in the Keystore and the key
 * never reaches the app's memory or files. Sealed is the Keystore's random 96-bit nonce, the cipher text and a 128-bit tag, as [io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.AesGcmVault]
 * writes it. A missing or permanently invalidated key is a lost key: what it sealed no longer opens, and the next seal makes a new key.
 */
internal class KeystoreVault(
    private val keys: VaultKeys = AndroidKeystoreKeys(),
    // why: the Keystore is a binder call, kept off the caller's thread; injected as detekt's InjectDispatcher asks
    private val io: CoroutineDispatcher = Dispatchers.IO,
    // why: a seam for the tests, which stand in a cipher that throws KeyPermanentlyInvalidatedException as the Keystore's does
    private val newCipher: () -> Cipher = { Cipher.getInstance(TRANSFORMATION) },
) : SecretVault {
    override val store: SecretBackend = SecretBackend.ANDROID_KEYSTORE

    // why: two seals racing on a first start would each make a key, and the second would orphan what the first sealed
    private val lock = Mutex()
    private var key: SecretKey? = null

    override suspend fun seal(plain: ByteArray, aad: ByteArray): ByteArray = keystore {
        val current = lock.withLock { cachedKey() ?: newKey() }
        val cipher = try {
            encrypting(current)
        } catch (_: KeyPermanentlyInvalidatedException) {
            // why: a seal racing this one may have replaced the invalidated key already, and replacing it again would orphan what it sealed
            encrypting(lock.withLock { key.takeIf { it !== current } ?: newKey() })
        }
        cipher.updateAAD(aad)
        cipher.iv + cipher.doFinal(plain)
    }

    override suspend fun open(sealed: ByteArray, aad: ByteArray): ByteArray {
        if (sealed.size < NONCE_BYTES + TAG_BITS / Byte.SIZE_BITS) throw SecretVaultException("too short to be sealed", reason = SecretFailure.DOES_NOT_OPEN)
        return keystore {
            val k = lock.withLock { cachedKey() } ?: throw SecretVaultException("key lost: no Keystore key", reason = SecretFailure.DOES_NOT_OPEN)
            val cipher = newCipher()
            try {
                cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(TAG_BITS, sealed, 0, NONCE_BYTES))
            } catch (e: KeyPermanentlyInvalidatedException) {
                throw SecretVaultException("key lost: the Keystore invalidated it", e, SecretFailure.DOES_NOT_OPEN)
            }
            cipher.updateAAD(aad)
            try {
                cipher.doFinal(sealed, NONCE_BYTES, sealed.size - NONCE_BYTES)
            } catch (e: AEADBadTagException) {
                throw SecretVaultException("does not open", e, SecretFailure.DOES_NOT_OPEN)
            }
        }
    }

    private fun encrypting(k: SecretKey): Cipher = newCipher().apply { init(Cipher.ENCRYPT_MODE, k) }

    // why: called under [lock]; the Keystore lookup is a binder call, so the key it finds is kept for the next seal or open
    private fun cachedKey(): SecretKey? = key ?: keys.existing()?.also { key = it }

    private fun newKey(): SecretKey = keys.create().also { key = it }

    // why: Keystore calls block on a binder call (StrongBox takes tens of milliseconds), and every failure of the store is a SecretVaultException
    private suspend fun <T> keystore(block: suspend () -> T): T = withContext(io) {
        try {
            block()
        } catch (e: GeneralSecurityException) {
            throw SecretVaultException("Keystore failed: ${e.javaClass.simpleName}", e)
        } catch (e: ProviderException) {
            throw SecretVaultException("Keystore failed: ${e.javaClass.simpleName}", e)
        }
    }
}

/**
 * The vault's key in the Android Keystore: AES-256 for GCM, encrypt and decrypt, randomized encryption, in StrongBox when the device has one
 * and in the TEE otherwise. Not bound to user authentication, since the tunnel and sync open secrets in background work.
 */
internal class AndroidKeystoreKeys(private val alias: String = ALIAS) : VaultKeys {
    private val store by lazy { KeyStore.getInstance(PROVIDER).apply { load(null) } }

    override fun existing(): SecretKey? = store.getKey(alias, null) as SecretKey?

    override fun create(): SecretKey = try {
        generate(strongBox = true)
    } catch (_: StrongBoxUnavailableException) {
        generate(strongBox = false)
    }

    private fun generate(strongBox: Boolean): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(KEY_BITS)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setIsStrongBoxBacked(strongBox)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "tyba.secrets.v1"
        const val KEY_BITS = 256
    }
}
