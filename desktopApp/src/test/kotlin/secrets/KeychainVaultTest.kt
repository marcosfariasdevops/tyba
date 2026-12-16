package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class InMemoryKeychain : Keychain {
    var item: ByteArray? = null
    var readStatus: Int? = null
    var addStatus: Int = KeychainStatus.SUCCESS
    var reads = 0
    var adds = 0

    override fun read(): KeychainRead {
        reads++
        readStatus?.let { return KeychainRead.Failed(it) }
        return item?.let { KeychainRead.Found(it.copyOf()) } ?: KeychainRead.NotFound
    }

    override fun add(key: ByteArray): Int {
        adds++
        if (addStatus != KeychainStatus.SUCCESS) return addStatus
        item = key.copyOf()
        return KeychainStatus.SUCCESS
    }
}

private fun counting(): (Int) -> ByteArray {
    var n = 0
    return { size -> ByteArray(size) { (++n).toByte() } }
}

class KeychainVaultTest {
    private val aad = "device.net.proxy.password".encodeToByteArray()
    private val plain = "hunter2".encodeToByteArray()

    @Test fun firstUseAddsA32ByteKeyAndSealsUnderIt() = runTest {
        val keychain = InMemoryKeychain()
        val vault = keychainVault(keychain, counting())
        val sealed = vault.seal(plain, aad)
        assertEquals(32, keychain.item?.size)
        assertEquals(1, keychain.adds)
        assertContentEquals(plain, vault.open(sealed, aad))
    }

    @Test fun aNewVaultOnTheSameItemOpensWhatTheOldSealed() = runTest {
        val keychain = InMemoryKeychain()
        val sealed = keychainVault(keychain, counting()).seal(plain, aad)
        assertContentEquals(plain, keychainVault(keychain, counting()).open(sealed, aad))
        assertEquals(1, keychain.adds)
    }

    @Test fun theKeyIsReadOncePerVaultSoOnePromptServesEveryValue() = runTest {
        val keychain = InMemoryKeychain()
        val vault = keychainVault(keychain, counting())
        repeat(3) { vault.seal(plain, aad) }
        assertEquals(1, keychain.reads)
    }

    @Test fun aDeniedOrCancelledPromptIsNoStoreAndIsAskedOnceForTheRun() = runTest {
        for (status in listOf(KeychainStatus.USER_CANCELED, KeychainStatus.AUTH_FAILED, KeychainStatus.INTERACTION_NOT_ALLOWED)) {
            val keychain = InMemoryKeychain().apply { readStatus = status }
            val vault = keychainVault(keychain, counting())
            repeat(3) { assertFailsWith<SecretVaultException> { vault.seal(plain, aad) } }
            assertEquals(1, keychain.reads)
            assertEquals(0, keychain.adds)
        }
    }

    @Test fun aDeniedAddIsAskedOnceForTheRun() = runTest {
        val keychain = InMemoryKeychain().apply { addStatus = KeychainStatus.USER_CANCELED }
        val vault = keychainVault(keychain, counting())
        repeat(3) { assertFailsWith<SecretVaultException> { vault.seal(plain, aad) } }
        assertEquals(1, keychain.adds)
    }

    @Test fun anotherFailureIsAskedAgainNextTime() = runTest {
        val keychain = InMemoryKeychain().apply { readStatus = -1 }
        val vault = keychainVault(keychain, counting())
        assertFailsWith<SecretVaultException> { vault.seal(plain, aad) }
        keychain.readStatus = null
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
    }

    @Test fun aSuccessfulLookupWithoutDataIsNoStoreAndSaysSo() = runTest {
        val keychain = object : Keychain {
            override fun read(): KeychainRead = KeychainRead.NoData
            override fun add(key: ByteArray): Int = KeychainStatus.SUCCESS
        }
        val e = assertFailsWith<SecretVaultException> { keychainVault(keychain, counting()).seal(plain, aad) }
        assertTrue(e.message.orEmpty().contains("no data"))
    }

    @Test fun aFailedAddIsNoStoreAndNamesTheStatus() = runTest {
        val keychain = InMemoryKeychain().apply { addStatus = KeychainStatus.USER_CANCELED }
        val e = assertFailsWith<SecretVaultException> { keychainVault(keychain, counting()).seal(plain, aad) }
        assertTrue(e.message.orEmpty().contains("-128"))
    }

    @Test fun anItemAddedByAnotherProcessInTheRaceWins() = runTest {
        val winner = ByteArray(32) { 9 }
        val keychain = object : Keychain {
            var calls = 0
            override fun read(): KeychainRead = if (calls++ == 0) KeychainRead.NotFound else KeychainRead.Found(winner.copyOf())
            override fun add(key: ByteArray): Int = KeychainStatus.DUPLICATE_ITEM
        }
        val vault = keychainVault(keychain, counting())
        val other = keychainVault(
            object : Keychain {
                override fun read(): KeychainRead = KeychainRead.Found(winner.copyOf())
                override fun add(key: ByteArray): Int = KeychainStatus.SUCCESS
            },
            counting(),
        )
        assertContentEquals(plain, other.open(vault.seal(plain, aad), aad))
    }

