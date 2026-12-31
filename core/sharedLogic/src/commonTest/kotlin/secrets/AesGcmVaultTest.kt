package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class AesGcmVaultTest {
    private val key = ByteArray(32) { it.toByte() }
    private val vault = AesGcmVault(SecretBackend.SYSTEM_KEYRING) { key }
    private val aad = "device.net.proxy.password".encodeToByteArray()
    private val plain = "hunter2".encodeToByteArray()

    @Test fun opensWhatItSealed() = runTest {
        val sealed = vault.seal(plain, aad)
        assertEquals(12 + plain.size + 16, sealed.size)
        assertContentEquals(plain, vault.open(sealed, aad))
    }

    @Test fun eachSealUsesAFreshNonce() = runTest {
        assertFalse(vault.seal(plain, aad).contentEquals(vault.seal(plain, aad)))
    }

    @Test fun otherAssociatedDataDoesNotOpen() = runTest {
        val sealed = vault.seal(plain, aad)
        assertFailsWith<SecretVaultException> { vault.open(sealed, "device.net.proxy.user".encodeToByteArray()) }
    }

    @Test fun anotherKeyDoesNotOpen() = runTest {
        val sealed = vault.seal(plain, aad)
        val refused = assertFailsWith<SecretVaultException> { AesGcmVault(SecretBackend.SYSTEM_KEYRING) { ByteArray(32) }.open(sealed, aad) }
        assertEquals(SecretFailure.DOES_NOT_OPEN, refused.reason)
    }

    @Test fun reportsItsStore() {
        assertEquals(SecretBackend.SYSTEM_KEYRING, vault.store)
    }

    @Test fun aChangedOrShortValueDoesNotOpen() = runTest {
        val sealed = vault.seal(plain, aad)
        assertFailsWith<SecretVaultException> { vault.open(sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }, aad) }
        assertEquals(SecretFailure.DOES_NOT_OPEN, assertFailsWith<SecretVaultException> { vault.open(sealed.copyOf(20), aad) }.reason)
    }

    // why: only a store that answered can say that a value is lost; anything else must leave the value for later
    @Test fun aStoreThatCannotGiveItsKeySaysWhyInsteadOfThatTheValueIsLost() = runTest {
        val sealed = vault.seal(plain, aad)
        val locked = AesGcmVault(SecretBackend.KEYCHAIN) { throw SecretVaultException("locked", reason = SecretFailure.LOCKED) }
        assertEquals(SecretFailure.LOCKED, assertFailsWith<SecretVaultException> { locked.open(sealed, aad) }.reason)
        val broken = AesGcmVault(SecretBackend.KEYCHAIN) { throw SecretVaultException("no reply") }
        assertEquals(SecretFailure.STORE_FAILED, assertFailsWith<SecretVaultException> { broken.open(sealed, aad) }.reason)
    }

    @Test fun aKeyThatIsNotAes256IsRefused() = runTest {
        assertFailsWith<SecretVaultException> { AesGcmVault(SecretBackend.SYSTEM_KEYRING) { ByteArray(16) }.seal(plain, aad) }
    }
}
