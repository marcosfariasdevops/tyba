package io.gitlab.marcosfariasdev.tyba.secrets

import android.app.Application
import android.security.keystore.KeyPermanentlyInvalidatedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.AlgorithmParameters
import java.security.Key
import java.security.KeyStoreException
import java.security.Provider
import java.security.SecureRandom
import java.security.spec.AlgorithmParameterSpec
import javax.crypto.Cipher
import javax.crypto.CipherSpi
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

// why: Robolectric has no AndroidKeyStore provider, so the Keystore's key slot is replaced by a software AES-256 key and the cipher is
// the host's AES/GCM; Robolectric supplies the framework's KeyPermanentlyInvalidatedException. The real Keystore is a manual check.
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class KeystoreVaultTest {
    private val keys = SoftwareKeys()
    private val vault = KeystoreVault(keys) { if (keys.invalidated) invalidatedCipher() else Cipher.getInstance("AES/GCM/NoPadding") }
    private val aad = "device.net.proxy.password".encodeToByteArray()
    private val plain = "hunter2".encodeToByteArray()

    @Test fun reportsAndroidKeystore() {
        assertEquals(SecretBackend.ANDROID_KEYSTORE, vault.store)
    }

    @Test fun aSealedValueOpensUnderItsOwnKeyOnly() = runBlocking {
        val sealed = vault.seal(plain, aad)
        assertContentEquals(plain, vault.open(sealed, aad))
        assertFailsWith<SecretVaultException> { vault.open(sealed, "device.net.proxy.user".encodeToByteArray()) }
        Unit
    }

    @Test fun eachSealDrawsANewNonceAndHidesThePlainText() = runBlocking {
        val a = vault.seal(plain, aad)
        val b = vault.seal(plain, aad)
        assertFalse(a.contentEquals(b))
        assertFalse(a.decodeToString().contains("hunter2"))
        assertEquals(NONCE_BYTES + plain.size + TAG_BYTES, a.size)
    }

    @Test fun changedOrShortBytesDoNotOpen() = runBlocking {
        val sealed = vault.seal(plain, aad)
        sealed[sealed.size - 1] = (sealed[sealed.size - 1] + 1).toByte()
        assertEquals(SecretFailure.DOES_NOT_OPEN, assertFailsWith<SecretVaultException> { vault.open(sealed, aad) }.reason)
        assertFailsWith<SecretVaultException> { vault.open(ByteArray(NONCE_BYTES + TAG_BYTES - 1), aad) }
        Unit
    }

    @Test fun theKeyIsMadeOnceAndKeptAcrossSeals() = runBlocking {
        val a = vault.seal(plain, aad)
        vault.seal(plain, aad)
        assertEquals(1, keys.created)
        assertContentEquals(plain, KeystoreVault(keys).open(a, aad))
    }

    @Test fun aMissingKeyIsALostKeyAndTheNextSealMakesANewOne() = runBlocking {
        // why: data restored on a new device carries the sealed rows but not the Keystore key
        val sealed = vault.seal(plain, aad)
        keys.key = null
        val restored = KeystoreVault(keys)
        assertEquals(SecretFailure.DOES_NOT_OPEN, assertFailsWith<SecretVaultException> { restored.open(sealed, aad) }.reason)
        assertEquals(1, keys.created)
        val again = restored.seal(plain, aad)
        assertEquals(2, keys.created)
        assertContentEquals(plain, restored.open(again, aad))
        assertEquals(SecretFailure.DOES_NOT_OPEN, assertFailsWith<SecretVaultException> { restored.open(sealed, aad) }.reason)
        Unit
    }

    @Test fun anInvalidatedKeyDoesNotOpenAndTheNextSealReplacesIt() = runBlocking {
        val sealed = vault.seal(plain, aad)
        keys.invalidated = true
        assertEquals(SecretFailure.DOES_NOT_OPEN, assertFailsWith<SecretVaultException> { vault.open(sealed, aad) }.reason)
        val again = vault.seal(plain, aad)
        assertEquals(2, keys.created)
        assertContentEquals(plain, vault.open(again, aad))
    }

    @Test fun aStoreThatCannotBeReachedThrowsSecretVaultException() = runBlocking {
        keys.broken = true
        assertFailsWith<SecretVaultException> { vault.seal(plain, aad) }
        assertEquals(SecretFailure.STORE_FAILED, assertFailsWith<SecretVaultException> { vault.open(ByteArray(NONCE_BYTES + TAG_BYTES + 1), aad) }.reason)
        Unit
    }

    /** The Keystore slot as a software key; [invalidated] stands for a key the Keystore no longer lets a cipher use, [broken] for a Keystore that throws. */
    private class SoftwareKeys : VaultKeys {
        var key: SecretKey? = null
        var created = 0
        var invalidated = false
        var broken = false

        override fun existing(): SecretKey? {
            if (broken) throw KeyStoreException("keystore unavailable")
            return key
        }

        override fun create(): SecretKey {
            if (broken) throw KeyStoreException("keystore unavailable")
            created++
            invalidated = false
            return KeyGenerator.getInstance("AES").apply { init(KEY_BITS) }.generateKey().also { key = it }
        }
    }

    private companion object {
        const val NONCE_BYTES = 12
        const val TAG_BYTES = 16
        const val KEY_BITS = 256

        // why: the real Keystore throws KeyPermanentlyInvalidatedException from Cipher.init, which a software key never does
        fun invalidatedCipher(): Cipher = object : Cipher(InvalidatedSpi(), object : Provider("invalidated", 1.0, "test") {}, "AES/GCM/NoPadding") {}
    }

    private class InvalidatedSpi : CipherSpi() {
        override fun engineInit(opmode: Int, key: Key?, random: SecureRandom?) = throw KeyPermanentlyInvalidatedException()
        override fun engineInit(opmode: Int, key: Key?, params: AlgorithmParameterSpec?, random: SecureRandom?) = throw KeyPermanentlyInvalidatedException()
        override fun engineInit(opmode: Int, key: Key?, params: AlgorithmParameters?, random: SecureRandom?) = throw KeyPermanentlyInvalidatedException()
        override fun engineSetMode(mode: String?) = Unit
        override fun engineSetPadding(padding: String?) = Unit
        override fun engineGetBlockSize(): Int = 0
        override fun engineGetOutputSize(inputLen: Int): Int = 0
        override fun engineGetIV(): ByteArray? = null
        override fun engineGetParameters(): AlgorithmParameters? = null
        override fun engineUpdate(input: ByteArray?, inputOffset: Int, inputLen: Int): ByteArray? = null
        override fun engineUpdate(input: ByteArray?, inputOffset: Int, inputLen: Int, output: ByteArray?, outputOffset: Int): Int = 0
        override fun engineDoFinal(input: ByteArray?, inputOffset: Int, inputLen: Int): ByteArray? = null
        override fun engineDoFinal(input: ByteArray?, inputOffset: Int, inputLen: Int, output: ByteArray?, outputOffset: Int): Int = 0
    }
}
