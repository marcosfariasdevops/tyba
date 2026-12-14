package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Stands for one Windows user: a blob opens only under the same user and the same entropy, as DPAPI does. */
private class FakeDpapi(private val user: String = "alice") : Dpapi {
    val entropies = mutableListOf<List<Byte>>()
    var failProtect = false

    override fun protect(plain: ByteArray, entropy: ByteArray): ByteArray {
        if (failProtect) throw SecretVaultException("CryptProtectData failed")
        entropies += entropy.toList()
        return user.encodeToByteArray() + 0 + entropy + 0 + plain.map { (it.toInt() xor 0x5a).toByte() }
    }

    override fun unprotect(blob: ByteArray, entropy: ByteArray): ByteArray? {
        entropies += entropy.toList()
        val head = user.encodeToByteArray() + 0 + entropy + 0
        if (blob.size < head.size || !blob.copyOf(head.size).contentEquals(head)) return null
        return blob.copyOfRange(head.size, blob.size).map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }
}

private fun counting(): (Int) -> ByteArray {
    var n = 0
    return { size -> ByteArray(size) { (++n).toByte() } }
}

class DpapiVaultTest {
    private val aad = "device.sync.identity".encodeToByteArray()
    private val plain = "secret".encodeToByteArray()
    private fun dir(): File = Files.createTempDirectory("tyba-dpapi").toFile().also { it.deleteOnExit() }

    @Test fun firstUseWritesAProtectedBlobNextToTheDatabaseAndNeverTheKey() = runTest {
        val dir = dir()
        val dpapi = FakeDpapi()
        val random = counting()
        val vault = dpapiVault(dir, dpapi, random)
        val sealed = vault.seal(plain, aad)
        val blob = File(dir, DPAPI_KEY_FILE).readBytes()
        val key = ByteArray(32) { (it + 1).toByte() }
        assertFalse(String(blob, Charsets.ISO_8859_1).contains(String(key, Charsets.ISO_8859_1)))
        assertContentEquals(plain, vault.open(sealed, aad))
        assertEquals(listOf(DPAPI_ENTROPY.toList()), dpapi.entropies.distinct())
        assertTrue(DPAPI_ENTROPY.isNotEmpty())
        assertEquals(listOf(DPAPI_KEY_FILE), dir.list().orEmpty().toList())
    }

    @Test fun aNewVaultOnTheSameBlobOpensWhatTheOldSealed() = runTest {
        val dir = dir()
        val sealed = dpapiVault(dir, FakeDpapi(), counting()).seal(plain, aad)
        assertContentEquals(plain, dpapiVault(dir, FakeDpapi(), counting()).open(sealed, aad))
    }

    @Test fun aBlobCopiedToAnotherUserIsKeyLostAndTheNextSealMakesANewKey() = runTest {
        val dir = dir()
        val sealed = dpapiVault(dir, FakeDpapi("alice"), counting()).seal(plain, aad)
        val bob = dpapiVault(dir, FakeDpapi("bob")) { size -> ByteArray(size) { 7 } }
        assertFailsWith<SecretVaultException> { bob.open(sealed, aad) }
        val fresh = bob.seal(plain, aad)
        assertContentEquals(plain, dpapiVault(dir, FakeDpapi("bob")) { size -> ByteArray(size) { 8 } }.open(fresh, aad))
        assertFailsWith<SecretVaultException> { dpapiVault(dir, FakeDpapi("alice")) { size -> ByteArray(size) { 9 } }.open(sealed, aad) }
    }

    @Test fun aCorruptBlobIsKeyLost() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(1, 2, 3))
        val vault = dpapiVault(dir, FakeDpapi(), counting())
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
    }

    @Test fun aKeyOfTheWrongSizeIsKeyLost() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(FakeDpapi().protect(ByteArray(5), DPAPI_ENTROPY))
        val vault = dpapiVault(dir, FakeDpapi(), counting())
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
    }

    @Test fun aFailedProtectIsNoStoreAndWritesNothing() = runTest {
        val dir = dir()
        val dpapi = FakeDpapi().apply { failProtect = true }
        assertFailsWith<SecretVaultException> { dpapiVault(dir, dpapi, counting()).seal(plain, aad) }
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }

    @Test fun aBlobThatCannotBeReadIsNoStoreAndIsNotOverwritten() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).mkdir()
        assertFailsWith<SecretVaultException> { dpapiVault(dir, FakeDpapi(), counting()).seal(plain, aad) }
        assertTrue(File(dir, DPAPI_KEY_FILE).isDirectory)
    }

    @Test fun theKeyIsUnprotectedOncePerVault() = runTest {
        val dir = dir()
        dpapiVault(dir, FakeDpapi(), counting()).seal(plain, aad)
        val dpapi = FakeDpapi()
        val vault = dpapiVault(dir, dpapi, counting())
        repeat(3) { vault.seal(plain, aad) }
        assertEquals(1, dpapi.entropies.size)
    }
}
