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
    var protectCalls = 0

    override fun protect(plain: ByteArray, entropy: ByteArray): ByteArray {
        protectCalls++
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
        val bob = dpapiVault(dir, FakeDpapi("bob"), random = { size -> ByteArray(size) { 7 } })
        assertFailsWith<SecretVaultException> { bob.open(sealed, aad) }
        val fresh = bob.seal(plain, aad)
        assertContentEquals(plain, dpapiVault(dir, FakeDpapi("bob"), random = { size -> ByteArray(size) { 8 } }).open(fresh, aad))
        // why: the old blob is set aside, not deleted, so its user opens what it sealed again (ADR 0023)
        assertContentEquals(plain, dpapiVault(dir, FakeDpapi("alice"), random = { size -> ByteArray(size) { 9 } }).open(sealed, aad))
    }

    @Test fun aBlobThatDoesNotOpenIsMovedAsideNotDeleted() = runTest {
        val dir = dir()
        val old = dpapiVault(dir, FakeDpapi("alice"), counting()).seal(plain, aad).let { File(dir, DPAPI_KEY_FILE).readBytes() }
        dpapiVault(dir, FakeDpapi("bob"), { size -> ByteArray(size) { 7 } }, { 1234L }).seal(plain, aad)
        assertContentEquals(old, File(dir, "$DPAPI_KEY_FILE.lost-1234").readBytes())
    }

    @Test fun onlyTheLastThreeSetAsideBlobsAreKept() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(0))
        for (n in 1..5) {
            File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(n.toByte()))
            dpapiVault(dir, FakeDpapi(), counting(), { n * 10L }).seal(plain, aad)
        }
        assertEquals(listOf("$DPAPI_KEY_FILE.lost-30", "$DPAPI_KEY_FILE.lost-40", "$DPAPI_KEY_FILE.lost-50"), dir.list().orEmpty().filter { it.contains(".lost-") }.sorted())
    }

    @Test fun aSetAsideBlobOpensAgainWhenItsStoreComesBackAfterAKeyLost() = runTest {
        val dir = dir()
        val sealed = dpapiVault(dir, FakeDpapi("alice"), counting()).seal(plain, aad)
        // a transient failure: the profile is not loaded, so alice's blob reads as not opening and a new key is made
        val transient = FakeDpapi("alice-unloaded")
        dpapiVault(dir, transient, random = { size -> ByteArray(size) { 7 } }).seal(plain, aad)
        assertContentEquals(plain, dpapiVault(dir, FakeDpapi("alice"), random = { size -> ByteArray(size) { 9 } }).open(sealed, aad))
    }

    @Test fun aFailedStoreStaysFailedForTheRun() = runTest {
        val dir = dir()
        val dpapi = FakeDpapi().apply { failProtect = true }
        val vault = dpapiVault(dir, dpapi, counting())
        repeat(3) { assertFailsWith<SecretVaultException> { vault.seal(plain, aad) } }
        assertEquals(1, dpapi.protectCalls)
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