    @Test fun aDeletedItemIsKeyLostAndTheNextSealMakesANewKey() = runTest {
        val keychain = InMemoryKeychain()
        val sealed = keychainVault(keychain, counting()).seal(plain, aad)
        keychain.item = null
        val after = keychainVault(keychain) { size -> ByteArray(size) { 7 } }
        assertFailsWith<SecretVaultException> { after.open(sealed, aad) }
        assertContentEquals(plain, after.open(after.seal(plain, aad), aad))
    }

    @Test fun anItemOfTheWrongSizeDoesNotSeal() = runTest {
        val keychain = InMemoryKeychain().apply { item = ByteArray(5) }
        assertFailsWith<SecretVaultException> { keychainVault(keychain, counting()).seal(plain, aad) }
    }

    @Test fun aValueBoundToAnotherKeyDoesNotOpen() = runTest {
        val vault = keychainVault(InMemoryKeychain(), counting())
        val sealed = vault.seal(plain, aad)
        assertFailsWith<SecretVaultException> { vault.open(sealed, "other".encodeToByteArray()) }
    }

    @Test fun theDefaultRandomMakesA32ByteKey() = runTest {
        val keychain = InMemoryKeychain()
        val vault = keychainVault(keychain)
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
        assertEquals(32, keychain.item?.size)
    }

    @Test fun theDefaultKeychainIsNoStoreWhereSecurityFrameworkIsMissing() = runTest {
        val e = assertFailsWith<SecretVaultException> { keychainVault().seal(plain, aad) }
        assertTrue(e.message.orEmpty().contains("not available"))
    }

    @Test fun keychainStatusValuesMatchTheSecurityFrameworkOSStatusCodes() {
        assertEquals(0, KeychainStatus.SUCCESS)
        assertEquals(-128, KeychainStatus.USER_CANCELED)
        assertEquals(-25299, KeychainStatus.DUPLICATE_ITEM)
        assertEquals(-25300, KeychainStatus.ITEM_NOT_FOUND)
        assertEquals(-25293, KeychainStatus.AUTH_FAILED)
        assertEquals(-25308, KeychainStatus.INTERACTION_NOT_ALLOWED)
    }

    @Test fun aDuplicateAddWhoseItemCannotBeReadIsNoStoreAndNamesTheStatus() = runTest {
        val keychain = object : Keychain {
            var calls = 0
            override fun read(): KeychainRead = if (calls++ == 0) KeychainRead.NotFound else KeychainRead.NoData
            override fun add(key: ByteArray): Int = KeychainStatus.DUPLICATE_ITEM
        }
        val e = assertFailsWith<SecretVaultException> { keychainVault(keychain, counting()).seal(plain, aad) }
        assertTrue(e.message.orEmpty().contains("add failed (OSStatus ${KeychainStatus.DUPLICATE_ITEM})"))
    }

    @Test fun anAddFailureThatIsNotAUserDecisionIsRetriedAndNamesTheStatus() = runTest {
        val keychain = InMemoryKeychain().apply { addStatus = KeychainStatus.ITEM_NOT_FOUND }
        val vault = keychainVault(keychain, counting())
        repeat(2) { n ->
            val e = assertFailsWith<SecretVaultException> { vault.seal(plain, aad) }
            assertTrue(e.message.orEmpty().contains("add failed (OSStatus ${KeychainStatus.ITEM_NOT_FOUND})"))
            assertEquals(n + 1, keychain.adds)
        }
    }

    @Test fun everyReadFailureStatusIsReportedAndOnlyUserDecisionsStayDenied() = runTest {
        val decisions = listOf(KeychainStatus.USER_CANCELED, KeychainStatus.AUTH_FAILED, KeychainStatus.INTERACTION_NOT_ALLOWED)
        val others = listOf(KeychainStatus.ITEM_NOT_FOUND, KeychainStatus.DUPLICATE_ITEM, KeychainStatus.SUCCESS, -1)
        for (status in decisions + others) {
            val keychain = InMemoryKeychain().apply { readStatus = status }
            val vault = keychainVault(keychain, counting())
            val e = assertFailsWith<SecretVaultException> { vault.seal(plain, aad) }
            assertTrue(e.message.orEmpty().contains("read failed (OSStatus $status)"))
            assertFailsWith<SecretVaultException> { vault.seal(plain, aad) }
            assertEquals(if (status in decisions) 1 else 2, keychain.reads)
        }
    }

    @Test fun theCachedKeyIsCopiedSoCallersCannotChangeIt() = runTest {
        val stored = ByteArray(32) { 3 }
        val keychain = InMemoryKeychain().apply { item = stored }
        val key = KeychainKey(keychain, counting())
        val first = key.key()
        first[0] = 99
        assertContentEquals(stored, key.key())
    }
}
