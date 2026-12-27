package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private class InMemoryKeyItem(var item: ByteArray? = null) : VaultKeyItem {
    var failure: SecretVaultException? = null
    var reads = 0
    var adds = 0

    /** What another caller stores between a read that found nothing and the add. */
    var rival: ByteArray? = null

    override fun read(): ByteArray? {
        reads++
        failure?.let { throw it }
        return item?.copyOf()
    }

    override fun add(key: ByteArray): Boolean {
        adds++
        rival?.let { item = it }
        if (item != null) return false
        item = key.copyOf()
        return true
    }
}

class StoredKeyVaultTest {
    private val aad = "device.net.proxy.password".encodeToByteArray()
    private val plain = "hunter2".encodeToByteArray()

    private fun TestScope.vault(item: VaultKeyItem) = storedKeyVault(SecretBackend.KEYCHAIN, item, StandardTestDispatcher(testScheduler))

    @Test fun theFirstUseStoresA32ByteKeyAndLaterVaultsUseIt() = runTest {
        val item = InMemoryKeyItem()
        val sealed = vault(item).seal(plain, aad)
        assertEquals(32, item.item?.size)
        assertContentEquals(plain, vault(item).open(sealed, aad))
        assertEquals(1, item.adds)
    }

    @Test fun twoFirstUsesAtOnceStoreOneKey() = runTest {
        val item = InMemoryKeyItem()
        val vault = vault(item)
        val sealed = listOf(async { vault.seal(plain, aad) }, async { vault.seal(plain, aad) }).awaitAll()
        assertEquals(1, item.adds)
        assertEquals(1, item.reads)
        for (s in sealed) assertContentEquals(plain, vault(item).open(s, aad))
    }

    @Test fun aKeyStoredMeanwhileWinsOverOurs() = runTest {
        val item = InMemoryKeyItem().apply { rival = ByteArray(32) { 7 } }
        val sealed = vault(item).seal(plain, aad)
        assertContentEquals(plain, vault(InMemoryKeyItem(ByteArray(32) { 7 })).open(sealed, aad))
    }

    // why: a locked device or a missing entitlement is not an absent key; a new key made then would lose every sealed value
    @Test fun aStoreThatCannotAnswerMakesNoKeyAndIsAskedAgain() = runTest {
        val item = InMemoryKeyItem().apply { failure = SecretVaultException("locked") }
        val vault = vault(item)
        assertFailsWith<SecretVaultException> { vault.seal(plain, aad) }
        assertEquals(0, item.adds)
        assertNull(item.item)
        item.failure = null
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
    }

    @Test fun anItemRemovedRightAfterAnotherCallerStoredItIsAFailure() = runTest {
        val item = object : VaultKeyItem {
            override fun read(): ByteArray? = null
            override fun add(key: ByteArray) = false
        }
        assertFailsWith<SecretVaultException> { vault(item).seal(plain, aad) }
    }

    @Test fun anItemOfAnotherSizeIsRefusedAndKept() = runTest {
        val item = InMemoryKeyItem(ByteArray(16))
        assertFailsWith<SecretVaultException> { vault(item).seal(plain, aad) }
        assertEquals(16, item.item?.size)
    }
}
